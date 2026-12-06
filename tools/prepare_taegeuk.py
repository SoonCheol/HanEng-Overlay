"""Verify the uploaded original and generate its exact, unrotated RGB crop."""
from hashlib import sha256
from pathlib import Path
from PIL import Image, ImageChops

root = Path(__file__).resolve().parents[1]
source = root / "artwork" / "taegeuk_reference.webp"
target = root / "app/src/main/res/drawable-nodpi/taegeuk_badge.png"
expected = "f14e9391333ffc20ab62e291e6aaa6b1710d9e5f2100865d9bbbcada3de09b3c"
data = source.read_bytes()
if len(data) != 4156 or sha256(data).hexdigest() != expected:
    raise SystemExit("Original taegeuk file is not byte-identical to the user reference.")
with Image.open(source) as img:
    img.load()
    if img.size != (217, 206):
        raise SystemExit("Unexpected original image dimensions.")
    crop = img.convert("RGB").crop((33, 21, 182, 170))
    # Preserve the original color profile, if present.
    profile = img.info.get("icc_profile")
target.parent.mkdir(parents=True, exist_ok=True)
crop.save(target, format="PNG", **({"icc_profile": profile} if profile else {}))
with Image.open(target) as out:
    out.load()
    if out.format != "PNG" or out.size != (149, 149) or ImageChops.difference(crop, out.convert("RGB")).getbbox() is not None:
        raise SystemExit("PNG does not reproduce the original crop exactly.")
print("Original SHA-256 verified; PNG decoded and pixel-identical to original crop (149x149).")
