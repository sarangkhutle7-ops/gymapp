"""Anatomically exact canonical muscle matcher shared by audits, Blender exporter, and GLB validator."""

from __future__ import annotations

import json
import re
from dataclasses import dataclass, field
from pathlib import Path
from typing import Iterable

CANONICAL_PATH = Path(__file__).with_name("canonical_muscles.json")

# Non-muscle collections in Z-Anatomy that must never enter canonical muscle exports.
EXCLUDED_COLLECTIONS = frozenset(
    {
        "2: muscular insertions",
        "bursae",
        "fascia",
        "fascia of upper limb",
        "fascia of lower limb",
        "tendon sheaths",
        "joints",
        "1: skeletal system",
        "5: cardiovascular system",
        "6: lymphoid organs",
        "7: nervous system & sense organs",
        "8: visceral systems",
        "cross section planes",
        "reference lines, reference planes, movements",
    }
)

# Connective-tissue / structural tokens found inside 'Muscles' collection (note: Tensor fasciae latae is whitelisted).
EXCLUDED_STRUCTURE_TOKENS = (
    "bursa",
    "fascia",
    "tendon",
    "tendinous",
    "ligament",
    "aponeurosis",
    "retinaculum",
    "septum",
    "sheath",
    "cartilage",
    "nerve",
    "artery",
    "vein",
    "vessel",
    "bone",
    "skin",
    "organ",
    "trochlea",
    "tarsus",
    "linea alba",
    "iliotibial tract",
)

WHITELIST_CONNECTIVE_EXCEPTIONS = frozenset({"tensor fasciae latae"})

# Intentional anatomical overlap preserved between glutes and abductors.
INTENTIONAL_OVERLAP_MAP: dict[frozenset[str], frozenset[str]] = {
    frozenset({"glutes", "abductors"}): frozenset({"gluteus medius", "gluteus minimus"}),
}

# Anatomical view classification for Front / Back UI focus and metadata.
GROUP_VIEWS: dict[str, tuple[str, ...]] = {
    "upper_chest": ("anterior",),
    "middle_chest": ("anterior",),
    "lower_chest": ("anterior",),
    "latissimus_dorsi": ("posterior",),
    "trapezius": ("posterior",),
    "rhomboids": ("posterior",),
    "anterior_deltoid": ("anterior",),
    "lateral_deltoid": ("anterior", "posterior"),
    "posterior_deltoid": ("posterior",),
    "biceps": ("anterior",),
    "brachialis": ("anterior",),
    "triceps": ("posterior",),
    "forearms": ("anterior", "posterior"),
    "abdominals": ("anterior",),
    "obliques": ("anterior", "posterior"),
    "quadriceps": ("anterior",),
    "hamstrings": ("posterior",),
    "glutes": ("posterior",),
    "adductors": ("anterior",),
    "abductors": ("anterior", "posterior"),
    "calves": ("posterior",),
}

# Exact normalized stem rules per canonical leaf slug (after stripping trailing 'muscle').
EXACT_CANONICAL_STEMS: dict[str, dict[str, str]] = {
    "upper_chest": {
        "clavicular head of pectoralis major": "Pectoralis Major (Clavicular)",
        "clavicular part of pectoralis major": "Pectoralis Major (Clavicular)",
    },
    "middle_chest": {
        "sternocostal head of pectoralis major": "Pectoralis Major (Sternocostal)",
        "sternocostal part of pectoralis major": "Pectoralis Major (Sternocostal)",
    },
    "lower_chest": {
        "abdominal part of pectoralis major": "Pectoralis Major (Abdominal)",
    },
    "latissimus_dorsi": {
        "latissimus dorsi": "Latissimus Dorsi",
    },
    "trapezius": {
        "descending part of trapezius": "Trapezius (Descending)",
        "transverse part of trapezius": "Trapezius (Transverse)",
        "ascending part of trapezius": "Trapezius (Ascending)",
    },
    "rhomboids": {
        "rhomboid major": "Rhomboid Major",
        "rhomboid minor": "Rhomboid Minor",
    },
    "anterior_deltoid": {
        "clavicular part of deltoid": "Deltoid (Clavicular)",
        "anterior deltoid": "Deltoid (Clavicular)",
    },
    "lateral_deltoid": {
        "acromial part of deltoid": "Deltoid (Acromial)",
        "lateral deltoid": "Deltoid (Acromial)",
    },
    "posterior_deltoid": {
        "scapular spinal part of deltoid": "Deltoid (Scapular Spinal)",
        "spinal part of deltoid": "Deltoid (Scapular Spinal)",
        "posterior deltoid": "Deltoid (Scapular Spinal)",
    },
    "biceps": {
        "long head of biceps brachii": "Biceps Brachii (Long Head)",
        "short head of biceps brachii": "Biceps Brachii (Short Head)",
    },
    "brachialis": {
        "brachialis": "Brachialis",
    },
    "triceps": {
        "long head of triceps brachii": "Triceps Brachii (Long Head)",
        "lateral head of triceps brachii": "Triceps Brachii (Lateral Head)",
        "medial head of triceps brachii": "Triceps Brachii (Medial Head)",
    },
    "forearms": {
        "brachioradialis": "Brachioradialis",
        "flexor carpi radialis": "Flexor Carpi Radialis",
        "extensor digitorum": "Extensor Digitorum",
    },
    "abdominals": {
        "rectus abdominis": "Rectus Abdominis",
    },
    "obliques": {
        "external abdominal oblique": "External Abdominal Oblique",
        "internal abdominal oblique": "Internal Abdominal Oblique",
    },
    "quadriceps": {
        "rectus femoris": "Rectus Femoris",
        "vastus lateralis": "Vastus Lateralis",
        "vastus medialis": "Vastus Medialis",
        "vastus intermedius": "Vastus Intermedius",
    },
    "hamstrings": {
        "long head of biceps femoris": "Biceps Femoris (Long Head)",
        "short head of biceps femoris": "Biceps Femoris (Short Head)",
        "semitendinosus": "Semitendinosus",
        "semimembranosus": "Semimembranosus",
    },
    "glutes": {
        "gluteus maximus": "Gluteus Maximus",
        "gluteus medius": "Gluteus Medius",
        "gluteus minimus": "Gluteus Minimus",
    },
    "adductors": {
        "adductor longus": "Adductor Longus",
        "adductor magnus": "Adductor Magnus",
        "adductor brevis": "Adductor Brevis",
        "gracilis": "Gracilis",
    },
    "abductors": {
        "tensor fasciae latae": "Tensor Fasciae Latae",
        "gluteus medius": "Gluteus Medius",
        "gluteus minimus": "Gluteus Minimus",
    },
    "calves": {
        "medial head of gastrocnemius": "Gastrocnemius (Medial Head)",
        "lateral head of gastrocnemius": "Gastrocnemius (Lateral Head)",
        "soleus": "Soleus",
    },
}

# Stems that indicate an unmapped mesh might be an ambiguous relative of a canonical target.
AMBIGUOUS_WATCH_KEYWORDS = (
    "pectoralis",
    "deltoid",
    "latissimus",
    "trapezius",
    "rhomboid",
    "biceps",
    "brachialis",
    "triceps",
    "brachioradialis",
    "flexor carpi radialis",
    "extensor digitorum",
    "rectus abdominis",
    "abdominal oblique",
    "rectus femoris",
    "vastus",
    "semitendinosus",
    "semimembranosus",
    "gluteus",
    "adductor",
    "gracilis",
    "tensor fasciae latae",
    "gastrocnemius",
    "soleus",
)

# Known anatomical structures that share words with canonical muscles but are intentionally separate/not targeted.
KNOWN_NON_TARGET_STEMS = frozenset(
    {
        "coracobrachialis",
        "extensor digitorum longus",
        "extensor digitorum brevis",
        "adductor minimus",
        "adductor hallucis",
        "long head of adductor hallucis",
        "oblique head of adductor hallucis",
        "transverse head of adductor hallucis",
        "oblique head of adductor pollicis",
        "transverse head of adductor pollicis",
        "pectoralis minor",
    }
)


@dataclass(frozen=True)
class MeshIdentifierInfo:
    raw_name: str
    base_name: str
    suffix: str
    side: str  # left | right | midline | none
    role: str  # belly | insertion | origin | helper | label
    normalized_stem: str


@dataclass
class AuditSummary:
    total_scanned: int
    total_included_muscular_pool: int
    mapped_objects: list[dict] = field(default_factory=list)
    group_reports: list[dict] = field(default_factory=list)
    excluded_objects: list[dict] = field(default_factory=list)
    ambiguous_meshes: list[dict] = field(default_factory=list)
    duplicate_conflicts: list[dict] = field(default_factory=list)
    unmatched_targets: list[str] = field(default_factory=list)
    contamination_errors: list[str] = field(default_factory=list)


def load_canonical_spec(path: Path = CANONICAL_PATH) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def parse_mesh_identifier(raw_name: str) -> MeshIdentifierInfo:
    """Inspect original Blender/GLB name suffix without modifying raw_name."""
    base_name = raw_name
    suffix = ""
    side = "midline"
    role = "belly"

    lower = raw_name.lower()
    if lower.endswith("-label") or lower.endswith("-button") or lower.endswith("-txt"):
        role = "label"
        side = "none"
    elif "." in raw_name:
        prefix, tail = raw_name.rsplit(".", 1)
        tail_low = tail.lower()
        if tail_low == "l":
            base_name, suffix, side, role = prefix, tail, "left", "belly"
        elif tail_low == "r":
            base_name, suffix, side, role = prefix, tail, "right", "belly"
        elif re.fullmatch(r"e\d*l", tail_low):
            base_name, suffix, side, role = prefix, tail, "left", "insertion"
        elif re.fullmatch(r"e\d*r", tail_low):
            base_name, suffix, side, role = prefix, tail, "right", "insertion"
        elif re.fullmatch(r"o\d*l", tail_low):
            base_name, suffix, side, role = prefix, tail, "left", "origin"
        elif re.fullmatch(r"o\d*r", tail_low):
            base_name, suffix, side, role = prefix, tail, "right", "origin"
        elif tail_low in {"j", "t", "st", "g"}:
            base_name, suffix, side, role = prefix, tail, "none", "helper"

    cleaned = re.sub(r"[()]", " ", base_name.lower())
    cleaned = re.sub(r"[^a-z0-9]+", " ", cleaned).strip()
    if cleaned.endswith(" muscle"):
        cleaned = cleaned[: -len(" muscle")].strip()

    return MeshIdentifierInfo(
        raw_name=raw_name,
        base_name=base_name,
        suffix=suffix,
        side=side,
        role=role,
        normalized_stem=cleaned,
    )


def check_exclusion(
    ident: MeshIdentifierInfo,
    collections: Iterable[str] | None = None,
    poly_count: int | None = None,
) -> str | None:
    """Return exclusion reason if object must be excluded, else None."""
    if poly_count is not None and poly_count <= 0:
        return "zero_polygons"
    if ident.role != "belly":
        return f"non_belly_suffix:{ident.role}"

    col_list = [c.lower() for c in (collections or ())]
    if col_list:
        for col in col_list:
            if col in EXCLUDED_COLLECTIONS:
                return f"excluded_collection:{col}"
        if "muscles" not in col_list:
            return "not_in_muscles_collection"

    stem = ident.normalized_stem
    if stem not in WHITELIST_CONNECTIVE_EXCEPTIONS:
        tokens = set(stem.split())
        for kw in EXCLUDED_STRUCTURE_TOKENS:
            if " " in kw:
                if kw in stem:
                    return f"excluded_structure:{kw}"
            elif kw in tokens:
                return f"excluded_structure:{kw}"
    return None


def match_canonical_groups(
    ident: MeshIdentifierInfo,
    collections: Iterable[str] | None = None,
) -> list[tuple[str, str]]:
    """Return list of (group_slug, sub_muscle_label) matched cleanly for an included belly mesh."""
    col_low = {c.lower() for c in (collections or ())}
    stem = ident.normalized_stem
    hits: list[tuple[str, str]] = []

    for group_slug, stem_map in EXACT_CANONICAL_STEMS.items():
        if stem not in stem_map:
            continue
        # Regional safety guards for identically/similarly named forearm vs leg structures
        if group_slug == "forearms" and stem == "extensor digitorum":
            if col_low and (
                "muscles of lower limb" in col_low
                or "muscles of foot" in col_low
                or ("muscles of upper limb" not in col_low and "posterior compartment of forearm" not in col_low)
            ):
                continue
        if group_slug == "brachialis" and "coracobrachialis" in stem:
            continue
        hits.append((group_slug, stem_map[stem]))

    return hits


def validate_assignments(canonical_spec: dict, mesh_records: list[dict]) -> AuditSummary:
    """Audit raw mesh records (`name`, optional `collections`, optional `polys`/`tris`) against canonical schema."""
    summary = AuditSummary(total_scanned=len(mesh_records), total_included_muscular_pool=0)
    groups = canonical_spec["groups"]
    leaf_groups = [g for g in groups if not g.get("sub_muscles")]
    parent_groups = [g for g in groups if g.get("sub_muscles")]

    group_buckets: dict[str, list[dict]] = {g["slug"]: [] for g in leaf_groups}

    for rec in mesh_records:
        raw_name = rec["name"]
        cols = rec.get("collections") or ()
        polys = rec.get("polys")
        ident = parse_mesh_identifier(raw_name)

        excl_reason = check_exclusion(ident, collections=cols, poly_count=polys)
        if excl_reason is not None:
            summary.excluded_objects.append(
                {
                    "name": raw_name,
                    "reason": excl_reason,
                    "side": ident.side,
                    "polys": polys or 0,
                }
            )
            continue

        summary.total_included_muscular_pool += 1
        hits = match_canonical_groups(ident, collections=cols)

        if not hits:
            stem = ident.normalized_stem
            if stem not in KNOWN_NON_TARGET_STEMS and any(k in stem for k in AMBIGUOUS_WATCH_KEYWORDS):
                summary.ambiguous_meshes.append(
                    {
                        "name": raw_name,
                        "normalized_stem": stem,
                        "reason": "shares_canonical_keyword_without_exact_match",
                    }
                )
            continue

        matched_slugs = [slug for slug, _ in hits]
        if len(matched_slugs) > 1:
            key = frozenset(matched_slugs)
            allowed = INTENTIONAL_OVERLAP_MAP.get(key, frozenset())
            if ident.normalized_stem not in allowed:
                summary.duplicate_conflicts.append(
                    {
                        "name": raw_name,
                        "groups": matched_slugs,
                        "normalized_stem": ident.normalized_stem,
                    }
                )

        parent_lookup = {g["slug"]: g.get("parent") for g in leaf_groups}
        parent_slugs = sorted({parent_lookup[s] for s in matched_slugs if parent_lookup.get(s)})
        mapped_entry = {
            "mesh_name": raw_name,
            "base_name": ident.base_name,
            "normalized_stem": ident.normalized_stem,
            "side": ident.side,
            "polys": polys or 0,
            "canonical_groups": matched_slugs,
            "parent_groups": parent_slugs,
            "sub_muscle_label": hits[0][1],
            "views": sorted({v for s in matched_slugs for v in GROUP_VIEWS.get(s, ("anterior", "posterior"))}),
            "collections": list(cols),
        }
        summary.mapped_objects.append(mapped_entry)
        for slug in matched_slugs:
            group_buckets[slug].append(mapped_entry)

    # Contamination invariant assertions
    def _names_for(slug: str) -> list[str]:
        return [m["normalized_stem"] for m in group_buckets[slug]]

    if any("abdominal" in s or "sternocostal" in s for s in _names_for("upper_chest")):
        summary.contamination_errors.append("upper_chest captured non-clavicular pectoralis major")
    if any("clavicular" in s or "abdominal" in s for s in _names_for("middle_chest")):
        summary.contamination_errors.append("middle_chest captured non-sternocostal pectoralis major")
    if any("clavicular" in s or "sternocostal" in s for s in _names_for("lower_chest")):
        summary.contamination_errors.append("lower_chest captured non-abdominal pectoralis major")

    if any("acromial" in s or "spinal" in s for s in _names_for("anterior_deltoid")):
        summary.contamination_errors.append("anterior_deltoid captured lateral/posterior deltoid")
    if any("clavicular" in s or "spinal" in s for s in _names_for("lateral_deltoid")):
        summary.contamination_errors.append("lateral_deltoid captured anterior/posterior deltoid")
    if any("clavicular" in s or "acromial" in s for s in _names_for("posterior_deltoid")):
        summary.contamination_errors.append("posterior_deltoid captured anterior/lateral deltoid")

    if any("coracobrachialis" in s for s in _names_for("brachialis")):
        summary.contamination_errors.append("brachialis contains coracobrachialis")

    if any(
        "extensor digitorum longus" in s
        or "extensor digitorum brevis" in s
        or "hallucis" in s
        for s in _names_for("forearms")
    ):
        summary.contamination_errors.append("forearms contains lower-leg or foot muscle")

    if any("bursa" in m["normalized_stem"] or "fascia" in m["normalized_stem"] for m in summary.mapped_objects if m["normalized_stem"] not in WHITELIST_CONNECTIVE_EXCEPTIONS):
        summary.contamination_errors.append("non-muscular bursa/fascia leaked into mapped objects")

    for g in leaf_groups:
        slug = g["slug"]
        items = group_buckets[slug]
        left_count = sum(1 for i in items if i["side"] == "left")
        right_count = sum(1 for i in items if i["side"] == "right")
        if not items:
            summary.unmatched_targets.append(slug)
        elif g.get("bilateral", True) and (left_count == 0 or right_count == 0):
            summary.contamination_errors.append(
                f"{slug} missing bilateral parity (L={left_count}, R={right_count})"
            )

        summary.group_reports.append(
            {
                "slug": slug,
                "name": g["name"],
                "parent": g.get("parent"),
                "match_count": len(items),
                "left_count": left_count,
                "right_count": right_count,
                "polys": sum(i["polys"] for i in items),
                "source_meshes": sorted(i["mesh_name"] for i in items),
                "views": list(GROUP_VIEWS.get(slug, ())),
            }
        )

    for p in parent_groups:
        children = p.get("sub_muscles", [])
        if not children or any(c in summary.unmatched_targets for c in children):
            summary.contamination_errors.append(f"parent group {p['slug']} has incomplete children")

    return summary
