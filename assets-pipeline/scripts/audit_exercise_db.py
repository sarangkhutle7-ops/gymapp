"""Audit a downloaded exercise dataset (e.g., yuhonas/free-exercise-db) for license and schema readiness.

Usage:
    python assets-pipeline/scripts/audit_exercise_db.py assets-pipeline/raw/free-exercise-db
"""

from __future__ import annotations

import argparse
import json
import sys
from collections import Counter
from pathlib import Path


def main() -> int:
    parser = argparse.ArgumentParser(description="Audit exercise dataset license and schema.")
    parser.add_argument("dataset_dir", type=Path, help="Directory containing LICENSE and exercises.json")
    args = parser.parse_args()

    license_path = args.dataset_dir / "LICENSE.md"
    if not license_path.exists():
        license_path = args.dataset_dir / "LICENSE"
    exercises_path = args.dataset_dir / "exercises.json"

    if not license_path.exists():
        print(f"[FAIL] Missing LICENSE or LICENSE.md file in {args.dataset_dir}", file=sys.stderr)
        return 1
    if not exercises_path.exists():
        print(f"[FAIL] Missing exercises.json in {args.dataset_dir}", file=sys.stderr)
        return 1

    license_text = license_path.read_text(encoding="utf-8", errors="replace").strip()
    is_unlicense = "unlicense" in license_text.lower() or "public domain" in license_text.lower()
    print("=== LICENSE AUDIT ===")
    print(f"License File   : {license_path}")
    print(f"Detected Type  : {'Unlicense / Public Domain' if is_unlicense else 'CUSTOM/VERIFY MANUALLY'}")
    print("First 5 lines  :")
    for line in license_text.splitlines()[:5]:
        print(f"  > {line}")

    exercises = json.loads(exercises_path.read_text(encoding="utf-8"))
    primary_muscles: Counter[str] = Counter()
    secondary_muscles: Counter[str] = Counter()
    equipment: Counter[str] = Counter()
    categories: Counter[str] = Counter()
    levels: Counter[str] = Counter()
    missing_instructions = 0
    missing_images = 0

    for ex in exercises:
        for m in ex.get("primaryMuscles") or []:
            primary_muscles[m] += 1
        for m in ex.get("secondaryMuscles") or []:
            secondary_muscles[m] += 1
        equipment[str(ex.get("equipment") or "none")] += 1
        categories[str(ex.get("category") or "unknown")] += 1
        levels[str(ex.get("level") or "unknown")] += 1
        if not ex.get("instructions"):
            missing_instructions += 1
        if not ex.get("images"):
            missing_images += 1

    print("\n=== DATASET SUMMARY ===")
    print(f"Total Exercises      : {len(exercises)}")
    print(f"Missing Instructions : {missing_instructions}")
    print(f"Missing Images       : {missing_images}")
    print(f"Categories           : {dict(categories)}")
    print(f"Levels               : {dict(levels)}")
    print(f"Equipment ({len(equipment)})       : {dict(equipment.most_common())}")
    print(f"Primary Muscles ({len(primary_muscles)}) : {dict(primary_muscles.most_common())}")
    print(f"Secondary Muscles    : {dict(secondary_muscles.most_common())}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
