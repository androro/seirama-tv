"""Check the Git index without displaying file contents. Run before committing."""
from pathlib import Path
import re
import subprocess
import sys

root = Path(__file__).resolve().parents[1]


def git(*args):
    return subprocess.check_output(["git", *args], cwd=root)


blocked = re.compile(
    r"(^|/)(out|private|node_modules|webos-icons\.local|\.cache|__pycache__|\.git)(/|$)"
    r"|(^|/)(\.env.*|config\.properties.*|.*\.local(?:\..*)?|.*-settings\.json|.*\.backup\.json)$"
    r"|\.(apks?|aab|ipk|wgt|aar|jks|keystore|pfx|pem|p12|key|cer|jar|zip|7z|mp4|log|bak|db|sqlite|idsig"
    r"|bundle|hprof|kdbx|crt|der|tgz|rar|tar(?:\.\w+)?)$", re.I)
secret = re.compile(
    rb"-----BEGIN [A-Z ]*PRIVATE KEY-----|(?:gh[pousr]_|github_pat_)[A-Za-z0-9_]{30,}"
    rb"|AIza[A-Za-z0-9_-]{35}|AKIA[0-9A-Z]{16}|https?://[^/\s:@]+:[^/\s@]+@[^/\s]+"
)
files = git("ls-files", "--stage", "-z").split(b"\0")
issues = []
# One git process for the entire index, including newly staged files.
with subprocess.Popen(["git", "cat-file", "--batch"], cwd=root, stdin=subprocess.PIPE, stdout=subprocess.PIPE) as proc:
    for entry in filter(None, files):
        meta, raw = entry.split(b"\t", 1)
        mode, obj, stage = meta.split()
        name = raw.decode("utf-8", "replace")
        if blocked.search(name) or mode not in (b"100644", b"100755") or stage != b"0":
            issues.append(name)
            continue
        proc.stdin.write(obj + b"\n")
        proc.stdin.flush()
        size = int(proc.stdout.readline().split()[-1])
        data = proc.stdout.read(size)
        proc.stdout.read(1)
        if secret.search(data):
            issues.append(name)
        if name == "config.example.properties" and re.search(
                rb"(?mi)^(?:.*(?:key|token|server|secret|password|url|client_id|onvif)|city|latitude|longitude)=[^\r\n]+", data):
            issues.append(name)
    proc.stdin.close()
    if proc.wait():
        sys.exit("Cannot read staged objects")
if issues:
    sys.exit("Review these staged paths before publishing:\n" + "\n".join(issues))
if len(files) <= 1:
    sys.exit("No files in the index")
print("Checked %d indexed files for local artifacts and common credential patterns." % (len(files)-1))
