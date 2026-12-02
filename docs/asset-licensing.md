# Asset Licensing & Attribution Register

This document records verified upstream licenses and mandatory attribution rules for all external 3D models, exercise datasets, and media before any import into the application.

## 1. Exercise Dataset: `yuhonas/free-exercise-db`

- **Repository**: `https://github.com/yuhonas/free-exercise-db`
- **Verified License (`LICENSE.md`)**: **The Unlicense** (Public Domain dedication; commercial and non-commercial use, modification, and redistribution permitted).
- **Verified Scope**:
  - `876` exercise entries (`dist/exercises.json`), with `5` missing instructions and `3` missing image arrays.
  - Known upstream caveat (documented in `README.md`): ~25 duplicate image files across 22 sets and occasional `null` `force`/`mechanic`/`equipment` fields.
- **Database Policy**:
  - All imported records store `source_name = "free-exercise-db"` and `license_spdx = "Unlicense"`.
  - Records missing images or instructions must be curated or excluded during Phase 2 seed generation; unrelated exercises must never share duplicate demonstration media.

## 2. 3D Human Muscular Anatomy: `Z-Anatomy/Models-of-human-anatomy`

- **Repository**: `https://github.com/Z-Anatomy/Models-of-human-anatomy`
- **Verified License (`License.txt`)**: **Creative Commons Attribution-ShareAlike 4.0 International (`CC BY-SA 4.0`)**
- **Upstream Model Basis**: **BodyParts3D** (Database Center for Life Science — `CC BY-SA 2.1 Japan`).
- **CRITICAL SUB-ASSET EXCLUSION RULE**:
  - `Z-Anatomy/License.txt` lists non-commercial sub-components in non-musculoskeletal organs:
    - *Anatomy of the Inner Ear* (`CC BY-NC-SA 4.0`)
    - *Kidney* (`CC BY-NC 4.0`)
  - **Enforcement**: `assets-pipeline/blender/export_muscles_glb.py` **must strictly export only the Muscular System (and optional skeletal silhouette) collections** and exclude all visceral/inner-ear objects so the exported `.glb` remains strictly `CC BY-SA 4.0` (commercial-compatible with attribution and ShareAlike).
- **ShareAlike & Attribution Obligations (if shipping Z-Anatomy derivative `.glb`)**:
  - Must surface required attributions in Android `Profile → About & Licenses`:
    - *"Z-Anatomy - The libre 3D atlas of anatomy - CC-BY-SA 4.0"*
    - *"BodyParts3D - The Database Center for Life Science - CC-BY-SA 2.1 Japan"*
  - Any modified/exported `.glb` derivative must be shared/licensed under `CC BY-SA 4.0`.
  - *(Alternative: supply a commercially licensed multi-mesh `.glb` if proprietary closed-source 3D assets are required.)*
