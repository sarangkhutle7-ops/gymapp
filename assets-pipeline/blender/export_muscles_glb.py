"""Safe, staged Blender batch exporter for Z-Anatomy canonical muscles with adaptive mobile decimation + Draco.

Usage:
    blender --background assets-pipeline/raw/z-anatomy/Z-Anatomy/Startup.blend \
        --python assets-pipeline/blender/export_muscles_glb.py \
        -- assets-pipeline/output/human_muscles_draco.glb
"""

from __future__ import annotations

import gc
import json
import sys
from pathlib import Path

import bpy  # type: ignore

ROOT = Path(__file__).resolve().parents[1]
SCRIPTS_DIR = ROOT / "scripts"
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from muscle_matcher import (  # noqa: E402
    GROUP_VIEWS,
    INTENTIONAL_OVERLAP_MAP,
    load_canonical_spec,
    validate_assignments,
)

DEFAULT_OUTPUT = ROOT / "output" / "human_muscles_draco.glb"
TARGET_TRI_BUDGET = 195_000
HARD_TRI_LIMIT = 250_000
MUSCULAR_ROOT_KEYWORDS = ("muscular", "muscle", "myology")


def parse_args() -> tuple[Path, Path | None]:
    args = sys.argv[sys.argv.index("--") + 1 :] if "--" in sys.argv else []
    glb_out = Path(args[0]).resolve() if len(args) >= 1 else DEFAULT_OUTPUT
    manifest_out = Path(args[1]).resolve() if len(args) >= 2 else glb_out.with_name("muscle_manifest.json")
    return glb_out, manifest_out


def is_muscular_root(obj) -> bool:
    return any(
        any(k in col.name.lower() for k in MUSCULAR_ROOT_KEYWORDS)
        for col in obj.users_collection
    )


def choose_adaptive_ratio(tri_count: int) -> float:
    """Preserve small/key contours while decimating ultra-dense torso/thigh sheets."""
    if tri_count <= 1600:
        return 1.0
    if tri_count <= 4000:
        return max(0.55, 1500.0 / tri_count)
    if tri_count <= 12000:
        return max(0.36, 2400.0 / tri_count)
    if tri_count <= 28000:
        return max(0.24, 3800.0 / tri_count)
    return max(0.16, 4600.0 / tri_count)


def tri_count_for_mesh(mesh_data) -> int:
    mesh_data.calc_loop_triangles()
    return len(mesh_data.loop_triangles)


def apply_modifiers_safely(export_scene, obj, ratio: float) -> int:
    """Triangulate and adaptively decimate one isolated object in a clean export scene."""
    if ratio < 0.999:
        tri_mod = obj.modifiers.new(name="MobileTri", type="TRIANGULATE")
        tri_mod.quad_method = "BEAUTY"
        tri_mod.ngon_method = "BEAUTY"
        dec_mod = obj.modifiers.new(name="MobileDecimate", type="DECIMATE")
        dec_mod.decimate_type = "COLLAPSE"
        dec_mod.ratio = ratio
        dec_mod.use_collapse_triangulate = True

        depsgraph = export_scene.view_layers[0].depsgraph_get() if hasattr(export_scene.view_layers[0], "depsgraph_get") else bpy.context.evaluated_depsgraph_get()
        eval_obj = obj.evaluated_get(depsgraph)
        new_mesh = bpy.data.meshes.new_from_object(eval_obj, preserve_all_data_layers=False, depsgraph=depsgraph)
        old_mesh = obj.data
        obj.modifiers.clear()
        obj.data = new_mesh
        if old_mesh.users == 0:
            bpy.data.meshes.remove(old_mesh)
    else:
        tri_mod = obj.modifiers.new(name="MobileTri", type="TRIANGULATE")
        depsgraph = bpy.context.evaluated_depsgraph_get()
        eval_obj = obj.evaluated_get(depsgraph)
        new_mesh = bpy.data.meshes.new_from_object(eval_obj, preserve_all_data_layers=False, depsgraph=depsgraph)
        old_mesh = obj.data
        obj.modifiers.clear()
        obj.data = new_mesh
        if old_mesh.users == 0:
            bpy.data.meshes.remove(old_mesh)

    return tri_count_for_mesh(obj.data)


def main() -> None:
    glb_out, manifest_out = parse_args()
    glb_out.parent.mkdir(parents=True, exist_ok=True)
    if manifest_out is not None:
        manifest_out.parent.mkdir(parents=True, exist_ok=True)

    canonical = load_canonical_spec()
    candidate_objects = sorted(
        (obj for obj in bpy.data.objects if obj.type == "MESH" and is_muscular_root(obj)),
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

    if summary.unmatched_targets or summary.duplicate_conflicts or summary.contamination_errors:
        raise RuntimeError(
            f"Aborted export because canonical validation failed: "
            f"unmatched={summary.unmatched_targets}, "
            f"conflicts={summary.duplicate_conflicts}, "
            f"contamination={summary.contamination_errors}"
        )

    mapped_by_name = {m["mesh_name"]: m for m in summary.mapped_objects}
    print(f"Verified {len(mapped_by_name)} unique bilateral canonical muscle meshes across 21 leaf targets.")

    # Isolate only verified meshes into a clean export scene to prevent Blender crashes from unrelated scene cycles/modifiers.
    export_scene = bpy.data.scenes.new("GymMuscleExportScene")
    bpy.context.window.scene = export_scene

    shared_mat = bpy.data.materials.new(name="MuscleBaseMaterial")
    shared_mat.use_nodes = False
    shared_mat.diffuse_color = (0.38, 0.45, 0.56, 1.0)
    shared_mat.roughness = 0.65

    copied_objects = []
    source_by_name = {obj.name: obj for obj in candidate_objects if obj.name in mapped_by_name}

    for orig_name in sorted(mapped_by_name.keys()):
        src = source_by_name[orig_name]
        world_mat = src.matrix_world.copy()
        # Rename source temporarily in memory (Startup.blend is never saved) so glTF node keeps exact original name.
        src.name = f"__src__{orig_name}"

        dup_mesh = src.data.copy()
        dup_mesh.materials.clear()
        dup_mesh.materials.append(shared_mat)

        dup = bpy.data.objects.new(orig_name, dup_mesh)
        dup.matrix_world = world_mat
        dup.data.name = orig_name
        export_scene.collection.objects.link(dup)
        copied_objects.append(dup)

    # First pass: evaluate raw triangles & apply adaptive per-mesh decimation in clean batches.
    bpy.context.view_layer.update()
    total_tris = 0
    for idx, dup in enumerate(copied_objects):
        raw_tris = tri_count_for_mesh(dup.data)
        ratio = choose_adaptive_ratio(raw_tris)
        final_tris = apply_modifiers_safely(export_scene, dup, ratio)
        total_tris += final_tris
        if (idx + 1) % 20 == 0:
            gc.collect()

    # Safety second pass if total triangles ever exceed HARD_TRI_LIMIT.
    if total_tris > TARGET_TRI_BUDGET:
        scale_factor = (TARGET_TRI_BUDGET * 0.92) / float(total_tris)
        re_total = 0
        for dup in copied_objects:
            cur_tris = tri_count_for_mesh(dup.data)
            if cur_tris > 1200:
                re_total += apply_modifiers_safely(export_scene, dup, max(0.35, scale_factor))
            else:
                re_total += cur_tris
        total_tris = re_total
        gc.collect()

    print(f"Prepared {len(copied_objects)} isolated muscle meshes | Total triangles: {total_tris:,}")
    if total_tris > HARD_TRI_LIMIT:
        raise RuntimeError(f"Triangle count {total_tris} exceeds hard budget {HARD_TRI_LIMIT}")

    bpy.ops.object.select_all(action="DESELECT")
    for dup in copied_objects:
        dup.select_set(True)
    export_scene.view_layers[0].objects.active = copied_objects[0]

    result = bpy.ops.export_scene.gltf(
        filepath=str(glb_out),
        export_format="GLB",
        use_selection=True,
        export_yup=True,
        export_apply=False,  # Modifiers were cleanly baked per object above
        export_normals=True,
        export_materials="EXPORT",
        export_texcoords=False,
        export_attributes=False,
        export_draco_mesh_compression_enable=True,
        export_draco_mesh_compression_level=6,
    )
    print("glTF export operator result:", result)

    if not glb_out.exists():
        raise RuntimeError(f"Expected GLB was not written: {glb_out}")

    # Build canonical frontend manifest linking exact mesh names <-> canonical groups <-> parents <-> side <-> views.
    parent_groups = {
        g["slug"]: {"name": g["name"], "sub_muscles": g.get("sub_muscles", [])}
        for g in canonical["groups"]
        if g.get("sub_muscles")
    }
    leaf_groups = {
        g["slug"]: {
            "name": g["name"],
            "parent": g.get("parent"),
            "bilateral": g.get("bilateral", True),
            "views": list(GROUP_VIEWS.get(g["slug"], ("anterior", "posterior"))),
        }
        for g in canonical["groups"]
        if not g.get("sub_muscles")
    }

    manifest_meshes = []
    for dup in sorted(copied_objects, key=lambda o: o.name):
        meta = mapped_by_name[dup.name]
        tris = tri_count_for_mesh(dup.data)
        side = meta["side"]
        # Match backend IndividualMuscle.slug convention (abdominals is bilateral in backend DB; others are *_left / *_right).
        backend_slugs = []
        for gslug in meta["canonical_groups"]:
            if gslug == "abdominals":
                backend_slugs.append("abdominals")
            elif side in ("left", "right"):
                backend_slugs.append(f"{gslug}_{side}")
            else:
                backend_slugs.append(gslug)

        manifest_meshes.append(
            {
                "mesh_name": dup.name,
                "side": side,
                "canonical_groups": meta["canonical_groups"],
                "parent_groups": meta["parent_groups"],
                "backend_muscle_slugs": backend_slugs,
                "sub_muscle_label": meta["sub_muscle_label"],
                "views": meta["views"],
                "triangles": tris,
            }
        )

    if manifest_out is not None:
        manifest_payload = {
            "version": canonical["version"],
            "glb_file": glb_out.name,
            "mesh_count": len(manifest_meshes),
            "total_triangles": total_tris,
            "draco_compressed": True,
            "intentional_overlaps": [
                {"groups": sorted(list(k)), "muscles": sorted(list(v))}
                for k, v in INTENTIONAL_OVERLAP_MAP.items()
            ],
            "parent_groups": parent_groups,
            "leaf_groups": leaf_groups,
            "meshes": manifest_meshes,
        }
        manifest_out.write_text(json.dumps(manifest_payload, indent=2), encoding="utf-8")
        print(f"Manifest saved: {manifest_out}")

    print(f"SUCCESS: Exported {glb_out} ({glb_out.stat().st_size:,} bytes, {total_tris:,} tris)")


if __name__ == "__main__":
    main()
