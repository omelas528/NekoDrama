"""Verify device shells are isolated in the compiled DEX and launcher manifests."""
import sys
import subprocess
from zipfile import ZipFile

flavor, apk, aapt = sys.argv[1:]
with ZipFile(apk) as z:
    classes = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
    for shell in ("Tv", "Mobile"):
        assert (("Lapp/nekodrama/"+shell+"ShellKt;").encode() in classes) == (shell.lower() == flavor)
    if flavor in ("mobile", "tv"):
        assert b"Landroidx/tv/material3/" not in classes
    for arch in ("arm64-v8a","armeabi-v7a","x86","x86_64"):
        assert "lib/"+arch+"/libjlibtorrent.so" in z.namelist()
    assert ("res/drawable/banner.xml" in z.namelist()) == (flavor == "tv")
manifest = subprocess.check_output([aapt,"dump","xmltree",apk,"AndroidManifest.xml"],text=True)
assert ("android.intent.category.LEANBACK_LAUNCHER" in manifest) == (flavor=="tv")
assert ("android.intent.category.LAUNCHER" in manifest) == (flavor=="mobile")
print("Verified",flavor,"layout isolation, parser ABIs and launcher")
