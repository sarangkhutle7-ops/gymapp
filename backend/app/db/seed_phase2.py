"""Idempotent Phase 2 seeding: 24 muscle groups, individual muscles, curated exercises, verified media, and 9 splits."""

from __future__ import annotations

from datetime import datetime, timezone
import json
from pathlib import Path
import uuid

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.models.planning import (
    Exercise,
    ExerciseMedia,
    ExerciseMuscleMapping,
    IndividualMuscle,
    MuscleGroup,
    ScheduledExercise,
    ScheduledMuscle,
    WorkoutDay,
    WorkoutSplit,
)
from app.models.user import Equipment

FREE_EX_DB_BASE = "https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises"
FREE_EX_DB_ATTR = "yuhonas/free-exercise-db (Public Domain / Unlicense)"

# (slug, name, parent_slug, display_order)
MUSCLE_GROUPS_DATA: list[tuple[str, str, str | None, int]] = [
    ("chest", "Chest", None, 1),
    ("upper_chest", "Upper Chest", "chest", 2),
    ("middle_chest", "Middle Chest", "chest", 3),
    ("lower_chest", "Lower Chest", "chest", 4),
    ("back", "Back", None, 5),
    ("latissimus_dorsi", "Latissimus Dorsi", "back", 6),
    ("trapezius", "Trapezius", "back", 7),
    ("rhomboids", "Rhomboids", "back", 8),
    ("shoulders", "Shoulders", None, 9),
    ("anterior_deltoid", "Anterior Deltoids", "shoulders", 10),
    ("lateral_deltoid", "Lateral Deltoids", "shoulders", 11),
    ("posterior_deltoid", "Posterior Deltoids", "shoulders", 12),
    ("biceps", "Biceps", None, 13),
    ("brachialis", "Brachialis", None, 14),
    ("triceps", "Triceps", None, 15),
    ("forearms", "Forearms", None, 16),
    ("abdominals", "Abdominals", None, 17),
    ("obliques", "Obliques", None, 18),
    ("quadriceps", "Quadriceps", None, 19),
    ("hamstrings", "Hamstrings", None, 20),
    ("glutes", "Glutes", None, 21),
    ("adductors", "Adductors", None, 22),
    ("abductors", "Abductors", None, 23),
    ("calves", "Calves", None, 24),
]

# (group_slug, slug_base, anatomical_name, bilateral_split, base_recovery_hours, is_large)
INDIVIDUAL_MUSCLES_DATA: list[tuple[str, str, str, bool, int, bool]] = [
    ("upper_chest", "upper_chest", "Pectoralis Major (Clavicular Head)", True, 48, True),
    ("middle_chest", "middle_chest", "Pectoralis Major (Sternocostal Head)", True, 48, True),
    ("lower_chest", "lower_chest", "Pectoralis Major (Abdominal Head)", True, 48, True),
    ("latissimus_dorsi", "latissimus_dorsi", "Latissimus Dorsi", True, 54, True),
    ("trapezius", "trapezius", "Trapezius", True, 48, True),
    ("rhomboids", "rhomboids", "Rhomboids (Major & Minor)", True, 48, False),
    ("anterior_deltoid", "anterior_deltoid", "Deltoid (Anterior / Clavicular)", True, 42, False),
    ("lateral_deltoid", "lateral_deltoid", "Deltoid (Lateral / Acromial)", True, 36, False),
    ("posterior_deltoid", "posterior_deltoid", "Deltoid (Posterior / Spinal)", True, 36, False),
    ("biceps", "biceps", "Biceps Brachii", True, 36, False),
    ("brachialis", "brachialis", "Brachialis", True, 36, False),
    ("triceps", "triceps", "Triceps Brachii", True, 42, False),
    ("forearms", "forearms", "Forearm Flexors & Brachioradialis", True, 30, False),
    ("abdominals", "abdominals", "Rectus Abdominis", False, 30, False),
    ("obliques", "obliques", "External & Internal Obliques", True, 30, False),
    ("quadriceps", "quadriceps", "Quadriceps Femoris", True, 60, True),
    ("hamstrings", "hamstrings", "Hamstrings (Biceps Femoris / Semitendinosus)", True, 60, True),
    ("glutes", "glutes", "Gluteus Maximus", True, 60, True),
    ("adductors", "adductors", "Hip Adductors", True, 48, False),
    ("abductors", "abductors", "Hip Abductors (Gluteus Medius / TFL)", True, 42, False),
    ("calves", "calves", "Gastrocnemius & Soleus", True, 36, False),
]


# Verified Z-Anatomy canonical GLB mesh node names keyed by (slug_base, side)
MESH_NODE_NAME_MAP: dict[tuple[str, str], str] = {
    ("upper_chest", "left"): "Clavicular head of pectoralis major muscle.l",
    ("upper_chest", "right"): "Clavicular head of pectoralis major muscle.r",
    ("middle_chest", "left"): "Sternocostal head of pectoralis major muscle.l",
    ("middle_chest", "right"): "Sternocostal head of pectoralis major muscle.r",
    ("lower_chest", "left"): "(Abdominal part of pectoralis major muscle).l",
    ("lower_chest", "right"): "(Abdominal part of pectoralis major muscle).r",
    ("latissimus_dorsi", "left"): "Latissimus dorsi muscle.l",
    ("latissimus_dorsi", "right"): "Latissimus dorsi muscle.r",
    ("trapezius", "left"): "Descending part of trapezius muscle.l",
    ("trapezius", "right"): "Descending part of trapezius muscle.r",
    ("rhomboids", "left"): "Rhomboid major muscle.l",
    ("rhomboids", "right"): "Rhomboid major muscle.r",
    ("anterior_deltoid", "left"): "Clavicular part of deltoid muscle.l",
    ("anterior_deltoid", "right"): "Clavicular part of deltoid muscle.r",
    ("lateral_deltoid", "left"): "Acromial part of deltoid muscle.l",
    ("lateral_deltoid", "right"): "Acromial part of deltoid muscle.r",
    ("posterior_deltoid", "left"): "Scapular spinal part of deltoid muscle.l",
    ("posterior_deltoid", "right"): "Scapular spinal part of deltoid muscle.r",
    ("biceps", "left"): "Long head of biceps brachii.l",
    ("biceps", "right"): "Long head of biceps brachii.r",
    ("brachialis", "left"): "Brachialis muscle.l",
    ("brachialis", "right"): "Brachialis muscle.r",
    ("triceps", "left"): "Long head of triceps brachii.l",
    ("triceps", "right"): "Long head of triceps brachii.r",
    ("forearms", "left"): "Brachioradialis muscle.l",
    ("forearms", "right"): "Brachioradialis muscle.r",
    ("abdominals", "bilateral"): "Rectus abdominis muscle.l",
    ("obliques", "left"): "External abdominal oblique muscle.l",
    ("obliques", "right"): "External abdominal oblique muscle.r",
    ("quadriceps", "left"): "Rectus femoris muscle.l",
    ("quadriceps", "right"): "Rectus femoris muscle.r",
    ("hamstrings", "left"): "Long head of biceps femoris.l",
    ("hamstrings", "right"): "Long head of biceps femoris.r",
    ("glutes", "left"): "Gluteus maximus muscle.l",
    ("glutes", "right"): "Gluteus maximus muscle.r",
    ("adductors", "left"): "Adductor longus.l",
    ("adductors", "right"): "Adductor longus.r",
    ("abductors", "left"): "Tensor fasciae latae.l",
    ("abductors", "right"): "Tensor fasciae latae.r",
    ("calves", "left"): "Medial head of gastrocnemius.l",
    ("calves", "right"): "Medial head of gastrocnemius.r",
}


def _ex(
    slug: str,
    name: str,
    category: str,
    modality: str,
    difficulty: str,
    location: str,
    equipment_slug: str | None,
    free_db_id: str,
    description: str,
    start_pos: str,
    technique: str,
    breathing: str,
    mistakes: list[str],
    safety: str,
    sets: str,
    reps: str,
    muscles: list[tuple[str, str, float]],
) -> dict:
    return {
        "slug": slug,
        "name": name,
        "category": category,
        "modality": modality,
        "difficulty": difficulty,
        "location_support": location,
        "equipment_slug": equipment_slug,
        "free_db_id": free_db_id,
        "description": description,
        "starting_position": start_pos,
        "movement_technique": technique,
        "breathing_instructions": breathing,
        "common_mistakes": mistakes,
        "safety_considerations": safety,
        "suggested_sets": sets,
        "suggested_reps": reps,
        "muscles": muscles,
    }


CURATED_EXERCISES: list[dict] = [
    _ex(
        "barbell-bench-press",
        "Barbell Bench Press",
        "compound",
        "weighted",
        "intermediate",
        "gym",
        "barbell",
        "Barbell_Bench_Press_-_Medium_Grip",
        "Horizontal barbell press targeting the sternocostal pectoralis major with anterior deltoid and triceps assistance.",
        "Lie flat on a bench with eyes under the bar, shoulder blades retracted, feet planted, and grip slightly wider than shoulder width.",
        "Lower the bar with control to the mid-chest while tucking elbows roughly 45 degrees, then press smoothly back to lockout.",
        "Inhale on the eccentric descent; exhale through the sticking point toward lockout.",
        ["Flaring elbows to 90 degrees", "Bouncing the bar off the chest", "Lifting hips off the bench"],
        "Use safety spotter arms or a spotter on heavy sets and keep wrists stacked over forearms.",
        "3-4",
        "6-10",
        [("middle_chest", "primary", 1.0), ("upper_chest", "secondary", 0.55), ("lower_chest", "secondary", 0.5), ("anterior_deltoid", "secondary", 0.5), ("triceps", "secondary", 0.55)],
    ),
    _ex(
        "incline-dumbbell-press",
        "Incline Dumbbell Press",
        "compound",
        "weighted",
        "beginner",
        "both",
        "dumbbell",
        "Incline_Dumbbell_Press",
        "Incline pressing movement emphasizing the clavicular (upper) head of the pectoralis major.",
        "Set bench to 30-45 degrees, retract shoulder blades, and hold dumbbells above the upper chest with palms forward.",
        "Lower dumbbells slowly until upper arms pass parallel to the torso, then press up and slightly inward without clanking weights.",
        "Inhale while lowering; exhale during the press.",
        ["Setting bench angle above 45 degrees", "Excessive lower-back arch", "Shortening range of motion"],
        "Control dumbbells onto thighs before sitting up after the final repetition.",
        "3-4",
        "8-12",
        [("upper_chest", "primary", 1.0), ("middle_chest", "secondary", 0.55), ("anterior_deltoid", "secondary", 0.6), ("triceps", "secondary", 0.45)],
    ),
    _ex(
        "decline-barbell-bench-press",
        "Decline Barbell Bench Press",
        "compound",
        "weighted",
        "intermediate",
        "gym",
        "barbell",
        "Decline_Barbell_Bench_Press",
        "Decline press emphasizing the lower sternocostal and abdominal fibers of the chest.",
        "Secure legs under the decline bench pads, retract scapulae, and unrack bar over the lower chest.",
        "Lower bar smoothly to the lower sternum and press back up under control.",
        "Inhale on the descent; exhale on the press.",
        ["Lowering bar too high toward the neck", "Uncontrolled descent"],
        "Always use a spotter when unracking on a decline bench.",
        "3",
        "8-12",
        [("lower_chest", "primary", 1.0), ("middle_chest", "secondary", 0.65), ("triceps", "secondary", 0.5), ("anterior_deltoid", "secondary", 0.35)],
    ),
    _ex(
        "dumbbell-chest-fly",
        "Dumbbell Chest Fly",
        "isolation",
        "weighted",
        "beginner",
        "both",
        "dumbbell",
        "Dumbbell_Flyes",
        "Horizontal adduction isolation exercise stretching and loading the pectorals.",
        "Lie flat holding dumbbells above the chest with a slight soft bend in the elbows.",
        "Open arms in a wide arc until a comfortable chest stretch is felt, then bring dumbbells back together along the same arc.",
        "Inhale while opening arms; exhale while bringing weights together.",
        ["Turning the fly into a press", "Overstretching shoulders below bench level"],
        "Maintain a fixed elbow angle and avoid going heavier than shoulder capsules tolerate.",
        "3",
        "10-15",
        [("middle_chest", "primary", 1.0), ("upper_chest", "secondary", 0.5), ("anterior_deltoid", "stabilizer", 0.3)],
    ),
    _ex(
        "cable-crossover",
        "Cable Chest Fly (Crossover)",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "cable_machine",
        "Cable_Crossover",
        "Constant-tension cable adduction movement targeting middle and lower chest fibers.",
        "Stand centered in a dual cable station holding handles with staggered stance and torso leaned slightly forward.",
        "Sweep arms forward and downward in an arc until hands meet in front of the lower chest, pause, and control the return.",
        "Inhale on the return; exhale during the squeeze.",
        ["Bending and straightening elbows dynamically", "Rounding shoulders forward"],
        "Keep core braced so torso angle stays steady throughout.",
        "3",
        "12-15",
        [("middle_chest", "primary", 0.95), ("lower_chest", "primary", 0.85), ("anterior_deltoid", "stabilizer", 0.25)],
    ),
    _ex(
        "pec-deck-fly",
        "Pec Deck Machine Fly",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "pec_deck",
        "Butterfly",
        "Guided machine chest fly offering high stability and minimal shoulder setup demand.",
        "Adjust seat so handles align with mid-chest, back pressed flat against pad, and shoulders depressed.",
        "Bring arms smoothly together in front of the chest, squeeze for 1 second, and return under control.",
        "Inhale as arms open; exhale as pads come together.",
        ["Letting shoulders roll forward off the pad", "Slamming weight stack between reps"],
        "Adjust start stops to avoid excessive shoulder hyperextension.",
        "3",
        "10-15",
        [("middle_chest", "primary", 1.0), ("upper_chest", "secondary", 0.4), ("anterior_deltoid", "stabilizer", 0.2)],
    ),
    _ex(
        "push-up",
        "Push-Up",
        "compound",
        "bodyweight",
        "beginner",
        "both",
        "bodyweight",
        "Pushups",
        "Foundational bodyweight horizontal push training chest, anterior delts, triceps, and core stability.",
        "Assume a rigid plank with hands slightly wider than shoulder width and glutes/abs braced.",
        "Lower chest to just above the floor keeping elbows angled back ~45 degrees, then press back to full arm extension.",
        "Inhale on the way down; exhale as you push up.",
        ["Sagging hips", "Flaring elbows straight out", "Partial half-reps"],
        "Elevate hands on a bench or wall if full floor push-ups break plank alignment.",
        "3-4",
        "8-20",
        [("middle_chest", "primary", 1.0), ("anterior_deltoid", "secondary", 0.5), ("triceps", "secondary", 0.55), ("abdominals", "stabilizer", 0.35)],
    ),
    _ex(
        "chest-dip",
        "Chest Dip",
        "compound",
        "bodyweight",
        "intermediate",
        "both",
        "dip_station",
        "Dips_-_Chest_Version",
        "Closed-chain vertical/forward-leaning dip targeting lower chest and triceps.",
        "Support bodyweight on parallel bars with slight forward torso lean and elbows locked.",
        "Lower slowly until shoulders dip just below elbows (or comfortable stretch), then press back up maintaining slight forward lean.",
        "Inhale while descending; exhale while pressing up.",
        ["Dropping too deep with tight shoulders", "Swinging legs for momentum"],
        "Stop immediately if anterior shoulder pinching occurs.",
        "3",
        "6-12",
        [("lower_chest", "primary", 1.0), ("middle_chest", "secondary", 0.6), ("triceps", "secondary", 0.65), ("anterior_deltoid", "secondary", 0.45)],
    ),
    _ex(
        "pull-up",
        "Pull-Up",
        "compound",
        "bodyweight",
        "intermediate",
        "both",
        "pull_up_bar",
        "Pullups",
        "Bodyweight vertical pull building latissimus dorsi width, rhomboids, and elbow flexors.",
        "Grip overhead bar slightly wider than shoulder width with palms facing away and hang with ribs down.",
        "Drive elbows down toward hips until chin clears the bar, pause briefly, and lower smoothly to a full hang.",
        "Exhale as you pull up; inhale on the controlled descent.",
        ["Kipping or swinging legs", "Half-reps without full bottom stretch", "Shrugging shoulders into ears"],
        "Use assisted bands or eccentric lowers if unable to complete 5 strict reps.",
        "3-4",
        "5-12",
        [("latissimus_dorsi", "primary", 1.0), ("rhomboids", "secondary", 0.55), ("trapezius", "secondary", 0.45), ("biceps", "secondary", 0.55), ("brachialis", "secondary", 0.5), ("forearms", "stabilizer", 0.4)],
    ),
    _ex(
        "lat-pulldown",
        "Lat Pulldown",
        "compound",
        "weighted",
        "beginner",
        "gym",
        "lat_pulldown",
        "Close-Grip_Front_Lat_Pulldown",
        "Cable vertical pull offering scalable resistance for latissimus dorsi and upper back.",
        "Lock thighs under pads, grasp the attachment, and sit tall with slight lean back (~10-15 degrees).",
        "Depress shoulder blades first and pull the bar smoothly to the upper chest, then control back to full overhead stretch.",
        "Exhale on the pull down; inhale as arms extend.",
        ["Leaning far backward like a row", "Pulling with wrists flexed instead of elbows"],
        "Avoid pulling behind the neck to reduce cervical and shoulder strain.",
        "3-4",
        "8-12",
        [("latissimus_dorsi", "primary", 1.0), ("rhomboids", "secondary", 0.5), ("biceps", "secondary", 0.5), ("brachialis", "secondary", 0.45), ("forearms", "stabilizer", 0.35)],
    ),
    _ex(
        "bent-over-barbell-row",
        "Bent-Over Barbell Row",
        "compound",
        "weighted",
        "intermediate",
        "gym",
        "barbell",
        "Bent_Over_Barbell_Row",
        "Free-weight horizontal pull developing mid-back thickness, lats, rhomboids, and posterior chain bracing.",
        "Hinge at the hips to roughly 30-45 degrees above parallel with flat spine and overhand shoulder-width grip.",
        "Row the barbell toward the lower ribcage/navel, squeezing shoulder blades together, then lower under control.",
        "Brace and hold breath during the pull; exhale near the top or reset.",
        ["Rounding the lumbar spine", "Standing nearly upright to heave weight"],
        "Stop the set if lower-back posture breaks down.",
        "3-4",
        "6-10",
        [("latissimus_dorsi", "primary", 0.9), ("rhomboids", "primary", 0.9), ("trapezius", "secondary", 0.65), ("posterior_deltoid", "secondary", 0.5), ("biceps", "secondary", 0.45), ("hamstrings", "stabilizer", 0.3)],
    ),
    _ex(
        "seated-cable-row",
        "Seated Cable Row",
        "compound",
        "weighted",
        "beginner",
        "gym",
        "cable_machine",
        "Seated_Cable_Rows",
        "Horizontal cable row emphasizing rhomboids, middle trapezius, and latissimus dorsi.",
        "Sit upright with knees slightly bent, feet braced on platform, and torso tall.",
        "Pull handle toward the lower abdomen while retracting shoulder blades, pause, and extend arms forward without rounding low back.",
        "Exhale on the pull; inhale during extension.",
        ["Swinging torso backward excessively", "Shrugging upper traps"],
        "Keep lumbar spine neutral throughout the stretch phase.",
        "3-4",
        "8-12",
        [("rhomboids", "primary", 0.95), ("latissimus_dorsi", "primary", 0.9), ("trapezius", "secondary", 0.6), ("posterior_deltoid", "secondary", 0.45), ("biceps", "secondary", 0.45)],
    ),
    _ex(
        "one-arm-dumbbell-row",
        "One-Arm Dumbbell Row",
        "compound",
        "unilateral",
        "beginner",
        "both",
        "dumbbell",
        "One-Arm_Dumbbell_Row",
        "Unilateral horizontal pull allowing independent left/right lat and mid-back loading.",
        "Brace non-working hand and knee on a bench (or hand on bench in split stance) with flat back.",
        "Pull dumbbell in an arc toward the hip pocket, pause, and lower to a controlled stretch.",
        "Exhale as you row up; inhale on the descent.",
        ["Rotating torso wildly to lift heavier weight", "Pulling straight up to armpit"],
        "Log left and right sides separately to monitor unilateral volume distribution.",
        "3",
        "8-12",
        [("latissimus_dorsi", "primary", 1.0), ("rhomboids", "secondary", 0.65), ("posterior_deltoid", "secondary", 0.45), ("biceps", "secondary", 0.45), ("forearms", "stabilizer", 0.35)],
    ),
    _ex(
        "barbell-shrug",
        "Barbell Shrug",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "barbell",
        "Barbell_Shrug",
        "Targeted upper trapezius elevation movement.",
        "Stand tall holding barbell at arm's length with shoulder-width grip and braced core.",
        "Elevate shoulders straight up toward ears without rolling them, pause at peak contraction, and lower slowly.",
        "Exhale on elevation; inhale while lowering.",
        ["Rolling shoulders in circles", "Bending elbows to pull weight"],
        "Keep neck neutral rather than jutting chin forward.",
        "3",
        "10-15",
        [("trapezius", "primary", 1.0), ("forearms", "stabilizer", 0.35)],
    ),
    _ex(
        "barbell-overhead-press",
        "Standing Barbell Overhead Press",
        "compound",
        "weighted",
        "intermediate",
        "gym",
        "barbell",
        "Standing_Military_Press",
        "Standing vertical press building anterior and lateral deltoids, triceps, and trunk bracing.",
        "Hold bar at upper chest/clavicles with forearms vertical, glutes squeezed, and ribs tucked.",
        "Press bar vertically past the face, moving head slightly back then forward as bar passes overhead to full lockout.",
        "Brace breath before pressing; exhale at or after lockout.",
        ["Overarching lumbar spine", "Pressing the bar forward away from center of mass"],
        "Keep glutes and abs engaged to protect the lower back.",
        "3-4",
        "6-10",
        [("anterior_deltoid", "primary", 1.0), ("lateral_deltoid", "secondary", 0.6), ("triceps", "secondary", 0.6), ("trapezius", "stabilizer", 0.35), ("abdominals", "stabilizer", 0.3)],
    ),
    _ex(
        "dumbbell-shoulder-press",
        "Dumbbell Shoulder Press",
        "compound",
        "weighted",
        "beginner",
        "both",
        "dumbbell",
        "Dumbbell_Shoulder_Press",
        "Vertical dumbbell press suitable for both gym and home setups.",
        "Sit or stand holding dumbbells at shoulder level with elbows slightly in front of the torso (scapular plane).",
        "Press dumbbells overhead until arms are nearly extended, then lower smoothly to ear/shoulder level.",
        "Exhale on the press; inhale on the descent.",
        ["Flaring elbows straight out to the sides", "Using leg drive during seated reps"],
        "Use a slight scapular-plane angle (~20-30 degrees forward) for shoulder comfort.",
        "3-4",
        "8-12",
        [("anterior_deltoid", "primary", 1.0), ("lateral_deltoid", "secondary", 0.65), ("triceps", "secondary", 0.55)],
    ),
    _ex(
        "lateral-raise",
        "Dumbbell Lateral Raise",
        "isolation",
        "weighted",
        "beginner",
        "both",
        "dumbbell",
        "Seated_Side_Lateral_Raise",
        "Isolation movement targeting the acromial (lateral) deltoid fibers.",
        "Sit or stand tall holding light-to-moderate dumbbells at your sides with soft elbow bend.",
        "Raise arms slightly forward in the scapular plane up to shoulder height leading with elbows, then lower slowly.",
        "Exhale while raising; inhale while lowering.",
        ["Swinging torso for momentum", "Raising wrists higher than elbows", "Shrugging traps"],
        "Prioritize strict tempo and lighter load over heavy swinging.",
        "3-4",
        "12-20",
        [("lateral_deltoid", "primary", 1.0), ("anterior_deltoid", "secondary", 0.3), ("trapezius", "stabilizer", 0.25)],
    ),
    _ex(
        "face-pull",
        "Cable Face Pull",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "cable_machine",
        "Face_Pull",
        "External rotation and horizontal abduction cable drill for posterior deltoids, rhomboids, and mid-traps.",
        "Set rope attachment at upper-chest/eye height and step back into a balanced stance.",
        "Pull rope toward forehead while flaring elbows high and externally rotating hands back, pause, and return smoothly.",
        "Exhale during pull; inhale on return.",
        ["Using excessive weight and leaning back", "Dropping elbows below hands"],
        "Keep ribs down so movement comes from upper back and rear delts.",
        "3",
        "12-20",
        [("posterior_deltoid", "primary", 1.0), ("rhomboids", "secondary", 0.65), ("trapezius", "secondary", 0.55)],
    ),
    _ex(
        "reverse-dumbbell-fly",
        "Reverse Dumbbell Fly",
        "isolation",
        "weighted",
        "beginner",
        "both",
        "dumbbell",
        "Reverse_Flyes",
        "Bent-over or chest-supported fly targeting posterior deltoids and rhomboids.",
        "Hinge hips forward with neutral spine holding light dumbbells hanging beneath the chest.",
        "Sweep arms out laterally until upper arms align with torso, pause briefly, and lower with control.",
        "Exhale while raising; inhale while lowering.",
        ["Jerking torso upward", "Bending elbows excessively"],
        "Keep neck neutral and avoid lumbar rounding.",
        "3",
        "12-15",
        [("posterior_deltoid", "primary", 1.0), ("rhomboids", "secondary", 0.6), ("trapezius", "secondary", 0.4)],
    ),
    _ex(
        "band-pull-apart",
        "Resistance Band Pull-Apart",
        "isolation",
        "weighted",
        "beginner",
        "home",
        "resistance_bands",
        "Band_Pull_Apart",
        "Home-friendly posterior deltoid and scapular retraction exercise using an elastic band.",
        "Stand tall holding a resistance band at shoulder height with arms extended straight forward.",
        "Pull the band apart horizontally until it touches the upper chest while squeezing shoulder blades together.",
        "Exhale as you pull apart; inhale on return.",
        ["Shrugging shoulders", "Overarching lower back"],
        "Choose a band tension that permits full range without wrist collapse.",
        "3",
        "15-25",
        [("posterior_deltoid", "primary", 0.95), ("rhomboids", "primary", 0.85), ("trapezius", "secondary", 0.5)],
    ),
    _ex(
        "barbell-bicep-curl",
        "Barbell Bicep Curl",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "barbell",
        "Barbell_Curl",
        "Classic bilateral elbow flexion exercise overloading the biceps brachii.",
        "Stand upright holding barbell with supinated shoulder-width grip and elbows pinned beside torso.",
        "Curl bar upward to shoulder level without swinging hips, squeeze briefly, and lower over 2-3 seconds.",
        "Exhale during curl; inhale on descent.",
        ["Swinging torso back", "Letting elbows drift far forward"],
        "Use an EZ-curl bar if straight barbell causes wrist discomfort.",
        "3",
        "8-12",
        [("biceps", "primary", 1.0), ("brachialis", "secondary", 0.5), ("forearms", "secondary", 0.45)],
    ),
    _ex(
        "dumbbell-bicep-curl",
        "Dumbbell Bicep Curl",
        "isolation",
        "unilateral",
        "beginner",
        "both",
        "dumbbell",
        "Dumbbell_Bicep_Curl",
        "Supinated dumbbell curl allowing natural wrist rotation and unilateral tracking.",
        "Stand or sit holding dumbbells at your sides with palms neutral or forward.",
        "Curl weights upward while supinating palms toward shoulders, then lower under complete control.",
        "Exhale on curl; inhale on descent.",
        ["Momentum swinging", "Dropping weights rapidly"],
        "Keep elbows steady at sides to isolate elbow flexors.",
        "3",
        "10-12",
        [("biceps", "primary", 1.0), ("brachialis", "secondary", 0.45), ("forearms", "secondary", 0.4)],
    ),
    _ex(
        "dumbbell-hammer-curl",
        "Dumbbell Hammer Curl",
        "isolation",
        "unilateral",
        "beginner",
        "both",
        "dumbbell",
        "Hammer_Curls",
        "Neutral-grip curl emphasizing the brachialis and brachioradialis alongside biceps brachii.",
        "Stand tall holding dumbbells at sides with palms facing inward (neutral grip).",
        "Curl dumbbells up while maintaining neutral palms throughout, then lower slowly.",
        "Exhale on curl; inhale on descent.",
        ["Rotating wrists into supination", "Swinging shoulders"],
        "Keep wrists neutral without flexing inward.",
        "3",
        "10-15",
        [("brachialis", "primary", 1.0), ("biceps", "secondary", 0.65), ("forearms", "secondary", 0.65)],
    ),
    _ex(
        "triceps-rope-pushdown",
        "Cable Triceps Pushdown",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "cable_machine",
        "Triceps_Pushdown",
        "Cable elbow extension targeting lateral and medial heads of the triceps brachii.",
        "Stand facing a high pulley with elbows tucked firmly at your sides and slight forward lean.",
        "Extend forearms downward to full triceps lockout without moving upper arms, then control back to ~90+ degrees flexion.",
        "Exhale on pushdown; inhale on return.",
        ["Flaring elbows outward", "Using body weight to press down"],
        "Keep wrists neutral throughout lockout.",
        "3",
        "10-15",
        [("triceps", "primary", 1.0), ("forearms", "stabilizer", 0.2)],
    ),
    _ex(
        "ez-bar-skullcrusher",
        "EZ-Bar Skullcrusher (Lying Triceps Extension)",
        "isolation",
        "weighted",
        "intermediate",
        "both",
        "ez_curl_bar",
        "EZ-Bar_Skullcrusher",
        "Overhead/lying triceps extension loading the long head in a stretched position.",
        "Lie flat on a bench holding an EZ-bar above the upper chest/forehead with arms angled slightly back.",
        "Bend elbows to lower bar smoothly behind or toward the forehead, then extend triceps back to start.",
        "Inhale on descent; exhale on extension.",
        ["Flaring elbows wide", "Dropping bar toward face too fast"],
        "Lower behind head slightly if elbow tendons feel strained.",
        "3",
        "8-12",
        [("triceps", "primary", 1.0)],
    ),
    _ex(
        "overhead-cable-triceps-ext",
        "Overhead Cable Triceps Extension",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "cable_machine",
        "Cable_Rope_Overhead_Triceps_Extension",
        "Overhead shoulder-flexed extension maximizing stretch on the triceps long head.",
        "Face away from pulley in a staggered stance holding rope overhead with elbows pointed forward.",
        "Allow forearms to bend behind the head for a deep triceps stretch, then extend overhead.",
        "Inhale on stretch; exhale on extension.",
        ["Letting lower back hyperextend", "Flaring elbows too wide"],
        "Keep ribs braced down throughout the set.",
        "3",
        "10-15",
        [("triceps", "primary", 1.0)],
    ),
    _ex(
        "cable-wrist-curl",
        "Wrist Curl",
        "isolation",
        "weighted",
        "beginner",
        "both",
        "cable_machine",
        "Cable_Wrist_Curl",
        "Targeted forearm flexor strengthening movement.",
        "Rest forearms on thighs or bench with palms up holding bar or cable attachment.",
        "Allow fingers/wrists to extend slowly, then curl wrists upward smoothly.",
        "Exhale on curl; inhale on extension.",
        ["Using heavy load that causes wrist pain", "Lifting forearms off support"],
        "Use controlled, pain-free wrist range of motion.",
        "2-3",
        "12-20",
        [("forearms", "primary", 1.0)],
    ),
    _ex(
        "hanging-leg-raise",
        "Hanging Leg Raise",
        "isolation",
        "bodyweight",
        "intermediate",
        "both",
        "pull_up_bar",
        "Hanging_Leg_Raise",
        "Spinal flexion and hip-flexion core drill targeting rectus abdominis and obliques.",
        "Hang from a pull-up bar with straight arms and shoulders slightly depressed.",
        "Curl pelvis upward toward ribs while raising legs (or bent knees), pause, and lower without swinging.",
        "Exhale while curling pelvis up; inhale while lowering.",
        ["Swinging body using hip momentum", "Only lifting thighs without curling pelvis"],
        "Start with bent-knee raises if straight-leg raises cause swinging.",
        "3",
        "8-15",
        [("abdominals", "primary", 1.0), ("obliques", "secondary", 0.5), ("forearms", "stabilizer", 0.35)],
    ),
    _ex(
        "plank",
        "Forearm Plank",
        "isolation",
        "timed",
        "beginner",
        "both",
        "bodyweight",
        "Plank",
        "Isometric anti-extension core stabilization drill.",
        "Place forearms under shoulders and extend legs into a straight line from head to heels.",
        "Squeeze glutes and brace abs continuously while breathing steadily for target duration.",
        "Breathe smoothly and rhythmically; never hold breath for the entire set.",
        ["Sagging lower back", "Hiking hips high into the air"],
        "End the hold once neutral lumbar alignment cannot be maintained.",
        "3",
        "30-60s",
        [("abdominals", "primary", 1.0), ("obliques", "secondary", 0.55), ("anterior_deltoid", "stabilizer", 0.25)],
    ),
    _ex(
        "cable-russian-twist",
        "Russian Twist",
        "isolation",
        "weighted",
        "beginner",
        "both",
        "cable_machine",
        "Cable_Russian_Twists",
        "Rotational core exercise emphasizing external and internal obliques.",
        "Sit with knees bent, torso leaned back ~45 degrees, holding cable handle or weight in front of chest.",
        "Rotate torso under control from side to side while keeping hips steady.",
        "Exhale on rotation; inhale returning through center.",
        ["Moving only arms instead of rotating ribcage", "Rounding lumbar spine excessively"],
        "Reduce weight if lumbar discomfort occurs.",
        "3",
        "12-20",
        [("obliques", "primary", 1.0), ("abdominals", "secondary", 0.55)],
    ),
    _ex(
        "barbell-back-squat",
        "Barbell Back Squat",
        "compound",
        "weighted",
        "intermediate",
        "gym",
        "barbell",
        "Barbell_Squat",
        "Primary lower-body compound lift targeting quadriceps, glutes, adductors, and trunk stability.",
        "Set bar across upper traps/rear delts, step back with feet shoulder-width and toes slightly angled out.",
        "Break at hips and knees simultaneously, descending until thighs reach at least parallel while keeping knees tracking over toes, then drive up.",
        "Take a deep bracing breath before descent; exhale past the sticking point.",
        ["Knees caving inward", "Heels lifting off floor", "Rounding lower back at bottom"],
        "Always squat inside a rack with properly set safety pins.",
        "3-4",
        "5-10",
        [("quadriceps", "primary", 1.0), ("glutes", "primary", 0.85), ("adductors", "secondary", 0.55), ("hamstrings", "stabilizer", 0.35), ("abdominals", "stabilizer", 0.3)],
    ),
    _ex(
        "leg-press",
        "Leg Press",
        "compound",
        "weighted",
        "beginner",
        "gym",
        "leg_press",
        "Leg_Press",
        "High-stability machine compound press emphasizing quadriceps and glutes.",
        "Sit with hips and lower back pressed firmly into pad and feet shoulder-width on the sled.",
        "Lower sled until knees approach chest without pelvis curling off the seat, then press through mid-foot without snapping knees.",
        "Inhale while lowering sled; exhale while pressing.",
        ["Lower back lifting off the pad at bottom", "Locking knees aggressively"],
        "Engage safety catches before exiting the machine.",
        "3-4",
        "8-15",
        [("quadriceps", "primary", 1.0), ("glutes", "secondary", 0.65), ("adductors", "secondary", 0.4)],
    ),
    _ex(
        "goblet-squat",
        "Goblet Squat",
        "compound",
        "weighted",
        "beginner",
        "both",
        "dumbbell",
        "Goblet_Squat",
        "Front-loaded squat ideal for beginners and home workouts targeting quads and glutes.",
        "Hold a dumbbell or kettlebell vertically against the upper chest with elbows tucked under.",
        "Sit down between hips keeping torso upright, pause briefly at bottom, and drive back to standing.",
        "Inhale on descent; exhale on ascent.",
        ["Letting weight pull chest forward", "Heels coming off floor"],
        "Keep elbows inside knees at the bottom to encourage upright posture.",
        "3",
        "10-15",
        [("quadriceps", "primary", 1.0), ("glutes", "secondary", 0.7), ("adductors", "secondary", 0.4), ("abdominals", "stabilizer", 0.35)],
    ),
    _ex(
        "leg-extension",
        "Leg Extension",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "leg_curl_ext",
        "Leg_Extensions",
        "Single-joint knee extension isolating all four quadriceps heads.",
        "Align knee joint with machine pivot and position shin pad just above the ankles.",
        "Extend knees smoothly to full contraction, pause 1 second, and lower slowly.",
        "Exhale on extension; inhale on descent.",
        ["Swinging hips off seat", "Dropping weight stack"],
        "Adjust backrest and pad so knees do not shear uncomfortably.",
        "3",
        "10-15",
        [("quadriceps", "primary", 1.0)],
    ),
    _ex(
        "romanian-deadlift",
        "Romanian Deadlift (RDL)",
        "compound",
        "weighted",
        "intermediate",
        "both",
        "barbell",
        "Romanian_Deadlift",
        "Hip-hinge compound exercise loading hamstrings, glutes, and spinal erectors in a lengthened range.",
        "Stand holding barbell or dumbbells at hip level with soft knee bend and lats engaged.",
        "Push hips straight back while keeping bar close to thighs until a deep hamstring stretch is felt at mid-shin, then drive hips forward.",
        "Inhale/brace before hinge; exhale as hips lock out.",
        ["Squatting the weight instead of hinging hips back", "Rounding thoracic/lumbar spine", "Bar drifting away from legs"],
        "Stop descent as soon as hips stop traveling backward to avoid lumbar flexion.",
        "3-4",
        "6-12",
        [("hamstrings", "primary", 1.0), ("glutes", "primary", 0.85), ("adductors", "secondary", 0.35), ("forearms", "stabilizer", 0.35)],
    ),
    _ex(
        "lying-leg-curl",
        "Lying Leg Curl",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "leg_curl_ext",
        "Lying_Leg_Curls",
        "Knee-flexion machine isolation targeting the hamstrings.",
        "Lie prone with knees aligned at bench pivot and pad resting just above heels.",
        "Curl heels toward glutes while keeping hips pressed into the bench, then lower over 2-3 seconds.",
        "Exhale during curl; inhale while extending legs.",
        ["Hips lifting off pad", "Rushing the eccentric phase"],
        "Keep ankles neutral or slightly dorsiflexed to reduce calf cramping.",
        "3",
        "10-15",
        [("hamstrings", "primary", 1.0), ("calves", "stabilizer", 0.2)],
    ),
    _ex(
        "barbell-hip-thrust",
        "Barbell Hip Thrust",
        "compound",
        "weighted",
        "intermediate",
        "both",
        "barbell",
        "Barbell_Hip_Thrust",
        "Horizontal hip-extension lift placing peak mechanical tension on gluteus maximus.",
        "Rest upper back (inferior scapular border) against a bench with padded barbell across hip crease and shins vertical at top.",
        "Drive through heels to extend hips until torso and thighs are parallel to floor, squeeze glutes, and lower under control.",
        "Exhale at top lockout; inhale on descent.",
        ["Hyperextending lower back instead of tucking pelvis", "Feet placed too close or too far"],
        "Use a barbell pad and keep chin tucked slightly to avoid lumbar arch.",
        "3-4",
        "8-12",
        [("glutes", "primary", 1.0), ("hamstrings", "secondary", 0.55), ("quadriceps", "secondary", 0.35)],
    ),
    _ex(
        "thigh-adductor-machine",
        "Hip Adductor Machine",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "leg_curl_ext",
        "Thigh_Adductor",
        "Targeted hip adduction exercise loading adductor longus, brevis, and magnus.",
        "Sit upright with pads positioned on the inside of the knees/thighs at a comfortable stretch.",
        "Squeeze legs smoothly together, pause, and control pads back to start.",
        "Exhale on adduction; inhale on return.",
        ["Using jerky momentum", "Setting starting angle too wide"],
        "Progress range of motion gradually to protect groin tendons.",
        "3",
        "12-15",
        [("adductors", "primary", 1.0)],
    ),
    _ex(
        "thigh-abductor-machine",
        "Hip Abductor Machine",
        "isolation",
        "weighted",
        "beginner",
        "gym",
        "leg_curl_ext",
        "Thigh_Abductor",
        "Targeted hip abduction isolating gluteus medius, minimus, and TFL.",
        "Sit with pads positioned against the outer knees and core braced.",
        "Press knees outward under control, pause briefly, and return smoothly.",
        "Exhale while pressing outward; inhale on return.",
        ["Bouncing weight stack", "Leaning excessively forward/backward"],
        "Use smooth tempo without slamming weights.",
        "3",
        "12-20",
        [("abductors", "primary", 1.0), ("glutes", "secondary", 0.45)],
    ),
    _ex(
        "standing-calf-raise",
        "Standing Calf Raise",
        "isolation",
        "weighted",
        "beginner",
        "both",
        "bodyweight",
        "Standing_Calf_Raises",
        "Straight-knee plantarflexion prioritizing the gastrocnemius.",
        "Stand with balls of feet on an elevated edge/step and knees straight (not hyperextended).",
        "Lower heels slowly for a full stretch (pause 1-2s), then press high onto toes and squeeze.",
        "Inhale on lower; exhale on rise.",
        ["Bouncing rapidly through the Achilles tendon", "Bending knees on the ascent"],
        "Pause briefly at the bottom stretch to maximize stimulus rather than rebounding.",
        "3-4",
        "12-20",
        [("calves", "primary", 1.0)],
    ),
    _ex(
        "seated-calf-raise",
        "Seated Calf Raise",
        "isolation",
        "weighted",
        "beginner",
        "both",
        "barbell",
        "Barbell_Seated_Calf_Raise",
        "Bent-knee plantarflexion emphasizing the soleus muscle.",
        "Sit with balls of feet on a block and weight resting across lower thighs just above knees.",
        "Lower heels into a controlled stretch, then press up smoothly through the big toe.",
        "Inhale on stretch; exhale on contraction.",
        ["Shortening the bottom stretch", "Bouncing weight on knees"],
        "Use a pad under barbell or machine thigh pad for comfort.",
        "3",
        "12-20",
        [("calves", "primary", 1.0)],
    ),
]


# (name, split_type, days_per_week, description, [(day_order, day_name, is_rest, [muscle_slugs], [exercise_slugs])])
PREDEFINED_SPLITS: list[tuple[str, str, int, str, list[tuple[int, str, bool, list[str], list[str]]]]] = [
    (
        "Push Pull Legs (6-Day)",
        "push_pull_legs",
        6,
        "Classic 6-day PPL hitting each major muscle group twice weekly with 1 rest day.",
        [
            (1, "Push A (Chest, Shoulders, Triceps)", False, ["chest", "upper_chest", "middle_chest", "anterior_deltoid", "lateral_deltoid", "triceps"], ["barbell-bench-press", "incline-dumbbell-press", "dumbbell-shoulder-press", "lateral-raise", "triceps-rope-pushdown"]),
            (2, "Pull A (Back, Rear Delts, Biceps)", False, ["back", "latissimus_dorsi", "rhomboids", "posterior_deltoid", "biceps", "brachialis"], ["pull-up", "bent-over-barbell-row", "face-pull", "barbell-bicep-curl", "dumbbell-hammer-curl"]),
            (3, "Legs A (Quads, Hamstrings, Glutes, Calves)", False, ["quadriceps", "hamstrings", "glutes", "calves", "abdominals"], ["barbell-back-squat", "romanian-deadlift", "leg-extension", "lying-leg-curl", "standing-calf-raise"]),
            (4, "Push B (Hypertrophy Focus)", False, ["chest", "upper_chest", "lower_chest", "lateral_deltoid", "triceps"], ["incline-dumbbell-press", "cable-crossover", "lateral-raise", "overhead-cable-triceps-ext"]),
            (5, "Pull B (Width & Thickness)", False, ["back", "latissimus_dorsi", "trapezius", "rhomboids", "posterior_deltoid", "biceps"], ["lat-pulldown", "seated-cable-row", "barbell-shrug", "reverse-dumbbell-fly", "dumbbell-bicep-curl"]),
            (6, "Legs B (Posterior & Unilateral)", False, ["glutes", "hamstrings", "quadriceps", "adductors", "calves"], ["barbell-hip-thrust", "leg-press", "lying-leg-curl", "thigh-adductor-machine", "seated-calf-raise"]),
        ],
    ),
    (
        "Upper / Lower (4-Day)",
        "upper_lower",
        4,
        "Balanced 4-day split pairing two upper-body and two lower-body sessions.",
        [
            (1, "Upper A (Strength)", False, ["chest", "back", "shoulders", "biceps", "triceps"], ["barbell-bench-press", "bent-over-barbell-row", "barbell-overhead-press", "barbell-bicep-curl", "triceps-rope-pushdown"]),
            (2, "Lower A (Quad & Core Bias)", False, ["quadriceps", "hamstrings", "glutes", "calves", "abdominals"], ["barbell-back-squat", "romanian-deadlift", "leg-press", "standing-calf-raise", "hanging-leg-raise"]),
            (3, "Upper B (Hypertrophy)", False, ["upper_chest", "latissimus_dorsi", "lateral_deltoid", "posterior_deltoid", "brachialis", "triceps"], ["incline-dumbbell-press", "lat-pulldown", "seated-cable-row", "lateral-raise", "face-pull", "dumbbell-hammer-curl", "ez-bar-skullcrusher"]),
            (4, "Lower B (Posterior Bias)", False, ["glutes", "hamstrings", "quadriceps", "abductors", "calves"], ["barbell-hip-thrust", "goblet-squat", "lying-leg-curl", "thigh-abductor-machine", "seated-calf-raise"]),
        ],
    ),
    (
        "Full Body (3-Day)",
        "full_body",
        3,
        "Efficient 3-day full-body template ideal for beginners or busy schedules.",
        [
            (1, "Full Body A", False, ["chest", "back", "quadriceps", "shoulders", "abdominals"], ["barbell-bench-press", "lat-pulldown", "barbell-back-squat", "lateral-raise", "plank"]),
            (2, "Full Body B", False, ["upper_chest", "latissimus_dorsi", "hamstrings", "glutes", "biceps"], ["incline-dumbbell-press", "seated-cable-row", "romanian-deadlift", "barbell-hip-thrust", "dumbbell-bicep-curl"]),
            (3, "Full Body C", False, ["shoulders", "back", "quadriceps", "triceps", "calves"], ["dumbbell-shoulder-press", "one-arm-dumbbell-row", "leg-press", "triceps-rope-pushdown", "standing-calf-raise"]),
        ],
    ),
    (
        "Bro Split (5-Day)",
        "bro_split",
        5,
        "Dedicated muscle-group focus across five training days.",
        [
            (1, "Chest Day", False, ["chest", "upper_chest", "middle_chest", "lower_chest"], ["barbell-bench-press", "incline-dumbbell-press", "decline-barbell-bench-press", "cable-crossover"]),
            (2, "Back Day", False, ["back", "latissimus_dorsi", "rhomboids", "trapezius"], ["pull-up", "bent-over-barbell-row", "seated-cable-row", "barbell-shrug"]),
            (3, "Shoulders Day", False, ["shoulders", "anterior_deltoid", "lateral_deltoid", "posterior_deltoid"], ["barbell-overhead-press", "lateral-raise", "face-pull", "reverse-dumbbell-fly"]),
            (4, "Legs Day", False, ["quadriceps", "hamstrings", "glutes", "calves"], ["barbell-back-squat", "romanian-deadlift", "leg-extension", "lying-leg-curl", "standing-calf-raise"]),
            (5, "Arms & Core Day", False, ["biceps", "brachialis", "triceps", "forearms", "abdominals"], ["barbell-bicep-curl", "dumbbell-hammer-curl", "ez-bar-skullcrusher", "triceps-rope-pushdown", "cable-wrist-curl", "hanging-leg-raise"]),
        ],
    ),
    (
        "Arnold Split (6-Day)",
        "arnold_split",
        6,
        "Chest & Back, Shoulders & Arms, and Legs repeated across six training days.",
        [
            (1, "Chest & Back A", False, ["chest", "back", "latissimus_dorsi", "rhomboids"], ["barbell-bench-press", "incline-dumbbell-press", "pull-up", "bent-over-barbell-row"]),
            (2, "Shoulders & Arms A", False, ["shoulders", "biceps", "brachialis", "triceps"], ["barbell-overhead-press", "lateral-raise", "barbell-bicep-curl", "ez-bar-skullcrusher"]),
            (3, "Legs & Abs A", False, ["quadriceps", "hamstrings", "glutes", "calves", "abdominals"], ["barbell-back-squat", "romanian-deadlift", "lying-leg-curl", "standing-calf-raise", "hanging-leg-raise"]),
            (4, "Chest & Back B", False, ["upper_chest", "middle_chest", "latissimus_dorsi", "trapezius"], ["incline-dumbbell-press", "pec-deck-fly", "lat-pulldown", "seated-cable-row"]),
            (5, "Shoulders & Arms B", False, ["anterior_deltoid", "lateral_deltoid", "posterior_deltoid", "biceps", "triceps", "forearms"], ["dumbbell-shoulder-press", "face-pull", "dumbbell-hammer-curl", "triceps-rope-pushdown", "cable-wrist-curl"]),
            (6, "Legs & Abs B", False, ["quadriceps", "glutes", "hamstrings", "adductors", "calves", "obliques"], ["leg-press", "barbell-hip-thrust", "leg-extension", "thigh-adductor-machine", "seated-calf-raise", "cable-russian-twist"]),
        ],
    ),
    (
        "Single Muscle Split (5-Day)",
        "single_muscle",
        5,
        "One primary muscle group focus per session across five days.",
        [
            (1, "Chest Focus", False, ["chest", "upper_chest", "middle_chest"], ["barbell-bench-press", "incline-dumbbell-press", "dumbbell-chest-fly"]),
            (2, "Back Focus", False, ["back", "latissimus_dorsi", "rhomboids"], ["lat-pulldown", "one-arm-dumbbell-row", "seated-cable-row"]),
            (3, "Quadriceps & Glutes Focus", False, ["quadriceps", "glutes"], ["barbell-back-squat", "leg-press", "leg-extension"]),
            (4, "Shoulders Focus", False, ["shoulders", "anterior_deltoid", "lateral_deltoid", "posterior_deltoid"], ["dumbbell-shoulder-press", "lateral-raise", "reverse-dumbbell-fly"]),
            (5, "Hamstrings & Calves Focus", False, ["hamstrings", "calves"], ["romanian-deadlift", "lying-leg-curl", "standing-calf-raise"]),
        ],
    ),
    (
        "Double Muscle Split (4-Day)",
        "double_muscle",
        4,
        "Pairs two complementary muscle groups per training session.",
        [
            (1, "Chest & Triceps", False, ["chest", "triceps"], ["barbell-bench-press", "incline-dumbbell-press", "triceps-rope-pushdown", "overhead-cable-triceps-ext"]),
            (2, "Back & Biceps", False, ["back", "latissimus_dorsi", "biceps", "brachialis"], ["pull-up", "bent-over-barbell-row", "barbell-bicep-curl", "dumbbell-hammer-curl"]),
            (3, "Shoulders & Core", False, ["shoulders", "abdominals", "obliques"], ["dumbbell-shoulder-press", "lateral-raise", "face-pull", "plank", "cable-russian-twist"]),
            (4, "Quads & Hamstrings", False, ["quadriceps", "hamstrings", "glutes", "calves"], ["barbell-back-squat", "romanian-deadlift", "lying-leg-curl", "standing-calf-raise"]),
        ],
    ),
    (
        "Triple Muscle Split (3-Day)",
        "triple_muscle",
        3,
        "Three-day split pairing three muscle groups per session.",
        [
            (1, "Chest, Shoulders & Triceps", False, ["chest", "shoulders", "triceps"], ["barbell-bench-press", "dumbbell-shoulder-press", "lateral-raise", "triceps-rope-pushdown"]),
            (2, "Back, Rear Delts & Biceps", False, ["back", "posterior_deltoid", "biceps"], ["lat-pulldown", "seated-cable-row", "reverse-dumbbell-fly", "dumbbell-bicep-curl"]),
            (3, "Quads, Hamstrings & Calves", False, ["quadriceps", "hamstrings", "glutes", "calves"], ["goblet-squat", "romanian-deadlift", "barbell-hip-thrust", "standing-calf-raise"]),
        ],
    ),
    (
        "7-Day PPL + Active Recovery",
        "push_pull_legs",
        7,
        "Six training days paired with a dedicated Rest & Mobility Recovery day.",
        [
            (1, "Push A", False, ["chest", "anterior_deltoid", "triceps"], ["barbell-bench-press", "incline-dumbbell-press", "triceps-rope-pushdown"]),
            (2, "Pull A", False, ["back", "latissimus_dorsi", "biceps"], ["pull-up", "seated-cable-row", "barbell-bicep-curl"]),
            (3, "Legs A", False, ["quadriceps", "hamstrings", "calves"], ["barbell-back-squat", "romanian-deadlift", "standing-calf-raise"]),
            (4, "Push B", False, ["upper_chest", "lateral_deltoid", "triceps"], ["incline-dumbbell-press", "lateral-raise", "overhead-cable-triceps-ext"]),
            (5, "Pull B", False, ["rhomboids", "posterior_deltoid", "brachialis"], ["bent-over-barbell-row", "face-pull", "dumbbell-hammer-curl"]),
            (6, "Legs B", False, ["glutes", "hamstrings", "adductors"], ["barbell-hip-thrust", "lying-leg-curl", "thigh-adductor-machine"]),
            (7, "Rest & Recovery Day", True, [], []),
        ],
    ),
]


def seed_phase2_catalog(db: Session) -> dict[str, int]:
    """Seed muscle groups, individual muscles, curated exercises, verified media, and predefined splits."""
    counts = {"muscle_groups": 0, "individual_muscles": 0, "exercises": 0, "splits": 0}

    # 1. Muscle groups (parents first, then children)
    group_by_slug = {g.slug: g for g in db.scalars(select(MuscleGroup)).all()}
    for slug, name, parent_slug, order in MUSCLE_GROUPS_DATA:
        if parent_slug is None and slug not in group_by_slug:
            grp = MuscleGroup(slug=slug, name=name, parent_group_id=None, display_order=order)
            db.add(grp)
            db.flush()
            group_by_slug[slug] = grp
            counts["muscle_groups"] += 1

    for slug, name, parent_slug, order in MUSCLE_GROUPS_DATA:
        if parent_slug is not None and slug not in group_by_slug:
            parent = group_by_slug[parent_slug]
            grp = MuscleGroup(slug=slug, name=name, parent_group_id=parent.id, display_order=order)
            db.add(grp)
            db.flush()
            group_by_slug[slug] = grp
            counts["muscle_groups"] += 1

    # 2. Individual muscles (bilateral left/right where applicable)
    indiv_by_slug = {m.slug: m for m in db.scalars(select(IndividualMuscle)).all()}
    for group_slug, slug_base, anatomical_name, bilateral, rec_hours, is_large in INDIVIDUAL_MUSCLES_DATA:
        grp = group_by_slug[group_slug]
        entries = (
            [(f"{slug_base}_left", f"{anatomical_name} (Left)", "left"), (f"{slug_base}_right", f"{anatomical_name} (Right)", "right")]
            if bilateral
            else [(slug_base, anatomical_name, "bilateral")]
        )
        for m_slug, m_name, side in entries:
            resolved_mesh_node = MESH_NODE_NAME_MAP.get((slug_base, side))
            if m_slug not in indiv_by_slug:
                im = IndividualMuscle(
                    muscle_group_id=grp.id,
                    slug=m_slug,
                    anatomical_name=m_name,
                    side=side,
                    mesh_node_name=resolved_mesh_node,
                    base_recovery_hours=rec_hours,
                    is_large_muscle=is_large,
                )
                db.add(im)
                db.flush()
                indiv_by_slug[m_slug] = im
                counts["individual_muscles"] += 1
            elif indiv_by_slug[m_slug].mesh_node_name is None and resolved_mesh_node is not None:
                indiv_by_slug[m_slug].mesh_node_name = resolved_mesh_node

    # 3. Equipment lookup & media uniqueness check
    eq_by_slug = {e.slug: e for e in db.scalars(select(Equipment)).all()}
    existing_exercises = {e.slug: e for e in db.scalars(select(Exercise)).all()}
    used_media_urls: set[str] = set(db.scalars(select(ExerciseMedia.url)).all())

    now = datetime.now(timezone.utc)
    for item in CURATED_EXERCISES:
        if item["slug"] in existing_exercises:
            continue

        img_urls = [
            f"{FREE_EX_DB_BASE}/{item['free_db_id']}/0.jpg",
            f"{FREE_EX_DB_BASE}/{item['free_db_id']}/1.jpg",
        ]
        # Enforce Phase 0 media license & non-duplication guardrail
        for url in img_urls:
            if url in used_media_urls:
                raise ValueError(f"Duplicate demonstration URL detected across exercises: {url}")
            used_media_urls.add(url)

        eq = eq_by_slug.get(item["equipment_slug"]) if item["equipment_slug"] else None
        ex = Exercise(
            slug=item["slug"],
            name=item["name"],
            description=item["description"],
            category=item["category"],
            modality=item["modality"],
            difficulty=item["difficulty"],
            location_support=item["location_support"],
            equipment_id=eq.id if eq else None,
            starting_position=item["starting_position"],
            movement_technique=item["movement_technique"],
            breathing_instructions=item["breathing_instructions"],
            common_mistakes_json=item["common_mistakes"],
            safety_considerations=item["safety_considerations"],
            suggested_sets=item["suggested_sets"],
            suggested_reps=item["suggested_reps"],
            source_name="free-exercise-db",
            license_spdx="Unlicense",
        )
        db.add(ex)
        db.flush()

        for idx, url in enumerate(img_urls):
            db.add(
                ExerciseMedia(
                    exercise_id=ex.id,
                    media_type="image",
                    url=url,
                    caption="Starting position" if idx == 0 else "Peak / end position",
                    display_order=idx,
                    source_name="free-exercise-db",
                    license_spdx="Unlicense",
                    attribution_text=FREE_EX_DB_ATTR,
                    verified_at=now,
                )
            )

        # Map each group to its left/right or bilateral IndividualMuscle rows
        for group_key, role, weight in item["muscles"]:
            left_key = f"{group_key}_left"
            right_key = f"{group_key}_right"
            if left_key in indiv_by_slug and right_key in indiv_by_slug:
                targets = [indiv_by_slug[left_key], indiv_by_slug[right_key]]
            elif group_key in indiv_by_slug:
                targets = [indiv_by_slug[group_key]]
            else:
                raise ValueError(f"Unknown individual muscle target '{group_key}' for {item['slug']}")

            for target in targets:
                db.add(
                    ExerciseMuscleMapping(
                        exercise_id=ex.id,
                        individual_muscle_id=target.id,
                        role=role,
                        contribution_weight=weight,
                    )
                )

        existing_exercises[ex.slug] = ex
        counts["exercises"] += 1

    # 3b. Seed full public-domain free-exercise-db catalog (835 additional exercises) in fast batches
    catalog_path = Path(__file__).with_name("free_exercise_db_catalog.json")
    if catalog_path.exists():
        with catalog_path.open("r", encoding="utf-8") as fh:
            full_catalog: list[dict] = json.load(fh)

        batch_exercises: list[Exercise] = []
        batch_media: list[ExerciseMedia] = []
        batch_mappings: list[ExerciseMuscleMapping] = []

        for item in full_catalog:
            if item["slug"] in existing_exercises:
                continue

            ex_id = uuid.uuid4()
            eq_slug = item.get("equipment_slug")
            eq = eq_by_slug.get(eq_slug) if eq_slug else None

            ex = Exercise(
                id=ex_id,
                slug=item["slug"],
                name=item["name"],
                description=item["description"],
                category=item["category"],
                modality=item["modality"],
                difficulty=item["difficulty"],
                location_support=item["location_support"],
                equipment_id=eq.id if eq else None,
                starting_position=item["starting_position"],
                movement_technique=item["movement_technique"],
                breathing_instructions="Inhale on the lowering/eccentric phase; exhale smoothly through exertion.",
                common_mistakes_json=[
                    "Using excessive momentum instead of controlled tempo",
                    "Cutting range of motion short under heavy load",
                ],
                safety_considerations="Maintain neutral posture and select a load that preserves clean technique.",
                suggested_sets="3-4",
                suggested_reps="8-12",
                source_name="free-exercise-db",
                license_spdx="Unlicense",
            )
            batch_exercises.append(ex)
            existing_exercises[ex.slug] = ex

            for idx, rel_img in enumerate(item.get("images", [])[:2]):
                url = f"{FREE_EX_DB_BASE}/{rel_img}"
                if url in used_media_urls:
                    continue
                used_media_urls.add(url)
                batch_media.append(
                    ExerciseMedia(
                        exercise_id=ex_id,
                        media_type="image",
                        url=url,
                        caption="Starting position" if idx == 0 else "Peak / end position",
                        display_order=idx,
                        source_name="free-exercise-db",
                        license_spdx="Unlicense",
                        attribution_text=FREE_EX_DB_ATTR,
                        verified_at=now,
                    )
                )

            seen_indiv: set[uuid.UUID] = set()
            for group_key, role, weight in item.get("muscles", []):
                left_key = f"{group_key}_left"
                right_key = f"{group_key}_right"
                if left_key in indiv_by_slug and right_key in indiv_by_slug:
                    targets = [indiv_by_slug[left_key], indiv_by_slug[right_key]]
                elif group_key in indiv_by_slug:
                    targets = [indiv_by_slug[group_key]]
                else:
                    targets = []

                for target in targets:
                    if target.id in seen_indiv:
                        continue
                    seen_indiv.add(target.id)
                    batch_mappings.append(
                        ExerciseMuscleMapping(
                            exercise_id=ex_id,
                            individual_muscle_id=target.id,
                            role=role,
                            contribution_weight=float(weight),
                        )
                    )

            counts["exercises"] += 1

        if batch_exercises:
            db.add_all(batch_exercises)
            db.flush()
        if batch_media:
            db.add_all(batch_media)
        if batch_mappings:
            db.add_all(batch_mappings)

    # 4. Predefined system workout split templates
    existing_templates = set(
        db.scalars(select(WorkoutSplit.name).where(WorkoutSplit.is_template.is_(True))).all()
    )
    for split_name, split_type, days_per_week, desc, day_defs in PREDEFINED_SPLITS:
        if split_name in existing_templates:
            continue
        split = WorkoutSplit(
            user_id=None,
            name=split_name,
            split_type=split_type,
            days_per_week=days_per_week,
            description=desc,
            is_template=True,
            is_active=False,
        )
        db.add(split)
        db.flush()

        for day_order, day_name, is_rest, muscle_slugs, ex_slugs in day_defs:
            day = WorkoutDay(
                split_id=split.id,
                day_order=day_order,
                name=day_name,
                is_rest_day=is_rest,
            )
            db.add(day)
            db.flush()

            for m_slug in muscle_slugs:
                mg = group_by_slug.get(m_slug)
                if mg is not None:
                    db.add(ScheduledMuscle(workout_day_id=day.id, muscle_group_id=mg.id))

            for ex_idx, ex_slug in enumerate(ex_slugs):
                ex = existing_exercises.get(ex_slug)
                if ex is not None:
                    db.add(
                        ScheduledExercise(
                            workout_day_id=day.id,
                            exercise_id=ex.id,
                            order_index=ex_idx,
                            target_sets=3,
                            target_reps=ex.suggested_reps,
                        )
                    )
        counts["splits"] += 1

    db.commit()
    return counts
