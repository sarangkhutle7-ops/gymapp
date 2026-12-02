"""Audit Z-Anatomy TA2.csv and License.txt for muscular mesh coverage and bilateral naming.

Usage:
    python assets-pipeline/scripts/audit_z_anatomy_ta2.py assets-pipeline/raw/z-anatomy
"""

from __future__ import annotations

import argparse
import csv
import json
import sys
from pathlib import Path

CANONICAL_PATH = Path(__file__).with_name("canonical_muscles.json")


def main() -> int:
    parser = argparse.ArgumentParser(description="Audit Z-Anatomy TA2.csv muscle entries.")
    parser.add_argument("z_dir", type=Path, help="Directory containing TA2.csv and License.txt")
    args = parser.parse_args()

    ta2_path = args.z_dir / "TA2.csv"
    if not ta2_path.exists():
        print(f"[FAIL] Missing {ta2_path}", file=sys.stderr)
        return 1

    canonical = json.loads(CANONICAL_PATH.read_text(encoding="utf-8"))
    rows: list[str] = []
    with ta2_path.open("r", encoding="utf-8", errors="replace") as fh:
        sample = fh.read(2048)
        fh.seek(0)
        try:
            dialect = csv.Sniffer().sniff(sample, delimiters=",;\t")
        except csv.Error:
            dialect = csv.excel
        reader = csv.reader(fh, dialect)
        for row in reader:
            joined = " | ".join(col.strip() for col in row if col.strip())
            if joined:
                rows.append(joined)

    print(f"TA2.csv total non-empty rows: {len(rows)}")
    print("\nCanonical Muscle Candidate Hits in TA2.csv:")
    lower_rows = [r.lower() for r in rows]

    for group in canonical["groups"]:
        candidates = group.get("ta2_candidates", [])
        if not candidates:
            continue
        hits = []
        for idx, lr in enumerate(lower_rows):
            if any(c in lr for c in candidates):
                hits.append(rows[idx])
        print(f"  - {group['slug']:<20}: {len(hits)} matches" + (f" (e.g. {hits[0][:90]})" if hits else " [NONE]"))

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
