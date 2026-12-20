#!/usr/bin/env python3
"""Checks a Play bundle (.aab) before it goes to Google Play (P5-02). Run by verify.sh and play-bundle.sh.

  bundle-check.py <app-release.aab>

- package app.rozbudget, not debuggable or test-only, target SDK >= 36 (Play's floor for new apps);
- versionCode has release notes in play/listing/en-US/changelogs/<code>.txt and is the newest there;
- the permissions are exactly the ones the policy answers rest on (docs/PLAY_CONSOLE.md): no AD_ID;
- native libraries' LOAD segments are aligned to 16 KB (Play requires 16 KB page support);
- the working name (T76) appears nowhere inside;
- signed by the upload key whose SHA-256 is in play/upload-certificate.sha256 (T80), never the app
  signing key. An unsigned bundle (a machine without the key) is reported, not failed.
Prints "BUNDLE <versionName> <versionCode>" on success.
"""
import os
import pathlib
import re
import struct
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
BUNDLETOOL = pathlib.Path(os.environ.get("BUNDLETOOL", pathlib.Path.home() / ".cache/rozbudget/bundletool/bundletool-all-1.18.3.jar"))
ANDROID = "{http://schemas.android.com/apk/res/android}"
MIN_TARGET_SDK = 36
PERMISSIONS = {
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    "android.permission.WAKE_LOCK",
    "android.permission.FOREGROUND_SERVICE",
    "app.rozbudget.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}
UPLOAD_SHA256 = ROOT / "play" / "upload-certificate.sha256"
# The app signing key (Play's copy, PROGRESS "Signing fingerprints"): a bundle must never carry it.
APP_SIGNING_SHA1_PREFIX = "C3:14:03:E6"


def load_aligns(data):
    if data[:4] != b"\x7fELF":
        return []
    is64, endian = data[4] == 2, "<" if data[5] == 1 else ">"
    phoff = struct.unpack_from(endian + ("Q" if is64 else "I"), data, 0x20 if is64 else 0x1C)[0]
    phentsize, phnum = struct.unpack_from(endian + "HH", data, 0x36 if is64 else 0x2A)
    aligns = []
    for i in range(phnum):
        off = phoff + i * phentsize
        if struct.unpack_from(endian + "I", data, off)[0] == 1:  # PT_LOAD
            aligns.append(struct.unpack_from(endian + ("Q" if is64 else "I"), data, off + (48 if is64 else 28))[0])
    return aligns


def main():
    aab = pathlib.Path(sys.argv[1])
    errors = []
    manifest = subprocess.run(["java", "-jar", str(BUNDLETOOL), "dump", "manifest", "--bundle", str(aab)],
                              capture_output=True, text=True, check=True).stdout
    root = ET.fromstring(manifest)
    package = root.get("package")
    code = int(root.get(ANDROID + "versionCode"))
    name = root.get(ANDROID + "versionName")
    sdk = root.find("uses-sdk")
    target = int(sdk.get(ANDROID + "targetSdkVersion")) if sdk is not None else 0
    app = root.find("application")
    perms = {p.get(ANDROID + "name") for p in root.iter("uses-permission")}

    if package != "app.rozbudget":
        errors.append(f"package {package}")
    if target < MIN_TARGET_SDK:
        errors.append(f"targetSdk {target} < {MIN_TARGET_SDK}")
    if app is not None and (app.get(ANDROID + "debuggable") == "true" or app.get(ANDROID + "testOnly") == "true"):
        errors.append("debuggable or testOnly")
    if perms != PERMISSIONS:
        errors.append(f"permissions changed: added {sorted(perms - PERMISSIONS)}, removed {sorted(PERMISSIONS - perms)}")

    notes = [int(p.stem) for p in (ROOT / "play/listing/en-US/changelogs").glob("*.txt") if p.stem.isdigit()]
    if code not in notes:
        errors.append(f"no release notes play/listing/en-US/changelogs/{code}.txt")
    elif code != max(notes):
        errors.append(f"versionCode {code} is older than the newest release notes ({max(notes)})")

    old = "yldneps"[::-1].encode()
    with zipfile.ZipFile(aab) as z:
        for entry in z.namelist():
            data = z.read(entry)
            if entry.endswith(".so"):
                aligns = load_aligns(data)
                if not aligns or min(aligns) < 16384:
                    errors.append(f"{entry}: LOAD alignment {aligns}, need 16384")
            if old in data.lower() or old in entry.lower().encode():
                errors.append(f"{entry}: contains the working name (T76)")

    cert = subprocess.run(["keytool", "-printcert", "-jarfile", str(aab)], capture_output=True, text=True).stdout
    sha256 = re.search(r"SHA256:\s*([0-9A-F:]+)", cert)
    sha1 = re.search(r"SHA1:\s*([0-9A-F:]+)", cert)
    if not sha256:
        print("note: the bundle is unsigned (no upload key on this machine)")
    else:
        if sha1 and sha1.group(1).startswith(APP_SIGNING_SHA1_PREFIX):
            errors.append("signed with the app signing key; Play bundles are signed with the upload key (T80)")
        if UPLOAD_SHA256.is_file() and sha256.group(1) != UPLOAD_SHA256.read_text().strip():
            errors.append("signed by a key other than the upload key in play/upload-certificate.sha256")

    for e in errors:
        print("FAIL:", e, file=sys.stderr)
    if errors:
        sys.exit(1)
    print(f"BUNDLE {name} {code}")


if __name__ == "__main__":
    main()
