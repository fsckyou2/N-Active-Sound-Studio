#!/usr/bin/env python3
"""Assemble the NEMESIS package zip for the Ioniq 6 (CE1 EV) fork.

The package is the NEMESIS 1.17 (LivePatch generation, descriptor 1.2) form: a zip whose
root holds NEMESIS.data, with the tree below it copied as-is. This script does not sign
or build the APK; point it at one you already signed with your own key.

    python3 packaging/ioniq6/build_package.py \\
        --apk build/N-Active-Sound-Studio-Ioniq6.apk \\
        --packs build/packs \\
        --out build/ioniq6.activesound-0.11.0.zip

Pass --livepatch to use NEMESIS.livepatch.data, which mounts the APK into /system/app
through LivePatch instead of installing it with pm. Read the notes at the top of that
file first: the pm path is the documented one.
"""
import argparse
import hashlib
import re
import sys
import zipfile
from pathlib import Path
from typing import List, Optional

HERE = Path(__file__).resolve().parent
APK_IN_PACKAGE = "app/N-Active-Sound-Studio-Ioniq6.apk"
SCRIPTS = ("scripts/post.sh", "scripts/preun.sh")
PACK_PATTERNS = (r"studio-[A-Za-z0-9-]+\.aspack", r"studio-assets-[0-9a-f]{16}\.zip")


class Stop(RuntimeError):
    pass


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for block in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def check_apk(apk: Path) -> None:
    if not apk.is_file():
        raise Stop(f"No APK at {apk}")
    with zipfile.ZipFile(apk) as store:
        names = set(store.namelist())
        if "classes.dex" not in names or "AndroidManifest.xml" not in names:
            raise Stop(f"{apk.name} is not an APK")
        signed = any(n.startswith("META-INF/") and n.endswith((".RSA", ".DSA", ".EC"))
                     for n in names)
    if not signed:
        raise Stop(f"{apk.name} is unsigned. Sign it with apksigner before packaging: "
                   "the head unit will not install an unsigned APK, and NEMESIS clears "
                   "sys.boot_completed for the pm call only so your own signer is accepted.")


def collect_packs(folder: Optional[Path]) -> List[Path]:
    if folder is None:
        return []
    if not folder.is_dir():
        raise Stop(f"No pack directory at {folder}")
    found = []
    for item in sorted(folder.iterdir()):
        if not item.is_file():
            continue
        if any(re.fullmatch(pattern, item.name) for pattern in PACK_PATTERNS):
            found.append(item)
        else:
            print(f"  skipping {item.name}: not a studio pack name", file=sys.stderr)
    return found


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--apk", type=Path, required=True, help="Signed APK to package")
    parser.add_argument("--packs", type=Path, help="Directory holding the two studio packs")
    parser.add_argument("--out", type=Path, required=True, help="Package zip to write")
    parser.add_argument("--livepatch", action="store_true",
                        help="Use NEMESIS.livepatch.data (system-app placement)")
    args = parser.parse_args()

    descriptor = HERE / ("NEMESIS.livepatch.data" if args.livepatch else "NEMESIS.data")
    if not descriptor.is_file():
        raise Stop(f"Missing descriptor {descriptor}")
    check_apk(args.apk)
    packs = collect_packs(args.packs)

    args.out.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(args.out, "w", zipfile.ZIP_DEFLATED) as package:
        root = zipfile.ZipInfo("NEMESIS.data")
        root.external_attr = 0o100644 << 16
        root.compress_type = zipfile.ZIP_DEFLATED
        package.writestr(root, descriptor.read_bytes())
        package.write(args.apk, APK_IN_PACKAGE)
        for name in SCRIPTS:
            source = HERE / name
            if not source.is_file():
                raise Stop(f"Missing {name}")
            info = zipfile.ZipInfo(name)
            info.external_attr = 0o100755 << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            package.writestr(info, source.read_bytes())
        for pack in packs:
            package.write(pack, "packs/" + pack.name)

    print(f"{args.out}  {args.out.stat().st_size} bytes  sha256 {sha256(args.out)}")
    print(f"  descriptor: {descriptor.name}")
    print(f"  apk:        {args.apk.name}  sha256 {sha256(args.apk)}")
    for pack in packs:
        print(f"  pack:       {pack.name}  sha256 {sha256(pack)}")
    if not packs:
        print("  no packs included: put them on the unit yourself, or pass --packs")
    print("\nInstall it with NEMESIS Manager from a USB stick, or with `nemesis queue`.")
    print("Check the verdict first:  nemesis compat <zip>")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Stop as stop:
        print(f"error: {stop}", file=sys.stderr)
        sys.exit(1)
