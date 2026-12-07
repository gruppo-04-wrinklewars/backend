#!/usr/bin/env python3
"""Stage reviewed artwork from a pinned, read-only frontend Git revision; never contact a database."""
from __future__ import annotations

import argparse
import csv
import hashlib
from pathlib import Path, PurePosixPath
import re
import shutil
import subprocess
import tempfile
import unicodedata

APP = Path(__file__).resolve().parents[1]
MAX_BYTES = 10 * 1024 * 1024
FORMATS = {".png", ".jpg", ".jpeg", ".webp"}
PACKS = {"ricordi": "MEMORIES", "medaglie": "MEDALS", "reliquie": "RELICS", "cassetto": "DRAWER"}
# Explicit aliases for the original Italian model names, not inferred from the numeric filename prefix.
ALIASES = {
    "Notaio": "Notaio Cesare", "Elvira": "Maestra Elvira", "Aurelio": "Dottor Aurelio",
    "Lavinia": "Contessa Lavinia", "Anselmo": "Commendator Anselmo",
    "Domenico": "Ispettore Domenico", "Rodolfo": "Cavalier Rodolfo", "Olga": "Generale Olga",
    "Ferruccio": "Avvocato Ferruccio", "Leandro": "Maestro Leandro", "Violetta": "Madama Violetta",
    "Vittorio": "Cavalier Vittorio", "Genziana": "Zia Genziana", "Baldassarre": "Colonnello Baldassarre",
    "Odilia": "Marchesa Odilia", "Signora del Primo Piano": "La Signora del Primo Piano",
    "Uomo del Reclamo": "L'Uomo del Reclamo", "Ballerino Senza Nome": "Il Ballerino Senza Nome",
    "Distratta": "La Distratta",
}


def normalized(name: str) -> str:
    text = unicodedata.normalize("NFKD", name.casefold())
    return "".join(c for c in text if c.isalnum() and not unicodedata.combining(c))


def file_key(path: str) -> str:
    stem = PurePosixPath(path).stem
    return normalized(re.sub(r"^\d+[-_. ]+", "", stem))


def git(frontend: Path, *args: str) -> bytes:
    return subprocess.check_output(["git", "-C", str(frontend), *args], stderr=subprocess.PIPE)


def original_elders(csv_path: Path) -> dict[str, int]:
    with csv_path.open(encoding="utf-8-sig", newline="") as handle:
        rows = [r for r in csv.DictReader(handle) if r["tipo_carta"].casefold() == "anziano"]
    elders = {r["nome"]: int(r["id"]) for r in rows}
    if len(rows) != 65 or len(elders) != 65 or len(set(elders.values())) != 65:
        raise ValueError("Expected the 65 original elder models in cards.csv")
    return elders


def alias_index(elders: dict[str, int]) -> dict[str, str]:
    result: dict[str, str] = {}
    for alias, name in list((n, n) for n in elders) + list(ALIASES.items()):
        if name not in elders:
            raise ValueError(f"Alias target not in original CSV: {name}")
        key = normalized(alias)
        if key in result and result[key] != name:
            raise ValueError(f"Ambiguous alias: {alias}")
        result[key] = name
    return result


def source_entries(frontend: Path, ref: str, folder: str):
    # ls-tree reads tracked objects at the pinned revision, never untracked or modified worktree files.
    raw = git(frontend, "ls-tree", "-rz", "--full-tree", ref, "--", folder)
    for item in raw.split(b"\0"):
        if not item:
            continue
        metadata, raw_path = item.split(b"\t", 1)
        mode, kind, oid = metadata.decode("ascii").split()
        path = raw_path.decode("utf-8", errors="strict")
        rel = PurePosixPath(path).relative_to(folder)
        if len(rel.parts) != 1:
            raise ValueError(f"Unexpected nested asset path: {path}")
        ext = rel.suffix.lower()
        if ext not in FORMATS:
            if ext in {".gif", ".svg", ".avif", ".bmp", ".tiff", ".heic"}:
                raise ValueError(f"Unsupported image format: {path}")
            continue
        if mode not in {"100644", "100755"} or kind != "blob":
            raise ValueError(f"Asset must be a regular tracked file: {path}")
        if folder.endswith("/cards") and file_key(path) == "retro":
            continue
        yield path, oid, ext


def identify(frontend: Path, ref: str, elders: dict[str, int], include_packs: bool):
    cards = alias_index(elders)
    packs = dict(PACKS, **{code.lower(): code for code in PACKS.values()})
    rows = []
    for folder, index, targets, kind in [("src/assets/cards", cards, set(elders), "ELDER")] + (
        [("src/assets/packs", packs, set(PACKS.values()), "PACK")] if include_packs else []
    ):
        seen = set()
        for path, oid, ext in source_entries(frontend, ref, folder):
            name = index.get(file_key(path))
            if not name:
                raise ValueError(f"No explicit model association for {path}")
            if name in seen:
                raise ValueError(f"Duplicate artwork for {name}: {path}")
            seen.add(name)
            filename = (f"elder-{elders[name]:02d}" if kind == "ELDER" else f"pack-{name.lower()}") + ext
            rows.append((kind, name, filename, path, oid))
        if seen != targets:
            raise ValueError(f"Incomplete {kind} set: {len(seen)}/{len(targets)}. Missing: {', '.join(sorted(targets - seen))}")
    return sorted(rows, key=lambda row: (row[0], row[2]))


def check_signature(data: bytes, extension: str, path: str) -> None:
    if extension == ".png":
        valid = data.startswith(b"\x89PNG\r\n\x1a\n")
    elif extension in {".jpg", ".jpeg"}:
        valid = data.startswith(b"\xff\xd8")
    else:
        valid = data.startswith(b"RIFF") and data[8:12] == b"WEBP"
    if not valid:
        raise ValueError(f"File signature does not match extension (or unresolved Git LFS pointer): {path}")


def prepare(frontend: Path, revision: str, csv_path: Path, destination: Path, include_packs: bool, write: bool):
    # Resolve a commit once. --end-of-options prevents options masquerading as revisions.
    ref = git(frontend, "rev-parse", "--verify", "--end-of-options", revision + "^{commit}").decode("ascii").strip()
    if not re.fullmatch(r"[0-9a-f]{40}", ref):
        raise ValueError("Expected a full SHA-1 Git commit")
    rows = identify(frontend, ref, original_elders(csv_path), include_packs)
    if write and destination.exists():
        raise ValueError(f"Destination already exists; review/remove it explicitly before regenerating: {destination}")
    print(f"Frontend commit: {ref}")
    manifest = [f"# frontend-commit {ref}", "# kind<TAB>exact model name<TAB>filename<TAB>SHA-256"]
    total = 0
    temp = None
    try:
        if write:
            if not destination.parent.is_dir():
                raise ValueError("Backend resources directory missing")
            temp = Path(tempfile.mkdtemp(prefix="catalog-artwork-stage-", dir=destination.parent))
        for kind, name, filename, source, oid in rows:
            size = int(git(frontend, "cat-file", "-s", oid))
            if not 0 < size <= MAX_BYTES:
                raise ValueError(f"File size outside 1..10 MiB: {source}")
            data = git(frontend, "cat-file", "blob", oid)
            if len(data) != size:
                raise ValueError(f"Git blob size changed: {source}")
            check_signature(data, PurePosixPath(filename).suffix, source)
            digest = hashlib.sha256(data).hexdigest()
            manifest.append("\t".join((kind, name, filename, digest)))
            print(f"{kind} | {name} | {source} | {size} bytes | {digest}")
            total += size
            if temp is not None:
                (temp / filename).write_bytes(data)
        if temp is not None:
            (temp / "manifest.tsv").write_text("\n".join(manifest) + "\n", encoding="utf-8", newline="\n")
            if destination.exists():
                raise ValueError("Destination appeared during staging")
            temp.rename(destination)
            temp = None
        print(f"{'STAGED' if write else 'CHECK ONLY'}: {len(rows)} files, {total} bytes. Full raster decoding occurs in the backend.")
        return ref, len(rows), total
    finally:
        if temp is not None:
            shutil.rmtree(temp)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--frontend", type=Path, required=True, help="Path to a local frontend Git clone (read only)")
    parser.add_argument("--ref", default="HEAD", help="Reviewed frontend commit or ref, resolved once")
    parser.add_argument("--include-packs", action="store_true", help="Only if all four pack images are confirmed current")
    parser.add_argument("--write", action="store_true", help="Stage into backend resources; default checks only")
    args = parser.parse_args()
    try:
        prepare(args.frontend.resolve(), args.ref, APP / "src/main/resources/cards.csv", APP / "src/main/resources/catalog-artwork", args.include_packs, args.write)
    except (OSError, ValueError, subprocess.CalledProcessError) as exc:
        parser.exit(1, f"Artwork preparation stopped: {exc}\n")


if __name__ == "__main__":
    main()
