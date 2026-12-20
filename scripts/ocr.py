#!/usr/bin/env python3
"""Run RapidOCR on a screenshot and print text boxes with confidence."""

import io
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")

from rapidocr_onnxruntime import RapidOCR

if len(sys.argv) < 2:
    print("usage: python scripts/ocr.py <image>", file=sys.stderr)
    sys.exit(2)

ocr = RapidOCR()
result, _ = ocr(sys.argv[1])
if not result:
    print("NO TEXT")
else:
    for box, text, score in result:
        xs = [pt[0] for pt in box]
        ys = [pt[1] for pt in box]
        print(f"{int(min(xs))},{int(min(ys))}-{int(max(xs))},{int(max(ys))} | {text} ({float(score):.2f})")
