"""Audit Z-Anatomy Startup.blend meshes against canonical_muscles.json using anatomically exact rules.

Run via Blender:
    blender --background assets-pipeline/raw/z-anatomy/Z-Anatomy/Startup.blend --python assets-pipeline/blender/inspect_canonical_matches.py
"""

from __future__ import annotations

import json
import sys
from pathlib import Path

import bpy  # type: ignore

ROOT = Path(__file__).resolve().parents[1]
SCRIPTS_DIR = ROOT / "scripts"
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from muscle_matcher import load_canonical_spec, validate_assignments  # noqa: E402

TXT_OUTPUT_PATH = ROOT / "output" / "canonical_name_audit.txt"
JSON_OUTPUT_PATH = ROOT / "output" / "canonical_name_audit.json"
MUSCULAR_ROOT_KEYWORDS = ("muscular", "muscle", "myology")


def is_muscular_system_object(obj) -> bool:
    return any(
        any(k in col.name.lower() for k in MUSCULAR_ROOT_KEYWORDS)
        for col in obj.users_collection
    )


def main() -> None:
    canonical = load_canonical_spec()
    candidate_objects = sorted(
        (obj for obj in bpy.data.objects if obj.type == "MESH" and is_muscular_system_object(obj)),
        key=lambda obj: obj.name,
    )

    records = [
        {
            "name": obj.name,
            "collections": [col.name for col in obj.users_collection],
            "polys": len(obj.data.polygons),
        }
        for obj in candidate_objects
    ]

    summary = validate_assignments(canonical, records)

    unique_mapped = {m["mesh_name"]: m for m in summary.mapped_objects}
    total_unique_polys = sum(m["polys"] for m in unique_mapped.values())

    lines = [
        f"Total objects scanned in muscular root collections: {summary.total_scanned}",
        f"Valid muscular belly pool after exclusions: {summary.total_included_muscular_pool}",
        f"Unique mapped canonical meshes (L+R separated): {len(unique_mapped)}",
        f"Total raw polygons across mapped canonical meshes: {total_unique_polys:,}",
        f"Unmatched canonical leaf targets ({len(summary.unmatched_targets)}): {summary.unmatched_targets}",
        f"Ambiguous unmapped candidates ({len(summary.ambiguous_meshes)}): {[a['name'] for a in summary.ambiguous_meshes]}",
        f"Unexpected duplicate conflicts ({len(summary.duplicate_conflicts)}): {summary.duplicate_conflicts}",
        f"Contamination errors ({len(summary.contamination_errors)}): {summary.contamination_errors}",
        f"Excluded objects count: {len(summary.excluded_objects)}",
        "",
    ]

    for grp in summary.group_reports:
        lines.append("=" * 65)
        lines.append(f"GROUP: {grp['slug']} (parent={grp['parent']})")
        lines.append(f"NAME: {grp['name']}")
        lines.append(
            f"MATCH COUNT: {grp['match_count']} (L={grp['left_count']}, R={grp['right_count']}, raw_polys={grp['polys']:,})"
        )
        lines.append(f"VIEWS: {grp['views']}")
        for mname in grp["source_meshes"]:
            lines.append(f"  - {mname}")
        lines.append("")

    JSON_OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    TXT_OUTPUT_PATH.write_text("\n".join(lines), encoding="utf-8")

    json_payload = {
        "total_scanned": summary.total_scanned,
        "total_included_muscular_pool": summary.total_included_muscular_pool,
        "unique_mapped_meshes_count": len(unique_mapped),
        "total_raw_polys_unique": total_unique_polys,
        "leaf_targets_matched": len(summary.group_reports) - len(summary.unmatched_targets),
        "leaf_targets_total": len(summary.group_reports),
        "unmatched_targets": summary.unmatched_targets,
        "ambiguous_meshes": summary.ambiguous_meshes,
        "duplicate_conflicts": summary.duplicate_conflicts,
        "contamination_errors": summary.contamination_errors,
        "excluded_objects_count": len(summary.excluded_objects),
        "group_reports": summary.group_reports,
        "mapped_objects": sorted(unique_mapped.values(), key=lambda x: x["mesh_name"]),
    }
    JSON_OUTPUT_PATH.write_text(json.dumps(json_payload, indent=2), encoding="utf-8")

    print(f"Audit TXT saved: {TXT_OUTPUT_PATH}")
    print(f"Audit JSON saved: {JSON_OUTPUT_PATH}")
    print(
        f"Matched {json_payload['leaf_targets_matched']}/{json_payload['leaf_targets_total']} leaf targets | "
        f"Unique meshes: {len(unique_mapped)} | Raw polys: {total_unique_polys:,}"
    )

    if summary.unmatched_targets or summary.duplicate_conflicts or summary.contamination_errors:
        raise RuntimeError(
            f"Canonical audit failed: unmatched={summary.unmatched_targets}, "
            f"conflicts={summary.duplicate_conflicts}, contamination={summary.contamination_errors}"
        )


if __name__ == "__main__":
    main()
