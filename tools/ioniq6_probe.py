#!/usr/bin/env python3
"""Read-only Ioniq 6 (CE1 EV) head-unit probe.

Checks everything the fork's vehicle profile asserts, before anything is installed.
It reads and pulls; it never pushes, writes, sets a property, starts a service, reboots,
or calls a vehicle setter. The only adb verbs used are `shell` with read-only commands,
`pull`, and `get-state`.

    python3 tools/ioniq6_probe.py --adb /path/to/adb --out build/ioniq6-probe.json

What it tells you:

  identity        whether this unit matches Ioniq6CeevV015's seven pinned properties
  framework       whether the five pinned /system files and automotive-service.* still
                  hash to what the profile expects (so FrameworkStateVerifier will pass)
  services        whether tm_hscan_service and com.hkmc.micom.bcm are registered
  transport       whether hscand is listening on the abstract hscan_mux socket
  nemesis         the NEMESIS version and what LivePatch currently has mounted
  audio           the spec step that gates the front/rear route

A FAIL on identity or framework means the app will refuse to read the car, by design.
"""
import argparse
import hashlib
import json
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

# Ioniq6CeevV015.create(): the identity the profile pins.
IDENTITY = {
    "ro.build.fingerprint": "ecohmc/wp_daudioplus_ecohmcse_us/wp_daudioplus_ecohmcse_us:4.4.2/KVT49L/eng.vmadmin.20260507.105522:user/dev-keys",
    "ro.product.name": "wp_daudioplus_ceev_us",
    "ro.build.version.incremental": "eng.vmadmin.20260507.105522",
    "ro.build.version.release": "4.4.2",
    "ro.hardware": "tcc803x",
    "ro.build.product": "CEEV.USA.0000.V015.012.260507",
    "sys.product.partnumber": "96560KL200",
}

# Ioniq6CeevV015.FRAMEWORK: path -> (sha256, bytes).
FRAMEWORK = {
    "/system/framework/automotive.odex": ("408b426e14b3f8dfdf1926e608e4f02689e89fc386b7f93a97f261ac5b6e4287", 5323528),
    "/system/framework/com.hkmc.ext.hcan.odex": ("97ba9d0ad42bce7517734322632fb12bd90b7e596aae571110f066a402317f36", 216720),
    "/system/framework/com.infobank.odex": ("4a5f261284caa8e678ebb676c7e62e2c70b6023b28b400645ff09b978ce56391", 3337840),
    "/system/framework/framework2.odex": ("8c02d6beba727b88a05489586b8183c4ecb4348404a0899cb4cb746a19c2e6b6", 1921072),
    "/system/bin/hscand": ("04ad3867bfc4a7382c5c5fb5430916bcaa1646ab5cb78eacfdef6a3c72116f0f", 13584),
    "/system/framework/automotive-service.jar": ("53d472c1f2c1f305ff4ba2430340380e06fb41330fa21bb8b74379d8ed1a4f1a", 313),
    "/system/framework/automotive-service.odex": ("afbc60509dd8a8fbac842523bf618424c088685d832a125a84d1d11dc1770bd4", 4921208),
}

# The five entries above that are the manifest's "common" list, plus the pair that
# decide the framework state. hscand being identical to the Grandeur's build is why the
# hscan_mux framing could be reused unchanged.
SERVICES = ("tm_hscan_service", "com.hkmc.micom.bcm")
EXTRA_PROPERTIES = (
    "ro.product.opt.stepofspec",      # BuildInfo.STEP_OF_SPEC; the front/rear route needs >= 55
    "ro.daudio.telematics.features",  # index 3 is the GEN3 CAN flag
    "ro.mobis.targetdir",
    "ro.product.vehicleinfo",
    "ro.product.ota.vehiclename",
    "ro.board.platform",
    "ro.product.cpu.abi",
    "ro.build.version.sdk",
)
MIN_SPEC_STEP = 55


class Stop(RuntimeError):
    pass


class Unit:
    """Read-only adb access to one unit."""

    def __init__(self, adb: str):
        self.adb = adb
        self.transcript = []

    def _run(self, args, timeout=60, binary=False):
        command = [self.adb] + args
        self.transcript.append(" ".join(args))
        done = subprocess.run(command, capture_output=True, timeout=timeout)
        if done.returncode != 0:
            text = done.stderr.decode("utf-8", "replace").strip()
            raise Stop(f"adb {' '.join(args)} failed: {text or done.returncode}")
        return done.stdout if binary else done.stdout.decode("utf-8", "replace")

    def shell(self, command, timeout=60):
        return self._run(["shell", command], timeout=timeout).replace("\r\n", "\n")

    def pull(self, remote: str, local: Path):
        self._run(["pull", remote, str(local)], timeout=300)

    def state(self):
        return self._run(["get-state"], timeout=20).strip()


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for block in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def properties(unit: Unit) -> dict:
    text = unit.shell("getprop")
    found = {}
    for line in text.splitlines():
        match = re.fullmatch(r"\[(.*?)\]: \[(.*)\]", line.strip())
        if match:
            found[match.group(1)] = match.group(2)
    if not found:
        raise Stop("getprop returned nothing readable")
    return found


def check_identity(found: dict) -> dict:
    result = {"ok": True, "observed": {}, "mismatched": []}
    for key, expected in IDENTITY.items():
        actual = found.get(key, "")
        result["observed"][key] = actual
        if actual != expected:
            result["ok"] = False
            result["mismatched"].append({"key": key, "expected": expected, "observed": actual})
    return result


def check_framework(unit: Unit, work: Path) -> dict:
    result = {"ok": True, "files": {}}
    for remote, (expected, size) in FRAMEWORK.items():
        entry = {"expected_sha256": expected, "expected_bytes": size}
        local = work / remote.replace("/", "_")
        try:
            unit.pull(remote, local)
            entry["observed_bytes"] = local.stat().st_size
            entry["observed_sha256"] = sha256(local)
            entry["ok"] = (entry["observed_sha256"] == expected
                           and entry["observed_bytes"] == size)
        except Stop as failure:
            entry["ok"] = False
            entry["error"] = str(failure)
        if not entry["ok"]:
            result["ok"] = False
        result["files"][remote] = entry
        if local.exists():
            local.unlink()
    listing = unit.shell("ls /system/framework/")
    result["automotive_service_odex_listed"] = "automotive-service.odex" in listing.split()
    # FrameworkStateVerifier calls this state "original": the stock jar with its odex present.
    result["expected_state"] = "original"
    return result


def check_services(unit: Unit) -> dict:
    listing = unit.shell("service list")
    result = {"ok": True, "found": {}}
    for name in SERVICES:
        present = re.search(r"^\s*\d+\s+" + re.escape(name) + r":", listing, re.M) is not None
        result["found"][name] = present
        if not present:
            result["ok"] = False
    return result


def check_transport(unit: Unit) -> dict:
    sockets = unit.shell("cat /proc/net/unix")
    listening = [line for line in sockets.splitlines() if "hscan_mux" in line]
    processes = unit.shell("ps")
    return {
        "ok": bool(listening),
        "hscan_mux_socket_lines": listening,
        "hscand_running": bool(re.search(r"\bhscand\b", processes)),
        "note": "The app connects to hscan_mux read-only and never writes to it.",
    }


def check_nemesis(unit: Unit) -> dict:
    result = {}
    for key, command in (("version", "nemesis version"),
                         ("livepatch_status", "nemesis livepatch status"),
                         ("packages", "nemesis pkg-list")):
        try:
            result[key] = unit.shell(command, timeout=40).strip()
        except Stop as failure:
            result[key] = f"unavailable: {failure}"
    expected = "1.17.1"
    result["profile_requires"] = expected
    result["ok"] = expected in str(result.get("version", ""))
    return result


def check_audio(found: dict) -> dict:
    raw = found.get("ro.product.opt.stepofspec", "")
    try:
        step = int(raw)
    except ValueError:
        step = -1
    return {
        "ok": step >= MIN_SPEC_STEP,
        "step_of_spec": step,
        "minimum": MIN_SPEC_STEP,
        "note": ("StreamType.NAVI is 3 and VolumeGroup.VOLUMEGROUP_NAVI is 6 in this "
                 "firmware, the same as the Grandeur's, so the OEM mix route is reused. "
                 "The app logs the group it actually reads as oem_mix_volume_group."),
    }


def gen3_flag(found: dict) -> dict:
    raw = found.get("ro.daudio.telematics.features", "")
    # BuildInfo reads index 3 of this string, padding a short value with '0'.
    code = raw[3] if len(raw) > 3 else "0"
    value = ord(code) - 0x30
    return {
        "raw": raw,
        "derived_gen3can": value,
        "note": ("1 means this unit publishes the GEN3 CAN matrix. The Grandeur reads 0. "
                 "That is why the fork does not reuse the Grandeur's MICOM function "
                 "codes and reads the audited getters instead."),
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--adb", default="adb", help="Path to adb (default: adb on PATH)")
    parser.add_argument("--out", type=Path, help="Write the full report here as JSON")
    args = parser.parse_args()

    adb = shutil.which(args.adb) or (args.adb if Path(args.adb).is_file() else None)
    if not adb:
        raise Stop("adb not found. Install Android SDK Platform-Tools or pass --adb.")
    unit = Unit(adb)
    state = unit.state()
    if state != "device":
        raise Stop(f"No unit ready: adb reports '{state}'")

    report = {"schemaVersion": 1, "tool": "ioniq6_probe", "profile": "ceev-usa-v015012-260507",
              "writes": 0, "vehicleSetterCalls": 0, "reboots": 0}
    found = properties(unit)
    report["identity"] = check_identity(found)
    report["extraProperties"] = {k: found.get(k, "") for k in EXTRA_PROPERTIES}
    report["gen3"] = gen3_flag(found)
    report["audio"] = check_audio(found)
    report["services"] = check_services(unit)
    report["transport"] = check_transport(unit)
    report["nemesis"] = check_nemesis(unit)
    with tempfile.TemporaryDirectory() as directory:
        report["framework"] = check_framework(unit, Path(directory))
    report["adbCommands"] = unit.transcript

    order = ("identity", "framework", "services", "transport", "nemesis", "audio")
    print()
    for section in order:
        ok = report[section].get("ok")
        print(f"  {'PASS' if ok else 'FAIL'}  {section}")
    print(f"\n  GEN3 CAN flag: {report['gen3']['derived_gen3can']} "
          f"(1 = this car's matrix, as the fork expects)")
    print(f"  spec step:     {report['audio']['step_of_spec']}")

    if not report["identity"]["ok"]:
        print("\n  Identity differs from the pinned profile:")
        for item in report["identity"]["mismatched"]:
            print(f"    {item['key']}\n      expected {item['expected']}\n      observed {item['observed']}")
        print("  Update Ioniq6CeevV015 and tools/ioniq6_probe.py together, or the app will"
              "\n  refuse to read the car. A firmware update changes these.")
    if not report["framework"]["ok"]:
        print("\n  Framework state differs. Each mismatch:")
        for path, entry in report["framework"]["files"].items():
            if not entry.get("ok"):
                print(f"    {path}: {entry.get('error') or entry.get('observed_sha256')}")
        print("  A LivePatch package that patches one of these files will show up here."
              "\n  `nemesis livepatch status` says what is mounted.")

    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(f"\n  full report: {args.out}")
    everything = all(report[section].get("ok") for section in order)
    print(f"\n  {'Ready to install.' if everything else 'Not ready: see the failures above.'}\n")
    return 0 if everything else 2


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Stop as stop:
        print(f"error: {stop}", file=sys.stderr)
        sys.exit(1)
    except subprocess.TimeoutExpired as slow:
        print(f"error: adb timed out: {slow}", file=sys.stderr)
        sys.exit(1)
