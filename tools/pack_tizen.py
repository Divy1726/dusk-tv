"""Build Samsung Tizen channels.js and unsigned .wgt from src/main/assets/india.m3u."""
import json
import re
import shutil
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/assets"
TIZEN = ROOT / "tizen"


def main():
    lines = (ASSETS / "india.m3u").read_text(encoding="utf-8-sig").splitlines()
    items = []
    seen = set()
    for i in range(1, len(lines), 2):
        h, u = lines[i], lines[i + 1]
        f = dict(re.findall(r'([\w-]+)="([^"]*)"', h))
        label = h.split('",')[-1].strip()
        name = label.split(" (")[0]
        m = re.search(r"\((\d+p)\)", label)
        key = f.get("tvg-id") or name
        if key in seen:
            key += "~" + name
        assert key not in seen, f"Duplicate key {key}"
        seen.add(key)
        group = f.get("group-title", "Other")
        langs = [x for x in f.get("dusk-languages", "").split(";") if x]
        alt = [x for x in f.get("dusk-backup", "").split("|") if x]
        items.append(
            dict(
                id=key,
                name=name,
                group="Other" if group == "Undefined" else group,
                guj=("Gujarati" in langs) or (f.get("dusk-gujarati") == "1"),
                langs=langs,
                quality=m[1] if m else "",
                logo=f.get("dusk-logo", ""),
                url=u,
                feeds=[u] + alt,
            )
        )

    (TIZEN / "channels.js").write_text(
        "window.DUSK_CHANNELS="
        + json.dumps(items, ensure_ascii=True, separators=(",", ":"))
        + ";",
        encoding="utf-8",
    )

    logos_dst = TIZEN / "logos"
    if logos_dst.exists():
        shutil.rmtree(logos_dst)
    shutil.copytree(ASSETS / "logos", logos_dst)

    for st in items:
        if st["logo"]:
            assert (logos_dst / (st["logo"] + ".webp")).exists(), f"Missing logo {st['logo']}"

    wgt = TIZEN / "DuskTV-Samsung-unsigned.wgt"
    with zipfile.ZipFile(wgt, "w", compression=zipfile.ZIP_DEFLATED) as z:
        for file in sorted(TIZEN.rglob("*")):
            if (
                file.is_file()
                and file.suffix in (".png", ".html", ".js", ".webp", ".xml")
                and file.name not in ("author-signature.xml", "signature1.xml")
            ):
                z.write(file, file.relative_to(TIZEN).as_posix())
    with zipfile.ZipFile(wgt) as z:
        assert z.testzip() is None, "Corrupt .wgt"

    print(f"Packed {len(items)} channels, {sum(bool(x['logo']) for x in items)} logos -> {wgt.name}")


if __name__ == "__main__":
    main()
