#!/usr/bin/env python3
"""Build and sign the tool packs, then point the app's catalog at them.

Usage: build_packs.py <release tag> <output dir>
Signing comes from app/release.keystore and the RELEASE_* variables, the same
key as the app: release builds only accept packs with the app's signature.
Run this before building the app, so the new checksums end up inside it.
"""
import glob
import hashlib
import json
import os
import subprocess
import sys

tag, out = sys.argv[1], sys.argv[2]
CATALOG = "app/src/main/assets/packs.json"
BASE = f"https://github.com/johntezali56/Managermp/releases/download/{tag}"

with open(CATALOG, encoding="utf-8-sig") as f:
    catalog = json.load(f)

ids = [pack["id"] for pack in catalog["packs"]]
subprocess.run(["./gradlew", "--no-daemon"] + [f":packs:pack-{i}:assembleRelease" for i in ids], check=True)

apksigner = sorted(glob.glob(os.path.join(os.environ["ANDROID_HOME"], "build-tools", "*", "apksigner")))[-1]
os.makedirs(out, exist_ok=True)


def sign(source, name):
    target = os.path.join(out, name)
    subprocess.run([apksigner, "sign", "--ks", "app/release.keystore",
                    "--ks-key-alias", os.environ["RELEASE_KEY_ALIAS"],
                    "--ks-pass", "env:RELEASE_STORE_PASSWORD",
                    "--key-pass", "env:RELEASE_KEY_PASSWORD",
                    "--out", target, source], check=True)
    if os.path.exists(target + ".idsig"):
        os.remove(target + ".idsig")
    with open(target, "rb") as f:
        return f"{BASE}/{name}", hashlib.sha256(f.read()).hexdigest()


for pack in catalog["packs"]:
    built = glob.glob(f"packs/pack-{pack['id']}/build/outputs/apk/release/*.apk")
    if not built:
        sys.exit(f"No APK built for pack {pack['id']}")
    abis = pack.get("abiDownloads")
    if abis:
        for abi, entry in abis.items():
            (source,) = [p for p in built if f"-{abi}-" in os.path.basename(p)]
            entry["apkUrl"], entry["sha256"] = sign(source, f"pack-{pack['id']}-{abi}.apk")
        built = [p for p in built if "-universal-" in os.path.basename(p)]
    (source,) = built
    pack["apkUrl"], pack["sha256"] = sign(source, f"pack-{pack['id']}.apk")

with open(CATALOG, "w", encoding="utf-8") as f:
    json.dump(catalog, f, indent=2)
    f.write("\n")
print(f"Built and signed packs: {', '.join(ids)}")
