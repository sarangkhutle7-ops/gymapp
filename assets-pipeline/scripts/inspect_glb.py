"""Validate exported GLB structure, Draco compression, triangle budget, and strict anatomical mapping.

Usage:
    python assets-pipeline/scripts/inspect_glb.py assets-pipeline/output/human_muscles_draco.glb --require-draco
"""

from __future__ import annotations

import argparse
import json
import struct
import sys
from pathlib import Path

ROOT_SCRIPTS = Path(__file__).resolve().parent
if str(ROOT_SCRIPTS) not in sys.path:
    sys.path.insert(0, str(ROOT_SCRIPTS))

from muscle_matcher import (  # noqa: E402
    INTENTIONAL_OVERLAP_MAP,
    load_canonical_spec,
    validate_assignments,
)

GLB_MAGIC = 0x46546C67
JSON_CHUNK_TYPE = 0x4E4F534A


def parse_glb_json(glb_path: Path) -> dict:
    """Extract embedded glTF JSON chunk from binary .glb file."""
    with glb_path.open("rb") as fh:
        header = fh.read(12)
        if len(header) < 12:
            raise ValueError(f"File too small to be a GLB: {glb_path}")
        magic, version, _ = struct.unpack("<III", header)
        if magic != GLB_MAGIC:
            raise ValueError(f"Invalid GLB magic header: {hex(magic)}")
        if version != 2:
            raise ValueError(f"Unsupported glTF version: {version}")

        chunk_len, chunk_type = struct.unpack("<II", fh.read(8))
        if chunk_type != JSON_CHUNK_TYPE:
            raise ValueError("First GLB chunk is not JSON")

        return json.loads(fh.read(chunk_len).decode("utf-8"))


def estimate_triangles(gltf: dict) -> tuple[int, bool, list[int]]:
    """Sum primitive triangles (glTF accessors preserve exact decoded index counts even with Draco)."""
    extensions_used = set(gltf.get("extensionsUsed", []))
    uses_draco = "KHR_draco_mesh_compression" in extensions_used
    accessors = gltf.get("accessors", [])
    per_mesh_tris: list[int] = []

    for mesh in gltf.get("meshes", []):
        mesh_tris = 0
        for prim in mesh.get("primitives", []):
            if prim.get("mode", 4) != 4:
                continue
            if "indices" in prim:
                idx = prim["indices"]
                if 0 <= idx < len(accessors):
                    mesh_tris += accessors[idx].get("count", 0) // 3
            else:
                pos_idx = prim.get("attributes", {}).get("POSITION")
                if pos_idx is not None and 0 <= pos_idx < len(accessors):
                    mesh_tris += accessors[pos_idx].get("count", 0) // 3
        per_mesh_tris.append(mesh_tris)

    return sum(per_mesh_tris), uses_draco, per_mesh_tris


def audit_glb(glb_path: Path, max_tris: int, require_draco: bool, json_out: Path | None = None) -> int:
    """Run full anatomical mapping + geometry validation on exported GLB."""
    gltf = parse_glb_json(glb_path)
    nodes = gltf.get("nodes", [])
    mesh_nodes = [n for n in nodes if "mesh" in n]
    total_tris, uses_draco, per_mesh_tris = estimate_triangles(gltf)

    records = []
    for i, node in enumerate(mesh_nodes):
        mesh_idx = node["mesh"]
        tris = per_mesh_tris[mesh_idx] if 0 <= mesh_idx < len(per_mesh_tris) else 0
        records.append({"name": node.get("name", f"<unnamed_mesh_{i}>"), "polys": tris})

    canonical = load_canonical_spec()
    summary = validate_assignments(canonical, records)

    # Verify intentional overlap in exported GLB
    overlap_ok = True
    glutes_names = {
        m["normalized_stem"]
        for m in summary.mapped_objects
        if "glutes" in m["canonical_groups"]
    }
    abductor_names = {
        m["normalized_stem"]
        for m in summary.mapped_objects
        if "abductors" in m["canonical_groups"]
    }
    expected_shared = INTENTIONAL_OVERLAP_MAP[frozenset({"glutes", "abductors"})]
    if not expected_shared.issubset(glutes_names & abductor_names):
        overlap_ok = False
        summary.contamination_errors.append("Intentional Glutes/Abductors overlap missing from GLB")

    # Verify manifest if adjacent
    size_mb = glb_path.stat().st_size / (1024 * 1024)
    print(f"GLB File       : {glb_path}")
    print(f"Size           : {size_mb:.2f} MB")
    print(f"Total Meshes   : {len(mesh_nodes)}")
    print(f"Est. Triangles : {total_tris:,} (budget <= {max_tris:,})")
    print(f"Draco Comp.    : {'YES' if uses_draco else 'NO'}")
    print(f"Mapped Unique  : {len(summary.mapped_objects)} / {len(mesh_nodes)} exported nodes")
    print(f"Leaf Targets   : {len(summary.group_reports) - len(summary.unmatched_targets)} / {len(summary.group_reports)}")
    print(f"Glute Overlap  : {'PRESERVED' if overlap_ok else 'MISSING'}")

    if summary.excluded_objects:
        print(f"Prohibited/Excluded Objects Found in GLB ({len(summary.excluded_objects)}):")
        for ex in summary.excluded_objects[:20]:
            print(f"  - {ex['name']} ({ex['reason']})")

    if summary.ambiguous_meshes:
        print(f"Ambiguous Meshes ({len(summary.ambiguous_meshes)}):")
        for amb in summary.ambiguous_meshes:
            print(f"  - {amb['name']} ({amb['reason']})")

    if summary.duplicate_conflicts:
        print(f"Duplicate/Conflict Assignments ({len(summary.duplicate_conflicts)}):")
        for dup in summary.duplicate_conflicts:
            print(f"  - {dup['name']} -> {dup['groups']}")

    if summary.contamination_errors:
        print("Contamination Errors:")
        for err in summary.contamination_errors:
            print(f"  - {err}")

    if summary.unmatched_targets:
        print(f"Missing Canonical Leaf Targets ({len(summary.unmatched_targets)}): {summary.unmatched_targets}")

    print("\nPer-Group Coverage:")
    for grp in summary.group_reports:
        print(
            f"  - {grp['slug']:<18} | meshes={grp['match_count']:2d} (L={grp['left_count']}, R={grp['right_count']}) "
            f"| tris={grp['polys']:>6,}"
        )

    if json_out is not None:
        json_out.parent.mkdir(parents=True, exist_ok=True)
        json_out.write_text(
            json.dumps(
                {
                    "glb_file": str(glb_path),
                    "size_bytes": glb_path.stat().st_size,
                    "mesh_count": len(mesh_nodes),
                    "total_triangles": total_tris,
                    "max_triangle_budget": max_tris,
                    "draco_compressed": uses_draco,
                    "leaf_targets_matched": len(summary.group_reports) - len(summary.unmatched_targets),
                    "leaf_targets_total": len(summary.group_reports),
                    "unmatched_targets": summary.unmatched_targets,
                    "excluded_objects_in_glb": summary.excluded_objects,
                    "ambiguous_meshes": summary.ambiguous_meshes,
                    "duplicate_conflicts": summary.duplicate_conflicts,
                    "contamination_errors": summary.contamination_errors,
                    "intentional_glute_overlap_preserved": overlap_ok,
                    "group_reports": summary.group_reports,
                },
                indent=2,
            ),
            encoding="utf-8",
        )

    failures = []
    if len(mesh_nodes) < 21:
        failures.append("too_few_meshes")
    if summary.unmatched_targets:
        failures.append("unmatched_targets")
    if summary.excluded_objects:
        failures.append("prohibited_objects_exported")
    if summary.duplicate_conflicts or summary.contamination_errors:
        failures.append("contamination_or_conflicts")
    if total_tris > max_tris:
        failures.append("triangle_budget_exceeded")
    if require_draco and not uses_draco:
        failures.append("draco_compression_required")

    if failures:
        print(f"\n[FAIL] Validation failed: {failures}")
        return 2

    print("\n[PASS] GLB meets all canonical anatomy, bilateral, exclusion, Draco, and triangle budget checks.")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify GLB canonical muscles and mobile WebGL budget.")
    parser.add_argument("glb_path", type=Path, help="Path to the .glb anatomy file")
    parser.add_argument("--max-tris", type=int, default=250_000, help="Mobile WebGL triangle budget")
    parser.add_argument("--require-draco", action="store_true", help="Fail if KHR_draco_mesh_compression is absent")
    parser.add_argument("--json-out", type=Path, default=None, help="Optional path for JSON audit report")
    args = parser.parse_args()

    if not args.glb_path.exists():
        print(f"File not found: {args.glb_path}", file=sys.stderr)
        return 1
    return audit_glb(args.glb_path, args.max_tris, args.require_draco, args.json_out)


if __name__ == "__main__":
    raise SystemExit(main())
