"""Check that packaging cannot select a private profile on any platform."""
from pathlib import Path
import subprocess
import sys
import tempfile
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'tools'))
import webapp

with tempfile.TemporaryDirectory() as directory:
    path = Path(directory) / "config.properties"
    path.write_text("city=TEST_ONLY\ntmdb_key=TEST_ONLY\n", encoding="utf-8")
    with patch.object(webapp, "ROOT", directory):
        for args in ([], ["--generic"], ["--preview"], ["--hd"]):
            config = webapp.config_from_args(args)
            assert config == webapp.DEFAULTS
            assert not config.get("installedApps") and not config["hideApps"]
            config["hideApps"].append("TEST_ONLY")
    for command in (["bash", "build.sh"], [sys.executable, "webos/build.py"], [sys.executable, "tizen/build.py"]):
        for args in (["--local"], ["--config", str(path)], ["--config=" + str(path)], ["--generic", "--local"]):
            result = subprocess.run(command + args, cwd=ROOT, capture_output=True)
            assert result.returncode and b"Settings on the TV" in result.stderr, (command, args, result.stderr)
for key in ("city", "longitude", "latitude", "tmdbKey"):
    assert not webapp.DEFAULTS[key]
assert not webapp.DEFAULTS["showCrypto"]
print("Shared defaults and rejected per-device build arguments OK")
