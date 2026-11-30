# Original Figma asset integration

All sidebar icon PNGs (`frontend/public/figma/icon-00.png` through `icon-30.png`) were cropped directly from the user-provided original Figma icon export. In particular, `icon-21.png` is the original **Trades / Scambi** icon; the previous `icone-21.webp` had no image data.

Other Figma artwork lives in `frontend/public/figma/` as `art-*.png`, `graphic-*.png`, `brand-*.png` and `login-illustration.png`. The favicon is cropped from the original dentures icon, not generated artwork.

Background surfaces, parchment texture and burgundy panels are styled with React/CSS gradients and borders; there are **no WebP dependencies** or full-screen exported screenshots presented as UI. Original pack/card art remains image-based because it is artwork.

React components (routing, forms, shop, account, FAQ, decks, battles, trades, admin) remain operational HTML and JavaScript, not screenshots.
