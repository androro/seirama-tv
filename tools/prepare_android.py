#!/usr/bin/env python3
"""Prepare an offline Android candidate from audited Git inputs. Never publish or sign."""
import argparse
from collections import Counter
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
from xml.etree import ElementTree
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
LEGAL = ROOT / "licenses/libvlc"
LOCK = json.loads((LEGAL / "sources.json").read_bytes())
APK_DOCS = {"GPL-3.0.txt": "LICENSE", "LICENSE.txt": "LICENSE-UPSTREAM",
            "LGPL-2.1.txt": "app/assets/LGPL-2.1.txt", "NOTICE.md": "NOTICE.md",
            "THIRD_PARTY_NOTICES.md": "THIRD_PARTY_NOTICES.md", "SOURCES.md": "SOURCES.md"}


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def digest(path, kind="sha256"):
    h = hashlib.new(kind)
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT)


def version():
    manifest = ElementTree.parse(ROOT / "app/AndroidManifest.xml").getroot()
    v = manifest.attrib["{http://schemas.android.com/apk/res/android}versionName"]
    require(re.fullmatch(r"\d+\.\d+\.\d+", v), "Unexpected version")
    return v


def catalog():
    rows = (LEGAL / "catalog.tsv").read_text(encoding="utf8").splitlines()
    names = [row.split("\t")[1] for row in rows]
    expected = {item["id"] + ".txt" for item in LOCK["archives"] if not item["id"].startswith("maven.")}
    require(set(names) == expected and len(names) == len(expected), "Notice catalog mismatch")
    require({p.name for p in LEGAL.iterdir()} == expected | {"modules.tsv", "sources.json", "catalog.tsv"},
            "Unexpected file in the LibVLC assets")
    for name in names:
        require(re.fullmatch(r"[\w-]+\.txt", name) and (LEGAL / name).stat().st_size, "Missing license " + name)
    require(LOCK["aar"] in (ROOT / "build.sh").read_text(encoding="utf8"), "Update the AAR pin")
    refs = json.loads((ROOT / "docs/libvlc/contrib.json").read_bytes())
    abi_names = {"arm": "armeabi-v7a", "arm64": "arm64-v8a", "x86": "x86", "x86_64": "x86_64"}
    require(set(refs["architectures"]) == set(abi_names), "Missing reference architecture")
    for arch, abi in abi_names.items():
        require(abi in LOCK["abis"], "Unknown ABI")
        libs = refs["architectures"][arch]["libraries"]
        require(libs and len(libs) == len(set(libs)), "Missing or repeated library")
        for lib in libs:
            require(refs["sources"].get(lib, "") + ".txt" in expected, "No source mapped to " + lib)
    print("Verified", len(names), "LibVLC notice entries and", len(refs["sources"]), "reference libraries")


def check_apk(apk):
    catalog()
    with ZipFile(apk) as z:
        require(not any(n > 1 for n in Counter(z.namelist()).values()), "Duplicate APK member")
        expected = {f"lib/{abi}/{name}": sha for abi, x in LOCK["abis"].items()
                    for name, sha in x["files"].items()}
        require({n for n in z.namelist() if n.endswith(".so")} == set(expected), "Unexpected ABI or native module")
        for name, sha in expected.items():
            require(hashlib.sha256(z.read(name)).hexdigest() == sha, "Native mismatch: " + name)
        for name, path in APK_DOCS.items():
            require(z.read("assets/" + name) == (ROOT / path).read_bytes(), "Notice mismatch: " + name)
        for f in LEGAL.iterdir():
            require(z.read("assets/libvlc/" + f.name) == f.read_bytes(), "Notice mismatch: " + f.name)
    print("Verified", len(expected), "native binaries and packaged texts")


def sources(folder, fetch):
    folder.mkdir(parents=True, exist_ok=True)
    result = {}
    for item in LOCK["archives"]:
        name = item["name"]
        require(re.fullmatch(r"[\w.+-]+", name) and name not in result and name not in (".", ".."),
                "Invalid source path")
        p = folder / name
        require(not p.is_symlink(), "Unexpected source symlink")
        if fetch and not p.exists():
            require(item["url"].startswith("https://"), "Expected an HTTPS source")
            with tempfile.TemporaryDirectory(dir=folder) as temp:
                tmp = Path(temp) / "download"
                with urllib.request.urlopen(item["url"], timeout=120) as resp, tmp.open("wb") as out:
                    require(resp.geturl().startswith("https://"), "Insecure redirect")
                    shutil.copyfileobj(resp, out)
                require(digest(tmp) == item["sha256"], "Source changed: " + name)
                tmp.replace(p)
        require(p.is_file() and digest(p) == item["sha256"], "Missing or modified source: " + name)
        if "sha512" in item:
            require(digest(p, "sha512") == item["sha512"], "Recipe mismatch: " + name)
        result[name] = p
    meta = json.loads(result["libvlc-all-" + LOCK["version"] + ".module"].read_bytes())
    meta_files = {f["name"]: f["sha256"] for v in meta["variants"] for f in v.get("files", [])}
    base = "libvlc-all-" + LOCK["version"]
    require(meta_files[base + ".aar"] == LOCK["aar"] and
            meta_files[base + "-sources.jar"] == digest(result[base + "-sources.jar"]), "Maven pin mismatch")
    print("Verified", len(result), "upstream files")
    return result


def check_signer(apk, production):
    sdk = Path(os.environ["ANDROID_HOME"]) / "build-tools"
    candidates = sorted(sdk.glob("*/lib/apksigner.jar"))
    require(candidates, "Set ANDROID_HOME to an SDK with apksigner")
    cert = subprocess.check_output(["java", "-jar", str(candidates[-1]), "verify", "--print-certs", str(apk)],
                                   encoding="utf8")
    tool = candidates[-1].parent.parent / ("aapt2.exe" if os.name == "nt" else "aapt2")
    package = subprocess.check_output([str(tool), "dump", "badging", str(apk)], encoding="utf8", errors="replace").splitlines()[0]
    code = ElementTree.parse(ROOT / "app/AndroidManifest.xml").getroot().attrib["{http://schemas.android.com/apk/res/android}versionCode"]
    require(f"name='app.seirama.tv' versionCode='{code}' versionName='{version()}'" in package, "Wrong application or version")
    if production:
        cfg = (ROOT / "release.properties").read_text(encoding="utf8")
        pin = re.search(r"^certificate_sha256=([0-9a-f]{64})$", cfg, re.M)
        require(pin and ("Signer #1 certificate SHA-256 digest: " + pin[1]) in cert.splitlines(),
                "No matching production certificate. Use a draft only.")
        require("CN=Android Debug" not in cert and apk.name == "SeiramaTV.apk", "Debug APK refused")
        require(not git("diff", "--cached", "--name-only", "HEAD"), "Commit the reviewed source tree before release")


def archive(dest, inputs, upstream):
    with ZipFile(dest, "x") as z:
        for name, path in sorted(inputs.items()):
            entry = ZipInfo("SeiramaTV/" + name)
            entry.compress_type = ZIP_DEFLATED
            entry.external_attr = (0o100755 if name.endswith(".sh") else 0o100644) << 16
            z.writestr(entry, path.read_bytes())
        for name, path in sorted(upstream.items()):
            with z.open(ZipInfo("upstream/" + name), "w") as out, path.open("rb") as f:
                shutil.copyfileobj(f, out)
    with ZipFile(dest) as z:
        require(z.testzip() is None, "Corrupt source archive")
        for item in LOCK["archives"]:
            require(hashlib.sha256(z.read("upstream/" + item["name"])).hexdigest() == item["sha256"],
                    "Source archive changed while packing")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", required=True, type=Path)
    parser.add_argument("--sources", type=Path)
    parser.add_argument("--fetch", action="store_true")
    parser.add_argument("--output", type=Path, help="New folder, outside tracked source")
    parser.add_argument("--release", action="store_true", help="Require a production signer and a clean commit")
    parser.add_argument("--native-review", type=Path, help="Reviewed public build evidence for this exact APK")
    args = parser.parse_args()
    check_apk(args.apk)
    check_signer(args.apk, args.release)
    if args.release:
        require(args.native_review and args.native_review.is_file(), "Native review is missing")
        report = args.native_review.read_text(encoding="utf8")
        require(all(x in report for x in [digest(args.apk), LOCK["aar"], *LOCK["abis"]]),
                "Review must identify both hashes and each ABI")
    if not args.output:
        require(not args.fetch and not args.release, "Supply an output directory")
        return
    require(args.sources and not args.output.exists(), "Use --sources and a new --output directory")
    require(not git("diff", "--name-only") and not git("ls-files", "--others", "--exclude-standard"),
            "Review the working tree and stage intended changes first")
    subprocess.run([sys.executable, str(ROOT / "tools/audit.py")], check=True)
    upstream = sources(args.sources, args.fetch)
    tree = git("write-tree").decode().strip()
    with tempfile.TemporaryDirectory(dir=ROOT) as temp:
        exported = Path(temp) / "tree"
        exported.mkdir()
        # A relative prefix avoids Windows drive-letter and sandbox path conversion.
        git("checkout-index", "--all", "--prefix=" + exported.relative_to(ROOT).as_posix() + "/")
        inputs = {p.relative_to(exported).as_posix(): p for p in exported.rglob("*") if p.is_file()}
        listed = {name.decode("utf-8") for name in git("ls-files", "-z").split(b"\0") if name}
        require(inputs and set(inputs) == listed and all(not p.is_symlink() for p in inputs.values()), "Invalid export")
        require(tree == git("write-tree").decode().strip(), "Index changed")
        version_name = version()
        stub = "SeiramaTV-" + version_name
        args.output.mkdir(parents=True)
        apk_name = "SeiramaTV.apk" if args.release else stub + "-TEST-ONLY.apk"
        archive(args.output / (stub + "-sources.zip"), inputs, upstream)
        shutil.copyfile(args.apk, args.output / apk_name)
        for name in ("LICENSE", "LICENSE-UPSTREAM", "NOTICE.md", "THIRD_PARTY_NOTICES.md", "SOURCES.md", "CHANGELOG.md"):
            shutil.copyfile(exported / name, args.output / name)
        if args.release:
            shutil.copyfile(args.native_review, args.output / "NATIVE-REVIEW.md")
        else:
            (args.output / "DRAFT.txt").write_text("Local test only. Do not publish. Review native inputs and sign a clean build.\n", encoding="utf8")
        (args.output / "BUILD.txt").write_text(f"Seirama TV {version_name}\nGit tree {tree}\nLibVLC AAR {LOCK['aar']}\n", encoding="ascii")
        lines = [digest(f) + "  " + f.name for f in sorted(args.output.iterdir()) if f.is_file()]
        (args.output / "SHA256SUMS").write_bytes(("\n".join(lines) + "\n").encode())
        print("Prepared locally:", args.output)


if __name__ == "__main__":
    main()
