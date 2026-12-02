"""Automated verification of canonical muscle matcher, exclusions, and exported Draco GLB."""

from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPTS_DIR = ROOT / "scripts"
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

from inspect_glb import audit_glb, estimate_triangles, parse_glb_json  # noqa: E402
from muscle_matcher import (  # noqa: E402
    INTENTIONAL_OVERLAP_MAP,
    check_exclusion,
    load_canonical_spec,
    match_canonical_groups,
    parse_mesh_identifier,
    validate_assignments,
)


def test_anatomical_matching_precision_and_exclusions() -> None:
    # Chest subdivisions must never cross-capture
    for raw, expected in [
        ("Clavicular head of pectoralis major muscle.l", "upper_chest"),
        ("Sternocostal head of pectoralis major muscle.r", "middle_chest"),
        ("(Abdominal part of pectoralis major muscle).l", "lower_chest"),
    ]:
        ident = parse_mesh_identifier(raw)
        assert check_exclusion(ident) is None
        assert [g for g, _ in match_canonical_groups(ident)] == [expected]

    # Deltoid subdivisions must never cross-capture
    for raw, expected in [
        ("Clavicular part of deltoid muscle.l", "anterior_deltoid"),
        ("Acromial part of deltoid muscle.r", "lateral_deltoid"),
        ("Scapular spinal part of deltoid muscle.l", "posterior_deltoid"),
    ]:
        ident = parse_mesh_identifier(raw)
        assert [g for g, _ in match_canonical_groups(ident)] == [expected]

    # Forearms must allow forearm Extensor digitorum, but reject leg longus/brevis
    ed_forearm = parse_mesh_identifier("Extensor digitorum.l")
    assert [g for g, _ in match_canonical_groups(ed_forearm, ["4: Muscular system", "Muscles", "Posterior compartment of forearm"])] == ["forearms"]

    ed_longus = parse_mesh_identifier("Extensor digitorum longus.l")
    assert match_canonical_groups(ed_longus, ["4: Muscular system", "Muscles", "Anterior compartment of leg"]) == []

    ed_brevis = parse_mesh_identifier("Extensor digitorum brevis.r")
    assert match_canonical_groups(ed_brevis, ["4: Muscular system", "Muscles", "Muscles of foot"]) == []

    # Brachialis must exclude Coracobrachialis
    assert [g for g, _ in match_canonical_groups(parse_mesh_identifier("Brachialis muscle.l"))] == ["brachialis"]
    assert match_canonical_groups(parse_mesh_identifier("Coracobrachialis muscle.r")) == []

    # Connective tissues and Z-Anatomy insertion/joint suffixes excluded; Tensor fasciae latae preserved
    assert check_exclusion(parse_mesh_identifier("Subtendinous bursa of trapezius muscle.l")) is not None
    assert check_exclusion(parse_mesh_identifier("Deltoid fascia.r")) is not None
    assert check_exclusion(parse_mesh_identifier("Pectoralis major muscle.el")) is not None
    assert check_exclusion(parse_mesh_identifier("Pectoralis major muscle.or")) is not None
    assert check_exclusion(parse_mesh_identifier("Trapezius muscle.j")) is not None
    assert check_exclusion(parse_mesh_identifier("Tensor fasciae latae.l")) is None

    # Intentional glute/abductor overlap preserved
    gmed = parse_mesh_identifier("Gluteus medius muscle.l")
    assert {g for g, _ in match_canonical_groups(gmed)} == {"glutes", "abductors"}


def test_exported_draco_glb_and_manifest_complete() -> None:
    glb_path = ROOT / "output" / "human_muscles_draco.glb"
    manifest_path = ROOT / "output" / "muscle_manifest.json"
    assert glb_path.exists(), "Exported human_muscles_draco.glb missing"
    assert manifest_path.exists(), "Exported muscle_manifest.json missing"

    rc = audit_glb(glb_path, max_tris=250_000, require_draco=True)
    assert rc == 0

    gltf = parse_glb_json(glb_path)
    total_tris, uses_draco, _ = estimate_triangles(gltf)
    assert uses_draco is True
    assert 10_000 < total_tris <= 250_000

    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    assert manifest["mesh_count"] == 86
    assert set(manifest["parent_groups"].keys()) == {"chest", "back", "shoulders"}
    assert len(manifest["leaf_groups"]) == 21
    assert manifest["draco_compressed"] is True

    # Ensure every leaf group has both anterior/posterior view tags & L/R entries in manifest
    canonical = load_canonical_spec()
    records = [{"name": m["mesh_name"], "polys": m["triangles"]} for m in manifest["meshes"]]
    summary = validate_assignments(canonical, records)
    assert not summary.unmatched_targets
    assert not summary.duplicate_conflicts
    assert not summary.contamination_errors
    assert len(INTENTIONAL_OVERLAP_MAP) == 1
