#!/usr/bin/env python3
import argparse
from pathlib import Path
import zipfile


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--classes", required=True, type=Path)
    parser.add_argument("--resources", required=True, type=Path)
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()

    entries = {}
    for root in (args.classes, args.resources):
        if not root.is_dir():
            raise SystemExit("Missing input directory: " + str(root))
        for path in root.rglob("*"):
            if path.is_file():
                entries[path.relative_to(root).as_posix()] = path.read_bytes()

    manifest = args.manifest.read_bytes().replace(b"\r\n", b"\n").replace(b"\r", b"\n")
    entries["META-INF/MANIFEST.MF"] = manifest

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(args.output, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as jar:
        for name in sorted(entries):
            info = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            jar.writestr(info, entries[name])


if __name__ == "__main__":
    main()
