#!/usr/bin/env python3
"""Find candidate target methods for AppForge fingerprints in a real APK.

Fingerprints are anchored on strings, names, return types and opcode patterns,
so this script lists methods that match those filters and prints the signature
plus the method's first opcodes. Use the output to build fingerprints that
actually match a specific app release.

Requirements:
    python -m pip install androguard

Examples:
    python tools/dexscan.py --apk app.apk --strings ad_break,ad_signals
    python tools/dexscan.py --apk app.apk --strings offline_download --return Z
    python tools/dexscan.py --apk app.apk --name background --return Z,V
    python tools/dexscan.py --apk app.apk --name download --limit 20
"""

from __future__ import annotations

import argparse
import sys
import zipfile


def iter_dex(apk_path: str):
    """Yield (entry_name, bytes) for every classes*.dex in the APK."""
    with zipfile.ZipFile(apk_path) as archive:
        for name in archive.namelist():
            if name.endswith(".dex"):
                yield name, archive.read(name)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", required=True, help="APK to inspect")
    parser.add_argument("--strings", default="", help="comma-separated string anchors")
    parser.add_argument(
        "--name",
        default="",
        help="only classes or methods whose name contains this substring (case-insensitive)",
    )
    parser.add_argument("--return", dest="returns", default="", help="return types, e.g. V,Z")
    parser.add_argument("--limit", type=int, default=40, help="max matches (default 40)")
    parser.add_argument("--ops", type=int, default=10, help="opcodes to print (default 10)")
    args = parser.parse_args()

    anchors = [a.strip() for a in args.strings.split(",") if a.strip()]
    name_filter = args.name.strip().lower()
    wanted_returns = {r.strip() for r in args.returns.split(",") if r.strip()}

    if not anchors and not name_filter:
        print("Provide --strings and/or --name", file=sys.stderr)
        return 2

    try:
        from androguard.core.dex import DEX
    except ImportError:
        print("androguard is required: python -m pip install androguard", file=sys.stderr)
        return 2

    # androguard logs every DEX chunk at DEBUG level; keep the output readable.
    try:
        from loguru import logger

        logger.remove()
    except Exception:  # noqa: BLE001 - logging is optional
        pass

    found = 0
    for dex_name, data in iter_dex(args.apk):
        try:
            dex = DEX(data)
        except Exception as error:  # noqa: BLE001 - report and continue
            print(f"{dex_name}: parse error: {error}", file=sys.stderr)
            continue

        for cls in dex.get_classes():
            class_name = cls.get_name()
            class_matches = name_filter and name_filter in class_name.lower()

            for method in cls.get_methods():
                method_name = method.get_name()
                if (
                    name_filter
                    and not class_matches
                    and name_filter not in method_name.lower()
                ):
                    continue

                code = method.get_code()
                if code is None:
                    continue

                descriptor = method.get_descriptor()  # e.g. (II)V
                return_type = descriptor[descriptor.rfind(")") + 1:]
                if wanted_returns and return_type not in wanted_returns:
                    continue

                matched: list[str] = []
                opcodes: list[str] = []
                for instruction in code.get_bc().get_instructions():
                    opcode = instruction.get_name()
                    if opcode == "const-string":
                        value = instruction.get_string()
                        if any(anchor in value for anchor in anchors) and value not in matched:
                            matched.append(value)
                    if len(opcodes) < args.ops:
                        opcodes.append(opcode)

                if anchors and not matched:
                    continue

                note = f" [{', '.join(matched)}]" if matched else ""
                print(f"{class_name}->{method_name}{descriptor}{note} ops={','.join(opcodes)}")

                found += 1
                if found >= args.limit:
                    print(f"... stopped at limit {args.limit}")
                    return 0

    print(f"--- {found} match(es) ---")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
