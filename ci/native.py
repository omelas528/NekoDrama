"""Fetch only the pinned, checksum-verified Android parser and Linux test JNI."""
from hashlib import sha256
from pathlib import Path
from subprocess import run
import platform
import tempfile

root = Path(__file__).resolve().parents[1] / ".native06"
root.mkdir(exist_ok=True)
files = {"jlibtorrent-android-2.1.3.3.aar": "62e436bc7869ad2d044fc998aea231424e67cdbe57f0f894a6a9f2bb2312385a"}
if platform.system() == "Linux" and platform.machine() == "x86_64":
    files["jlibtorrent-linux-x86_64-2.1.3.3.jar"] = "cd6dce04f5f2d8f183edd1aa06e0f8d31d0e197a7f994a17d226a291dfbc8528"
for name, digest in files.items():
    path = root / name
    if path.exists() and sha256(path.read_bytes()).hexdigest() == digest:
        continue
    with tempfile.TemporaryDirectory(dir=root) as tmp:
        artifact = Path(tmp) / name
        run(["curl", "--proto", "=https", "-fsSL", "--retry", "3", "--max-time", "180",
             "https://github.com/frostwire/frostwire-jlibtorrent/releases/download/release/2.1.3.3/"+name,
             "-o", str(artifact)], check=True)
        if sha256(artifact.read_bytes()).hexdigest() != digest:
            raise ValueError("Unexpected release checksum for "+name)
        artifact.replace(path)
