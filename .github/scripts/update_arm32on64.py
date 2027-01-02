"""Refresh Stylus's pinned arm32on64 release, or verify it offline with --verify APK."""

import argparse
import hashlib
import json
import re
import struct
import subprocess
import zlib
from pathlib import Path
from zipfile import ZipFile

UPSTREAM = "kanggu12/arm32on64"
PATCHES = Path(__file__).resolve().parents[2] / "patches"
GRADLE = PATCHES / "arm32on64.gradle.kts"
SLICES = PATCHES / "arm32on64.txt"
HOST = "arm64-v8a"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def bootstrap(library):
    # The Java bootstrap is embedded separately from the runtime manifest.
    matches = []
    for match in re.finditer(rb"dex\n0\d\d\x00", library):
        start = match.start()
        size, header, endian = struct.unpack_from("<III", library, start + 32)
        if header != 112 or endian != 0x12345678 or not 112 <= size <= len(library) - start:
            continue
        dex = library[start:start + size]
        if b"Larm32on64/Bootstrap;\0" not in dex:
            continue
        require(hashlib.sha1(dex[32:]).digest() == dex[12:32], "Invalid bootstrap DEX signature")
        require(zlib.adler32(dex[12:]) == struct.unpack_from("<I", dex, 8)[0], "Invalid DEX checksum")
        matches.append((start, size))
    require(len(matches) == 1, "Expected one arm32on64 bootstrap DEX")
    return matches[0]


def generate_slices(apk, version):
    # See upstream runtime/BUNDLE.md. Match embedded ELF files by content,
    # since their locations in the packer's Go library change between builds.
    with ZipFile(apk) as archive:
        library = archive.read(f"lib/{HOST}/libarm32on64.so")
        manifests = []
        for match in re.finditer(rb'\{\s*"format"\s*:', library):
            try:
                obj, _ = json.JSONDecoder().raw_decode(library[match.start():match.start() + 65536].decode("latin1"))
            except json.JSONDecodeError:
                continue
            if "runtime_version" in obj:
                manifests.append(obj)
        require(len(manifests) == 1, "Expected one embedded runtime manifest")
        manifest = manifests[0]
        require(manifest["format"] == 1 and manifest["runtime_version"] == version, "Unexpected format or version")
        require(HOST in manifest["host_abis"] and manifest["guest_abi"] == "armeabi-v7a", "Unsupported ABI")
        require(manifest["app_files"] == {
            "guest_library": "lib/{abi}/libarm32g-{name}",
            "settings": "lib/{abi}/libarm32on64-settings.so",
        }, "Upstream APK layout changed")

        offsets = [m.start() for m in re.finditer(rb"\x7fELF", library)]
        found = {"bootstrap.dex": bootstrap(library)}
        notices = set()
        for entry in manifest["files"]:
            role, path = entry["role"], entry["path"]
            if role == "notice":
                name = Path(path).name
                data = archive.read("assets/licenses/runtime/" + name)
                require(hashlib.sha256(data).hexdigest() == entry["sha256"], f"Invalid notice: {name}")
                notices.add(name)
                continue
            if role in ("proxy", "runtime") and not path.startswith(HOST + "/"):
                continue
            target = entry["install_as"].replace("{abi}", HOST)
            name = "proxy" if target == f"lib/{HOST}/{{name}}" else target.removeprefix(f"lib/{HOST}/")
            require(re.fullmatch(r"proxy|lib[\w+.-]+\.so", name) and name not in found, f"Unexpected target: {target}")
            size = entry["size"]
            require(0 < size <= len(library), f"Invalid size for {name}")
            matches = [i for i in offsets if hashlib.sha256(library[i:i + size]).hexdigest() == entry["sha256"]]
            require(len(matches) == 1, f"Expected one matching ELF for {name}, found {len(matches)}")
            found[name] = matches[0], size

        require(notices == {"NOTICES.txt", "android-NOTICE.html.gz", "ndk-NOTICE.gz"}, "License layout changed")
        require(archive.read("assets/licenses/LICENSE"), "Missing upstream license")
        require({"proxy", "libarm32.so", "libarm32s-linker.so", "libarm32s-arm32-agent.so"} <= found.keys(),
                "Missing required runtime files")
        first = ["bootstrap.dex", "proxy", "libarm32.so", "libarm32s-arm32-agent.so", "libarm32s-linker.so"]
        order = first + sorted(found.keys() - set(first))
        return "".join(f"{name} {found[name][0]} {found[name][1]}\n" for name in order)


def latest_release():
    data = subprocess.check_output(["gh", "api", f"repos/{UPSTREAM}/releases/latest"])
    release = json.loads(data)
    tag = release["tag_name"]
    require(not release["draft"] and not release["prerelease"] and re.fullmatch(r"v\d+\.\d+\.\d+", tag),
            f"Unexpected release: {tag}")
    version = tag[1:]
    name = f"arm32on64-{version}-android.apk"
    asset, = [a for a in release["assets"] if a["name"] == name]
    require(re.fullmatch(r"sha256:[a-f0-9]{64}", asset["digest"] or ""), "Missing GitHub SHA-256 digest")
    return version, asset["digest"][7:], name


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--verify", type=Path, metavar="APK", help="check the current pin and offsets without writing files")
    args = cli.parse_args()
    script = GRADLE.read_text(encoding="utf-8")
    current, = re.findall(r'^val versionTag = "(\d+\.\d+\.\d+)"$', script, re.M)
    pinned, = re.findall(r'^val checksum = "([0-9a-f]{64})"$', script, re.M)
    if args.verify:
        version, digest, apk = current, pinned, args.verify
    else:
        version, digest, name = latest_release()
        require(tuple(map(int, version.split("."))) >= tuple(map(int, current.split("."))), "Refusing downgrade")
        if version == current:
            require(digest == pinned, "Published digest changed for the pinned release")
            print(f"Already current at v{version}")
            return
        apk = PATCHES / "build" / "downloads" / f"arm32on64-{version}.apk"
        apk.parent.mkdir(parents=True, exist_ok=True)
        if not apk.exists():
            subprocess.run(["gh", "release", "download", f"v{version}", "-R", UPSTREAM,
                            "--pattern", name, "--output", str(apk)], check=True)

    require(hashlib.sha256(apk.read_bytes()).hexdigest() == digest, f"SHA-256 mismatch for {apk}")
    generated = generate_slices(apk, version)
    previous = SLICES.read_text(encoding="utf-8")
    if args.verify:
        require(generated == previous, "Regenerated offsets differ from arm32on64.txt")
        print(f"Verified {len(generated.splitlines())} offsets for v{version}")
        return

    old_names = {line.split()[0] for line in previous.splitlines()}
    new_names = {line.split()[0] for line in generated.splitlines()}
    require(old_names == new_names, f"Review changes to the runtime files: {old_names ^ new_names}")
    updated = script.replace(f'val versionTag = "{current}"', f'val versionTag = "{version}"').replace(pinned, digest)
    SLICES.write_text(generated, encoding="utf-8", newline="\n")
    GRADLE.write_text(updated, encoding="utf-8", newline="\n")
    print(f"Updated arm32on64 from v{current} to v{version} ({len(new_names)} files)")


if __name__ == "__main__":
    main()
