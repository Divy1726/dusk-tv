"""Offline integrity checks for the published Dusk TV build. Run with Python 3.9+."""
import hashlib
import re
import zipfile
from pathlib import Path
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/assets"


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def main():
    lines = (ASSETS / "india.m3u").read_text(encoding="utf-8-sig").splitlines()
    require(lines and re.fullmatch(r"#EXTM3U dusk-version=[0-9]+", lines[0]) and len(lines) % 2, "Malformed playlist")
    unsafe = re.compile(r"eyJ[A-Za-z0-9_-]{12,}|(?i:[?&](?:akes|access_token|token|auth|apikey|signature|key|password|secret|x-amz-signature)=)")
    require(not any(unsafe.search(line) for line in lines), "Review credential-like URL before publishing")
    ids, streams, names = set(), set(), set()
    logos = set()
    for i in range(1, len(lines), 2):
        title = lines[i]
        url = urlsplit(lines[i + 1])
        require(title.startswith("#EXTINF:") and 'group-title="' in title, f"Invalid row {i+1}")
        require(url.scheme in {"http", "https"} and url.hostname and not url.username
                and not url.password, f"Invalid stream URL at line {i+2}")
        channel = re.search(r'tvg-id="([^"]+)"', title)[1]
        name = re.sub(r"[\W_]+", "", title.split(",", 1)[1].split(" (")[0].lower().replace("+","plus").replace("&","and"))
        require(channel not in ids and name not in names, f"Duplicate channel at row {i+1}")
        require('dusk-languages="' in title, "Missing language tags")
        ids.add(channel)
        names.add(name)
        for u in [lines[i+1]] + re.findall(r'https?://[^|"]+', title):
            parsed = urlsplit(u)
            require(parsed.scheme in ("http","https") and parsed.hostname and not parsed.username and not parsed.password, "Invalid stream")
            require(u not in streams and "AVS_SSAIID" not in u, "Repeated or session-specific stream")
            streams.add(u)
        logo = re.search(r'dusk-logo="([^"]*)"', title)
        if logo:
            require(re.fullmatch(r"[a-zA-Z0-9_-]+", logo[1]), f"Unexpected logo ID at line {i+1}")
            logos.add(logo[1] + ".webp")
    require(logos == {p.name for p in (ASSETS / "logos").glob("*.webp")}, "Logo inventory mismatch")
    entries = (ROOT / "apk/SHA256SUMS").read_text().splitlines()
    require(entries, "Missing checksums")
    for entry in entries:
        digest, name = entry.split()
        file = ROOT / name
        require(hashlib.sha256(file.read_bytes()).hexdigest() == digest, f"Checksum mismatch {name}")
    with zipfile.ZipFile(ROOT / entries[-1].split()[1]) as apk:
        require(apk.testzip() is None, "Corrupt APK")
        actual = {p for p in apk.namelist() if p.startswith("assets/") and not p.endswith("/")}
        expected = {"assets/india.m3u"} | {"assets/logos/" + x for x in logos}
        require(actual == expected, "Unexpected files in APK assets")
        for path in ASSETS.rglob("*"):
            if path.is_file():
                key = "assets/" + path.relative_to(ASSETS).as_posix()
                require(apk.read(key) == path.read_bytes(), f"Bundled asset mismatch {key}")
    print(f"Verified {len(lines)//2} channels, {len(logos)} logos and {len(entries)} APK checksum(s)")


if __name__ == "__main__":
    main()
