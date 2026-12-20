#!/usr/bin/env python3
"""Regenerate Base64 DEX Kotlin wrappers from compiled helper classes.dex files.

Usage:
    python scripts/gen_dex_kt.py [--work-dir PATH]

Default work dir is appforge-patches/build/helper-dex (populated by
scripts/build-helper-dex.ps1). Files are only rewritten when their content
actually changes, keeping generated diffs quiet.
"""

from __future__ import annotations

import argparse
import base64
import os
import pathlib
import sys

REPO = pathlib.Path(__file__).resolve().parents[1]
DEFAULT_WORK = REPO / "appforge-patches" / "build" / "helper-dex"

TARGETS = [
    (
        "out-settings/classes.dex",
        "appforge-patches/src/main/kotlin/dev/appforge/patches/youtube/settings/AppForgeSettingsDex.kt",
        "dev.appforge.patches.youtube.settings",
        "AppForgeSettingsDex",
        "Base64-encoded DEX for the injected dev.appforge.settings runtime helper, theme engine and settings activity.",
    ),
    (
        "out-diag/classes.dex",
        "appforge-patches/src/main/kotlin/dev/appforge/patches/youtube/diag/CloneDiagDex.kt",
        "dev.appforge.patches.youtube.diag",
        "CloneDiagDex",
        "Base64-encoded DEX for the injected dev.appforge.diag.CloneDiag helper.",
    ),
    (
        "out-streams/classes.dex",
        "appforge-patches/src/main/kotlin/dev/appforge/patches/youtube/spoof/SpoofStreamsDex.kt",
        "dev.appforge.patches.youtube.spoof",
        "SpoofStreamsDex",
        "Base64-encoded DEX for the injected dev.appforge.streams.SpoofStreams helper.",
    ),
]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--work-dir",
        default=os.environ.get("APPFORGE_HELPER_BUILD", str(DEFAULT_WORK)),
        help="Directory containing out-settings/out-diag/out-streams",
    )
    args = parser.parse_args()
    work = pathlib.Path(args.work_dir)
    wrote = 0
    for rel_src, rel_dst, pkg, obj, doc in TARGETS:
        dex_path = work / rel_src
        if not dex_path.exists():
            print(f"missing {rel_src}")
            continue
        data = base64.b64encode(dex_path.read_bytes()).decode("ascii")
        chunks = [data[i : i + 100] for i in range(0, len(data), 100)]
        lines = [
            f"package {pkg}",
            "",
            f"/** {doc} */",
            f"internal object {obj} {{",
            '    val BASE64: String = listOf(',
        ]
        for index, chunk in enumerate(chunks):
            suffix = "," if index < len(chunks) - 1 else ""
            lines.append(f'        "{chunk}"{suffix}')
        lines += ['    ).joinToString("")', "}", ""]
        content = "\n".join(lines)
        dst = REPO / rel_dst
        dst.parent.mkdir(parents=True, exist_ok=True)
        if dst.exists() and dst.read_text(encoding="utf-8") == content:
            print(f"{rel_dst} unchanged ({len(data)})")
            continue
        dst.write_text(content, encoding="utf-8")
        print(f"{rel_dst} written ({len(data)})")
        wrote += 1
    print(f"updated {wrote} generated DEX wrapper(s)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
