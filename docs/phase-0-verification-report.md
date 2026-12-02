# Phase 0 Verification Report

## Verified Findings

### 1. Exercise Dataset (`yuhonas/free-exercise-db`)
- **License Verified**: `LICENSE.md` confirmed as **The Unlicense** (Public Domain).
- **Audit Script Output (`assets-pipeline/scripts/audit_exercise_db.py`)**:
  - Total exercises: `876` (`584` strength, `123` stretching, `61` plyometrics, `38` powerlifting, `35` olympic weightlifting, `21` strongman, `14` cardio).
  - Equipment categories (`13`): barbell (`170`), dumbbell (`123`), other (`122`), body only (`111`), cable (`81`), none (`77`), machine (`67`), kettlebells (`56`), bands (`20`), medicine ball (`17`), exercise ball (`12`), foam roll (`11`), e-z curl bar (`9`).
  - Data hygiene gaps identified: `5` entries missing `instructions`, `3` entries missing `images`, and upstream `README.md` notes `25` duplicate image files across `22` sets.
  - **Taxonomy Gap Identified**: `free-exercise-db` uses `17` coarse muscle buckets (`chest`, `shoulders`, `middle back`, `lats`, etc.) and does **not** separate `upper_chest` / `middle_chest` / `lower_chest`, `anterior_deltoid` / `lateral_deltoid` / `posterior_deltoid`, `rhomboids`, `brachialis`, or `obliques`.
  - **Mitigation for Phase 2**: Build a curated mapping overlay (`exercise_muscle_mappings`) that assigns primary/secondary/stabilizer weights across all 24 canonical muscle groups instead of copying coarse upstream labels verbatim.

### 2. 3D Anatomy Candidate (`Z-Anatomy/Models-of-human-anatomy`)
- **Repository & Format Verified**: Distributed as a Blender application template (`Z-Anatomy.zip`, `~86.7 MB`) plus `TA2.csv` (`7,316` rows). No pre-exported `.glb` exists in GitHub releases (`releases.json` is empty `[]`).
- **License Verified (`License.txt`)**: Musculoskeletal meshes are **CC BY-SA 4.0** (derived from BodyParts3D `CC BY-SA 2.1 Japan`). Visceral/inner-ear assets include `CC BY-NC` / `CC BY-NC-SA` parts and must be excluded during Blender export.
- **TA2 Terminology Coverage (`assets-pipeline/scripts/audit_z_anatomy_ta2.py`)**:
  - Confirmed TA2 entries exist for pectoralis major sub-parts (clavicular, sternocostal, abdominal), deltoid sub-parts (clavicular, acromial, scapular spinal), biceps brachii heads, triceps brachii heads, latissimus dorsi, trapezius, rhomboids, brachialis, forearms, rectus abdominis, obliques, quadriceps, hamstrings, glutes, adductors, abductors, and calves.
- **Remaining Physical Mesh Verification Step (Blocked on Local Blender/GLB File)**:
  - Blender is not installed on `PATH` in the current Windows environment, and `Z-Anatomy.zip` has not yet been extracted/exported to `.glb`.
  - **Gate Rule Before Phase 5**: Before writing Three.js/WebView code, export the muscular collection to `.glb` using `assets-pipeline/blender/export_muscles_glb.py` (or provide a commercial multi-mesh `.glb`) and run `python assets-pipeline/scripts/inspect_glb.py <file>.glb` to prove that individual left/right muscle meshes exist as separate `Mesh` nodes within the mobile polygon budget (`<= 250,000` triangles).

## Phase 0 Deliverables Created
- [canonical_muscles.json](file:///c:/Users/SARANG/gymapp/assets-pipeline/scripts/canonical_muscles.json)
- [inspect_glb.py](file:///c:/Users/SARANG/gymapp/assets-pipeline/scripts/inspect_glb.py)
- [audit_exercise_db.py](file:///c:/Users/SARANG/gymapp/assets-pipeline/scripts/audit_exercise_db.py)
- [audit_z_anatomy_ta2.py](file:///c:/Users/SARANG/gymapp/assets-pipeline/scripts/audit_z_anatomy_ta2.py)
- [export_muscles_glb.py](file:///c:/Users/SARANG/gymapp/assets-pipeline/blender/export_muscles_glb.py)
- [asset-licensing.md](file:///c:/Users/SARANG/gymapp/docs/asset-licensing.md)
- [.gitignore](file:///c:/Users/SARANG/gymapp/.gitignore)
