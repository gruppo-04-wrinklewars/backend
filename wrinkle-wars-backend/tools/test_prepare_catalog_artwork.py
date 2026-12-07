"""No network, no database, no original image files: synthetic Git fixtures only."""
import contextlib
import hashlib
import io
from pathlib import Path
import struct
import subprocess
import tempfile
import unittest
import zlib

import prepare_catalog_artwork as tool


def png(color=0):
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 16, 16, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress((b'\0' + bytes([color, 12, 34]) * 16) * 16)) + chunk(b'IEND', b'')


class PrepareArtworkTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.frontend = self.root / 'frontend'
        self.frontend.mkdir()
        self.cards = self.frontend / 'src/assets/cards'
        self.packs = self.frontend / 'src/assets/packs'
        self.cards.mkdir(parents=True)
        self.packs.mkdir(parents=True)
        self.csv = tool.APP / 'src/main/resources/cards.csv'
        self.elders = tool.original_elders(self.csv)
        self.dest = self.root / 'catalog-artwork'
        self.run_git('init', '-q')
        self.run_git('config', 'user.name', 'Synthetic Test')
        self.run_git('config', 'user.email', 'synthetic@example.org')
        self.run_git('config', 'commit.gpgsign', 'false')
        self.run_git('config', 'core.autocrlf', 'false')

    def run_git(self, *args):
        return subprocess.check_output(['git', '-C', str(self.frontend), *args], stderr=subprocess.PIPE)

    def commit(self):
        self.run_git('add', '--all')
        self.run_git('commit', '-qm', 'Synthetic artwork fixtures')
        return self.run_git('rev-parse', 'HEAD').decode().strip()

    def full(self):
        for name, idx in self.elders.items():
            # Deliberately use a different number for Pia. The exact model name is authoritative.
            filename = '1-Pia.png' if name == 'Pia' else f'{idx}-{name}.png'
            if name == 'Notaio Cesare':
                filename = '99-Notaio.png'
            (self.cards / filename).write_bytes(png(idx))
        (self.cards / 'retro.png').write_bytes(png(255))
        for name in tool.PACKS:
            (self.packs / (name + '.png')).write_bytes(png(100))
        return self.commit()

    def prepare(self, revision='HEAD', include_packs=False, write=False):
        with contextlib.redirect_stdout(io.StringIO()):
            return tool.prepare(self.frontend, revision, self.csv, self.dest, include_packs, write)

    def test_complete_dry_run_changes_neither_repository(self):
        sha = self.full()
        self.assertEqual(self.prepare(), (sha, 65, sum(p.stat().st_size for p in self.cards.glob('*.png') if p.name != 'retro.png')))
        self.assertFalse(self.dest.exists())
        self.assertEqual(self.run_git('status', '--porcelain'), b'')

    def test_full_manifest_uses_names_not_numeric_prefix_and_optional_packs(self):
        sha = self.full()
        _, count, _ = self.prepare(sha, include_packs=True, write=True)
        self.assertEqual(count, 69)
        rows = [r.split('\t') for r in (self.dest / 'manifest.tsv').read_text(encoding='utf-8').splitlines() if not r.startswith('#')]
        self.assertEqual(len(rows), 69)
        pia = next(r for r in rows if r[1] == 'Pia')
        self.assertEqual((self.dest / pia[2]).read_bytes(), (self.cards / '1-Pia.png').read_bytes())
        for _, _, filename, digest in rows:
            self.assertEqual(digest, hashlib.sha256((self.dest / filename).read_bytes()).hexdigest())
        self.assertEqual({r[1] for r in rows if r[0] == 'PACK'}, set(tool.PACKS.values()))
        self.assertFalse((self.dest / 'retro.png').exists())
        self.assertEqual(self.run_git('status', '--porcelain'), b'')

    def test_partial_legacy_set_fails_without_writes(self):
        for name in list(self.elders)[:15]:
            (self.cards / (name + '.png')).write_bytes(png())
        self.commit()
        with self.assertRaisesRegex(ValueError, 'Incomplete ELDER set: 15/65'):
            self.prepare(write=True)
        self.assertFalse(self.dest.exists())

    def test_duplicate_and_unknown_model_fail(self):
        self.full()
        extra = self.cards / 'Pia.png'
        extra.write_bytes(png())
        self.commit()
        with self.assertRaisesRegex(ValueError, 'Duplicate artwork'):
            self.prepare(write=True)
        extra.unlink()
        (self.cards / 'Unknown.png').write_bytes(png())
        self.commit()
        with self.assertRaisesRegex(ValueError, 'No explicit model association'):
            self.prepare(write=True)
        self.assertFalse(self.dest.exists())

    def test_wrong_signature_fails_and_removes_temporary_bundle(self):
        self.full()
        (self.cards / '1-Pia.png').write_bytes(b'<svg>not a png</svg>')
        self.commit()
        with self.assertRaisesRegex(ValueError, 'File signature'):
            self.prepare(write=True)
        self.assertFalse(self.dest.exists())
        self.assertEqual(list(self.root.glob('catalog-artwork-stage-*')), [])

    def test_pinned_revision_ignores_modified_or_untracked_frontend(self):
        sha = self.full()
        original = (self.cards / '1-Pia.png').read_bytes()
        (self.cards / '1-Pia.png').write_bytes(b'changed working tree')
        (self.cards / 'Untracked.png').write_bytes(b'not tracked')
        self.prepare(sha, write=True)
        self.assertEqual((self.dest / f'elder-{self.elders["Pia"]:02d}.png').read_bytes(), original)
        self.assertIn(b'changed working tree', (self.cards / '1-Pia.png').read_bytes())

    def test_existing_destination_is_never_replaced(self):
        self.full()
        self.dest.mkdir()
        sentinel = self.dest / 'sentinel.txt'
        sentinel.write_text('reviewed existing bundle')
        with self.assertRaisesRegex(ValueError, 'Destination already exists'):
            self.prepare(write=True)
        self.assertEqual(sentinel.read_text(), 'reviewed existing bundle')

    def test_packs_require_explicit_opt_in_and_complete_set(self):
        self.full()
        (self.packs / 'medaglie.png').unlink()
        self.commit()
        self.assertEqual(self.prepare()[1], 65)
        with self.assertRaisesRegex(ValueError, 'Incomplete PACK set: 3/4'):
            self.prepare(include_packs=True, write=True)
        self.assertFalse(self.dest.exists())


if __name__ == '__main__':
    unittest.main()
