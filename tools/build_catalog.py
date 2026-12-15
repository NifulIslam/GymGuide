#!/usr/bin/env python3
"""
Builds the exercise + equipment catalog used by the backend.

Photos and base instructions come from free-exercise-db
(https://github.com/yuhonas/free-exercise-db, released under the Unlicense / public domain).
Coaching cues, common mistakes, movement patterns and load ratios are curated here.

Usage:  python3 tools/build_catalog.py            (needs network + Pillow)
Output: src/main/resources/catalog/*.json and src/main/resources/static/media/{ex,eq}/*.jpg
"""
import io
import json
import pathlib
import urllib.request

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[1]
RES = ROOT / "src/main/resources"
EX_DIR = RES / "static/media/ex"
EQ_DIR = RES / "static/media/eq"
DATA_URL = "https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/dist/exercises.json"
IMG_URL = "https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises/{}"

# ---------------------------------------------------------------------------
# Equipment: id, display name, category, image source exercise
# ---------------------------------------------------------------------------
EQUIPMENT = [
    ("barbell", "Barbell & plates", "Free weights", "Barbell_Deadlift"),
    ("rack", "Squat / power rack", "Free weights", "Barbell_Squat"),
    ("bench", "Adjustable bench", "Free weights", "Dumbbell_Bench_Press"),
    ("dumbbells", "Dumbbells", "Free weights", "Dumbbell_Bicep_Curl"),
    ("kettlebells", "Kettlebells", "Free weights", "One-Arm_Kettlebell_Swings"),
    ("cable", "Cable station", "Cables", "Cable_Crossover"),
    ("lat_pulldown", "Lat pulldown", "Machines", "Wide-Grip_Lat_Pulldown"),
    ("row_machine", "Seated row", "Machines", "Seated_Cable_Rows"),
    ("chest_press", "Chest press machine", "Machines", "Leverage_Chest_Press"),
    ("pec_deck", "Pec deck / rear delt fly", "Machines", "Butterfly"),
    ("shoulder_press", "Shoulder press machine", "Machines", "Leverage_Shoulder_Press"),
    ("smith", "Smith machine", "Machines", "Smith_Machine_Squat"),
    ("leg_press", "Leg press", "Machines", "Leg_Press"),
    ("hack_squat", "Hack squat", "Machines", "Hack_Squat"),
    ("leg_extension", "Leg extension", "Machines", "Leg_Extensions"),
    ("leg_curl", "Leg curl", "Machines", "Lying_Leg_Curls"),
    ("calf_machine", "Calf raise machine", "Machines", "Standing_Calf_Raises"),
    ("abductor", "Hip abductor", "Machines", "Thigh_Abductor"),
    ("preacher", "Preacher curl bench", "Machines", "Preacher_Curl"),
    ("pullup_bar", "Pull-up bar", "Bodyweight", "Pullups"),
    ("dip_station", "Dip station", "Bodyweight", "Dips_-_Triceps_Version"),
    ("medicine_ball", "Medicine ball", "Accessories", "Weighted_Crunches"),
    ("ab_wheel", "Ab wheel", "Accessories", "Ab_Roller"),
    ("treadmill", "Treadmill", "Cardio", "Walking_Treadmill"),
    ("bike", "Stationary bike", "Cardio", "Bicycling_Stationary"),
    ("elliptical", "Elliptical", "Cardio", "Elliptical_Trainer"),
    ("rower", "Rowing machine", "Cardio", "Rowing_Stationary"),
    ("stair", "Stair climber", "Cardio", "Stairmaster"),
]

# ---------------------------------------------------------------------------
# Coaching per movement pattern (used unless an exercise overrides)
# ---------------------------------------------------------------------------
PATTERN_TIPS = {
    "HORIZONTAL_PUSH": (
        ["Shoulder blades pulled back and down before the first rep",
         "Wrists stacked over elbows; elbows about 45° from your torso",
         "Control the lowering for ~2 seconds, then press with intent"],
        ["Elbows flared straight out to 90°", "Bouncing the weight off the chest",
         "Hips lifting off the bench to grind a rep"]),
    "INCLINE_PUSH": (
        ["Bench at 30–45°, not steeper", "Lower toward the upper chest",
         "Keep feet planted and upper back tight"],
        ["Bench set too upright (turns into a shoulder press)", "Losing the shoulder-blade squeeze"]),
    "VERTICAL_PUSH": (
        ["Squeeze glutes and brace your core, ribs down",
         "Press in a straight line; head moves slightly back then through",
         "Finish with arms by the ears"],
        ["Leaning back into a standing incline press", "Pressing behind the neck",
         "Shrugging the shoulders up to the ears"]),
    "VERTICAL_PULL": (
        ["Start each rep by pulling the shoulder blades down",
         "Drive elbows toward your back pockets", "Full stretch at the top of every rep"],
        ["Yanking with the lower back / swinging", "Half reps that never reach full stretch",
         "Pulling the bar behind the neck"]),
    "HORIZONTAL_PULL": (
        ["Neutral spine and braced torso", "Lead with the elbows, squeeze the shoulder blades",
         "Pause briefly when the handle touches your body"],
        ["Rounding the lower back", "Jerking the weight with body momentum",
         "Shrugging instead of rowing"]),
    "CHEST_ISO": (
        ["Soft, fixed bend in the elbows", "Move in a wide hugging arc",
         "Squeeze the chest for a second at the middle"],
        ["Turning the fly into a press", "Going so deep the shoulders roll forward"]),
    "LATERAL_DELT": (
        ["Slight forward lean, lead with the elbows",
         "Raise to shoulder height, not higher", "Lower slowly — about 2–3 seconds"],
        ["Swinging the weight up with the hips", "Shrugging the traps on every rep",
         "Using weights so heavy the range shrinks"]),
    "REAR_DELT": (
        ["Arms slightly bent, pull wide", "Think 'hands out', not 'hands back'",
         "Light weight, strict control"],
        ["Squeezing shoulder blades so hard it becomes a row", "Using momentum"]),
    "BICEPS": (
        ["Elbows pinned to your sides", "Full stretch at the bottom of each rep",
         "Lower slower than you lift"],
        ["Swinging the torso to move the weight", "Elbows drifting forward",
         "Cutting the bottom half of the rep"]),
    "TRICEPS": (
        ["Upper arms stay still — only the elbow moves", "Lock out fully and squeeze",
         "Control the return to a full stretch"],
        ["Elbows flaring out or drifting", "Leaning over the weight to push it with bodyweight"]),
    "SQUAT": (
        ["Brace like you're about to be poked in the stomach",
         "Knees travel in line with the toes", "Sit down between the hips, keep the whole foot planted"],
        ["Knees caving inward", "Heels lifting off the floor",
         "Lower back rounding at the bottom"]),
    "HINGE": (
        ["Push the hips back like closing a car door with your butt",
         "Weight stays close to the legs", "Neutral spine from head to hips"],
        ["Rounding the back to reach lower", "Turning it into a squat with too much knee bend",
         "Over-leaning back at lockout"]),
    "LUNGE": (
        ["Take a long enough step that the front shin stays fairly vertical",
         "Front knee tracks over the middle toes", "Torso tall, drive through the front heel"],
        ["Front knee collapsing inward", "Tiny steps that overload the knee",
         "Back knee slamming into the floor"]),
    "QUAD_ISO": (
        ["Knee joint lined up with the machine's pivot", "Squeeze at the top for a second",
         "Lower under control"],
        ["Kicking the weight up with momentum", "Hips lifting off the seat"]),
    "HAM_ISO": (
        ["Pad sits just above the heels", "Hips stay pinned to the pad",
         "Slow lowering for the hamstrings"],
        ["Hips lifting to cheat the weight", "Letting the stack drop between reps"]),
    "GLUTE": (
        ["Chin tucked, ribs down", "Drive through the heels",
         "Squeeze the glutes hard at the top, don't over-arch"],
        ["Arching the lower back instead of extending the hips", "Feet too far from the body"]),
    "CALVES": (
        ["Full stretch at the bottom with a 1-second pause", "Rise onto the big toe",
         "Controlled tempo — no bouncing"],
        ["Bouncing out of the bottom", "Tiny range of motion"]),
    "CORE": (
        ["Ribs down, low back neutral", "Breathe out as you brace",
         "Quality over quantity — stop when form slips"],
        ["Hips sagging or piking", "Holding the breath", "Pulling on the neck"]),
    "CARDIO": (
        ["Warm up 3–5 minutes easy", "Stay tall and relaxed through the shoulders",
         "Use the heart-rate zones shown on the card"],
        ["Going all-out from the first minute", "Holding the handrails (treadmill / stairs)",
         "Skipping the cool-down"]),
}

# id, source, name, pattern, primary, secondary, mechanic, requires, load, ratio, level, impact
# requires = list of alternative equipment sets ([] means bodyweight)
# load: BB barbell(total) | DB dumbbell(per hand) | KB kettlebell | MC machine stack | CB cable | BW bodyweight | TIME hold | CARDIO
# ratio = beginner working weight at ~10 reps as fraction of bodyweight
EX = [
    # Chest
    ("bb_bench", "Barbell_Bench_Press_-_Medium_Grip", "Barbell bench press", "HORIZONTAL_PUSH", ["CHEST"], ["TRICEPS", "SHOULDERS"], "COMPOUND", [["barbell", "bench"]], "BB", 0.50, "B", None),
    ("db_bench", "Dumbbell_Bench_Press", "Dumbbell bench press", "HORIZONTAL_PUSH", ["CHEST"], ["TRICEPS", "SHOULDERS"], "COMPOUND", [["dumbbells", "bench"]], "DB", 0.16, "B", None),
    ("machine_chest", "Leverage_Chest_Press", "Machine chest press", "HORIZONTAL_PUSH", ["CHEST"], ["TRICEPS", "SHOULDERS"], "COMPOUND", [["chest_press"]], "MC", 0.45, "B", None),
    ("smith_bench", "Smith_Machine_Bench_Press", "Smith machine bench press", "HORIZONTAL_PUSH", ["CHEST"], ["TRICEPS", "SHOULDERS"], "COMPOUND", [["smith", "bench"]], "BB", 0.45, "B", None),
    ("pushup", "Pushups", "Push-up", "HORIZONTAL_PUSH", ["CHEST"], ["TRICEPS", "SHOULDERS", "CORE"], "COMPOUND", [[]], "BW", 0, "B", None),
    ("incline_db", "Incline_Dumbbell_Press", "Incline dumbbell press", "INCLINE_PUSH", ["CHEST"], ["SHOULDERS", "TRICEPS"], "COMPOUND", [["dumbbells", "bench"]], "DB", 0.14, "B", None),
    ("incline_bb", "Barbell_Incline_Bench_Press_-_Medium_Grip", "Incline barbell press", "INCLINE_PUSH", ["CHEST"], ["SHOULDERS", "TRICEPS"], "COMPOUND", [["barbell", "bench"]], "BB", 0.42, "B", None),
    ("smith_incline", "Smith_Machine_Incline_Bench_Press", "Smith incline press", "INCLINE_PUSH", ["CHEST"], ["SHOULDERS", "TRICEPS"], "COMPOUND", [["smith", "bench"]], "BB", 0.40, "B", None),
    ("pec_deck", "Butterfly", "Pec deck fly", "CHEST_ISO", ["CHEST"], [], "ISOLATION", [["pec_deck"]], "MC", 0.30, "B", None),
    ("cable_fly", "Cable_Crossover", "Cable crossover", "CHEST_ISO", ["CHEST"], [], "ISOLATION", [["cable"]], "CB", 0.10, "B", None),
    ("db_fly", "Dumbbell_Flyes", "Dumbbell fly", "CHEST_ISO", ["CHEST"], [], "ISOLATION", [["dumbbells", "bench"]], "DB", 0.07, "B", None),
    # Back
    ("lat_pulldown", "Wide-Grip_Lat_Pulldown", "Lat pulldown", "VERTICAL_PULL", ["BACK"], ["BICEPS"], "COMPOUND", [["lat_pulldown"], ["cable"]], "MC", 0.50, "B", None),
    ("pullup", "Pullups", "Pull-up", "VERTICAL_PULL", ["BACK"], ["BICEPS"], "COMPOUND", [["pullup_bar"]], "BW", 0, "I", None),
    ("chinup", "Chin-Up", "Chin-up", "VERTICAL_PULL", ["BACK"], ["BICEPS"], "COMPOUND", [["pullup_bar"]], "BW", 0, "I", None),
    ("straight_arm", "Straight-Arm_Pulldown", "Straight-arm pulldown", "VERTICAL_PULL", ["BACK"], [], "ISOLATION", [["cable"], ["lat_pulldown"]], "CB", 0.20, "B", None),
    ("cable_row", "Seated_Cable_Rows", "Seated cable row", "HORIZONTAL_PULL", ["BACK"], ["BICEPS"], "COMPOUND", [["row_machine"], ["cable"]], "MC", 0.50, "B", None),
    ("machine_row", "Leverage_Iso_Row", "Machine row", "HORIZONTAL_PULL", ["BACK"], ["BICEPS"], "COMPOUND", [["row_machine"]], "MC", 0.45, "B", None),
    ("db_row", "One-Arm_Dumbbell_Row", "One-arm dumbbell row", "HORIZONTAL_PULL", ["BACK"], ["BICEPS"], "COMPOUND", [["dumbbells", "bench"]], "DB", 0.22, "B", None),
    ("bb_row", "Bent_Over_Barbell_Row", "Bent-over barbell row", "HORIZONTAL_PULL", ["BACK"], ["BICEPS", "HAMSTRINGS"], "COMPOUND", [["barbell"]], "BB", 0.45, "I", None),
    ("tbar_row", "T-Bar_Row_with_Handle", "T-bar row", "HORIZONTAL_PULL", ["BACK"], ["BICEPS"], "COMPOUND", [["barbell"]], "BB", 0.35, "I", None),
    ("kb_row", "Two-Arm_Kettlebell_Row", "Kettlebell row", "HORIZONTAL_PULL", ["BACK"], ["BICEPS"], "COMPOUND", [["kettlebells"]], "KB", 0.18, "B", None),
    # Shoulders
    ("ohp", "Standing_Military_Press", "Standing overhead press", "VERTICAL_PUSH", ["SHOULDERS"], ["TRICEPS"], "COMPOUND", [["barbell"]], "BB", 0.33, "I", None),
    ("db_ohp", "Seated_Dumbbell_Press", "Seated dumbbell shoulder press", "VERTICAL_PUSH", ["SHOULDERS"], ["TRICEPS"], "COMPOUND", [["dumbbells", "bench"], ["dumbbells"]], "DB", 0.11, "B", None),
    ("machine_ohp", "Leverage_Shoulder_Press", "Machine shoulder press", "VERTICAL_PUSH", ["SHOULDERS"], ["TRICEPS"], "COMPOUND", [["shoulder_press"]], "MC", 0.30, "B", None),
    ("smith_ohp", "Smith_Machine_Overhead_Shoulder_Press", "Smith shoulder press", "VERTICAL_PUSH", ["SHOULDERS"], ["TRICEPS"], "COMPOUND", [["smith", "bench"]], "BB", 0.30, "B", None),
    ("kb_press", "Two-Arm_Kettlebell_Military_Press", "Kettlebell overhead press", "VERTICAL_PUSH", ["SHOULDERS"], ["TRICEPS"], "COMPOUND", [["kettlebells"]], "KB", 0.10, "I", None),
    ("lateral_raise", "Side_Lateral_Raise", "Dumbbell lateral raise", "LATERAL_DELT", ["SHOULDERS"], [], "ISOLATION", [["dumbbells"]], "DB", 0.05, "B", None),
    ("cable_lateral", "Cable_Seated_Lateral_Raise", "Cable lateral raise", "LATERAL_DELT", ["SHOULDERS"], [], "ISOLATION", [["cable"]], "CB", 0.05, "B", None),
    ("face_pull", "Face_Pull", "Face pull", "REAR_DELT", ["SHOULDERS"], ["BACK"], "ISOLATION", [["cable"]], "CB", 0.20, "B", None),
    ("rear_fly", "Reverse_Flyes", "Rear delt dumbbell fly", "REAR_DELT", ["SHOULDERS"], ["BACK"], "ISOLATION", [["dumbbells"]], "DB", 0.05, "B", None),
    ("reverse_pec_deck", "Reverse_Machine_Flyes", "Reverse pec deck", "REAR_DELT", ["SHOULDERS"], ["BACK"], "ISOLATION", [["pec_deck"]], "MC", 0.20, "B", None),
    # Biceps
    ("bb_curl", "Barbell_Curl", "Barbell curl", "BICEPS", ["BICEPS"], [], "ISOLATION", [["barbell"]], "BB", 0.25, "B", None),
    ("db_curl", "Dumbbell_Bicep_Curl", "Dumbbell curl", "BICEPS", ["BICEPS"], [], "ISOLATION", [["dumbbells"]], "DB", 0.08, "B", None),
    ("hammer_curl", "Hammer_Curls", "Hammer curl", "BICEPS", ["BICEPS"], [], "ISOLATION", [["dumbbells"]], "DB", 0.09, "B", None),
    ("preacher_curl", "Preacher_Curl", "Preacher curl", "BICEPS", ["BICEPS"], [], "ISOLATION", [["preacher", "barbell"], ["preacher", "dumbbells"]], "BB", 0.20, "B", None),
    ("cable_curl", "Standing_Biceps_Cable_Curl", "Cable curl", "BICEPS", ["BICEPS"], [], "ISOLATION", [["cable"]], "CB", 0.20, "B", None),
    # Triceps
    ("pushdown", "Triceps_Pushdown_-_Rope_Attachment", "Rope triceps pushdown", "TRICEPS", ["TRICEPS"], [], "ISOLATION", [["cable"]], "CB", 0.22, "B", None),
    ("oh_rope", "Triceps_Overhead_Extension_with_Rope", "Overhead rope extension", "TRICEPS", ["TRICEPS"], [], "ISOLATION", [["cable"]], "CB", 0.16, "B", None),
    ("db_oh_ext", "Standing_Dumbbell_Triceps_Extension", "Overhead dumbbell extension", "TRICEPS", ["TRICEPS"], [], "ISOLATION", [["dumbbells"]], "DB", 0.12, "B", None),
    ("cg_bench", "Close-Grip_Barbell_Bench_Press", "Close-grip bench press", "TRICEPS", ["TRICEPS"], ["CHEST"], "COMPOUND", [["barbell", "bench"]], "BB", 0.40, "I", None),
    ("dips", "Dips_-_Triceps_Version", "Parallel bar dip", "TRICEPS", ["TRICEPS"], ["CHEST", "SHOULDERS"], "COMPOUND", [["dip_station"]], "BW", 0, "I", None),
    ("bench_dips", "Bench_Dips", "Bench dip", "TRICEPS", ["TRICEPS"], [], "ISOLATION", [["bench"]], "BW", 0, "B", None),
    # Quads
    ("back_squat", "Barbell_Squat", "Barbell back squat", "SQUAT", ["QUADS"], ["GLUTES", "CORE"], "COMPOUND", [["barbell", "rack"]], "BB", 0.60, "B", None),
    ("leg_press", "Leg_Press", "Leg press", "SQUAT", ["QUADS"], ["GLUTES"], "COMPOUND", [["leg_press"]], "MC", 1.00, "B", None),
    ("hack_squat", "Hack_Squat", "Hack squat", "SQUAT", ["QUADS"], ["GLUTES"], "COMPOUND", [["hack_squat"]], "MC", 0.50, "B", None),
    ("smith_squat", "Smith_Machine_Squat", "Smith machine squat", "SQUAT", ["QUADS"], ["GLUTES"], "COMPOUND", [["smith"]], "BB", 0.55, "B", None),
    ("goblet_squat", "Goblet_Squat", "Goblet squat", "SQUAT", ["QUADS"], ["GLUTES", "CORE"], "COMPOUND", [["kettlebells"], ["dumbbells"]], "KB", 0.20, "B", None),
    ("bw_squat", "Bodyweight_Squat", "Bodyweight squat", "SQUAT", ["QUADS"], ["GLUTES"], "COMPOUND", [[]], "BW", 0, "B", None),
    ("db_lunge", "Dumbbell_Lunges", "Dumbbell lunge", "LUNGE", ["QUADS"], ["GLUTES"], "COMPOUND", [["dumbbells"]], "DB", 0.10, "B", None),
    ("split_squat", "Split_Squat_with_Dumbbells", "Dumbbell split squat", "LUNGE", ["QUADS"], ["GLUTES"], "COMPOUND", [["dumbbells"]], "DB", 0.10, "B", None),
    ("walking_lunge", "Bodyweight_Walking_Lunge", "Walking lunge", "LUNGE", ["QUADS"], ["GLUTES"], "COMPOUND", [[]], "BW", 0, "B", None),
    ("leg_ext", "Leg_Extensions", "Leg extension", "QUAD_ISO", ["QUADS"], [], "ISOLATION", [["leg_extension"]], "MC", 0.30, "B", None),
    # Hamstrings & glutes
    ("rdl", "Romanian_Deadlift", "Romanian deadlift", "HINGE", ["HAMSTRINGS"], ["GLUTES", "BACK"], "COMPOUND", [["barbell"]], "BB", 0.50, "B", None),
    ("db_rdl", "Stiff-Legged_Dumbbell_Deadlift", "Dumbbell Romanian deadlift", "HINGE", ["HAMSTRINGS"], ["GLUTES", "BACK"], "COMPOUND", [["dumbbells"]], "DB", 0.16, "B", None),
    ("deadlift", "Barbell_Deadlift", "Conventional deadlift", "HINGE", ["HAMSTRINGS", "GLUTES"], ["BACK", "QUADS"], "COMPOUND", [["barbell"]], "BB", 0.75, "I", None),
    ("kb_swing", "One-Arm_Kettlebell_Swings", "Kettlebell swing", "HINGE", ["GLUTES"], ["HAMSTRINGS", "CORE"], "COMPOUND", [["kettlebells"]], "KB", 0.18, "I", None),
    ("lying_curl", "Lying_Leg_Curls", "Lying leg curl", "HAM_ISO", ["HAMSTRINGS"], [], "ISOLATION", [["leg_curl"]], "MC", 0.20, "B", None),
    ("seated_curl", "Seated_Leg_Curl", "Seated leg curl", "HAM_ISO", ["HAMSTRINGS"], [], "ISOLATION", [["leg_curl"]], "MC", 0.25, "B", None),
    ("hip_thrust", "Barbell_Hip_Thrust", "Barbell hip thrust", "GLUTE", ["GLUTES"], ["HAMSTRINGS"], "COMPOUND", [["barbell", "bench"]], "BB", 0.60, "B", None),
    ("glute_bridge", "Butt_Lift_Bridge", "Glute bridge", "GLUTE", ["GLUTES"], ["HAMSTRINGS"], "ISOLATION", [[]], "BW", 0, "B", None),
    ("abductor", "Thigh_Abductor", "Hip abduction machine", "GLUTE", ["GLUTES"], [], "ISOLATION", [["abductor"]], "MC", 0.35, "B", None),
    # Calves
    ("standing_calf", "Standing_Calf_Raises", "Standing calf raise", "CALVES", ["CALVES"], [], "ISOLATION", [["calf_machine"]], "MC", 0.60, "B", None),
    ("seated_calf", "Seated_Calf_Raise", "Seated calf raise", "CALVES", ["CALVES"], [], "ISOLATION", [["calf_machine"]], "MC", 0.30, "B", None),
    ("lp_calf", "Calf_Press_On_The_Leg_Press_Machine", "Leg press calf raise", "CALVES", ["CALVES"], [], "ISOLATION", [["leg_press"]], "MC", 0.80, "B", None),
    ("db_calf", "Standing_Dumbbell_Calf_Raise", "Dumbbell calf raise", "CALVES", ["CALVES"], [], "ISOLATION", [["dumbbells"]], "DB", 0.15, "B", None),
    # Core
    ("plank", "Plank", "Front plank", "CORE", ["CORE"], [], "ISOLATION", [[]], "TIME", 0, "B", None),
    ("dead_bug", "Dead_Bug", "Dead bug", "CORE", ["CORE"], [], "ISOLATION", [[]], "BW", 0, "B", None),
    ("cable_crunch", "Cable_Crunch", "Kneeling cable crunch", "CORE", ["CORE"], [], "ISOLATION", [["cable"]], "CB", 0.30, "B", None),
    ("hanging_raise", "Hanging_Leg_Raise", "Hanging leg raise", "CORE", ["CORE"], [], "ISOLATION", [["pullup_bar"]], "BW", 0, "I", None),
    ("ab_wheel", "Ab_Roller", "Ab wheel rollout", "CORE", ["CORE"], [], "ISOLATION", [["ab_wheel"]], "BW", 0, "I", None),
    ("mb_twist", "Medicine_Ball_Full_Twist", "Medicine ball twist", "CORE", ["CORE"], [], "ISOLATION", [["medicine_ball"]], "BW", 0, "B", None),
    # Cardio
    ("incline_walk", "Walking_Treadmill", "Incline treadmill walk", "CARDIO", ["CARDIO"], [], "CARDIO", [["treadmill"]], "CARDIO", 0, "B", "LOW"),
    ("treadmill_run", "Jogging_Treadmill", "Treadmill run", "CARDIO", ["CARDIO"], [], "CARDIO", [["treadmill"]], "CARDIO", 0, "B", "HIGH"),
    ("bike", "Bicycling_Stationary", "Stationary bike", "CARDIO", ["CARDIO"], [], "CARDIO", [["bike"]], "CARDIO", 0, "B", "LOW"),
    ("elliptical", "Elliptical_Trainer", "Elliptical", "CARDIO", ["CARDIO"], [], "CARDIO", [["elliptical"]], "CARDIO", 0, "B", "LOW"),
    ("rower", "Rowing_Stationary", "Rowing machine", "CARDIO", ["CARDIO"], [], "CARDIO", [["rower"]], "CARDIO", 0, "B", "LOW"),
    ("stair", "Stairmaster", "Stair climber", "CARDIO", ["CARDIO"], [], "CARDIO", [["stair"]], "CARDIO", 0, "B", "LOW"),
    ("jumping_jacks", "Jumping_Jacks", "Jumping jack circuit", "CARDIO", ["CARDIO"], [], "CARDIO", [[]], "CARDIO", 0, "B", "HIGH"),
    ("mountain_climbers", "Mountain_Climbers", "Mountain climbers", "CARDIO", ["CARDIO"], ["CORE"], "CARDIO", [[]], "CARDIO", 0, "B", "HIGH"),
    ("step_up", "Step-up_with_Knee_Raise", "Step-up march", "CARDIO", ["CARDIO"], ["GLUTES"], "CARDIO", [["bench"]], "CARDIO", 0, "B", "LOW"),
]

OVERRIDES = {
    "back_squat": (["Bar sits on the upper traps, hands just outside shoulders",
                    "Big breath and brace before each rep",
                    "Knees out in line with toes; hips and chest rise together"], None),
    "deadlift": (["Bar over mid-foot, shins touch the bar",
                  "Pull the slack out of the bar before it leaves the floor",
                  "Push the floor away; lock out with glutes, not your lower back"],
                 ["Bar drifting away from the legs", "Hips shooting up first", "Rounding the back"]),
    "pullup": (["Start from a dead hang with shoulders engaged",
                "Pull your chest to the bar", "Lower all the way under control"],
               ["Kipping or swinging", "Chin poking forward to 'finish' the rep"]),
    "kb_swing": (["It's a hip snap, not a squat or a front raise",
                  "Bell floats to chest height from hip power",
                  "Stand tall and squeeze glutes at the top"],
                 ["Lifting the bell with the arms", "Squatting the swing", "Hyperextending at the top"]),
    "plank": (["Elbows under shoulders, body one straight line",
               "Squeeze glutes and quads", "Breathe slowly through the brace"], None),
    "leg_press": (["Feet shoulder-width, middle of the platform",
                   "Lower until hips start to tuck, no further",
                   "Press through the whole foot; don't lock knees hard"],
                  ["Lower back lifting off the pad", "Knees caving in", "Slamming into locked knees"]),
}


def fetch(url):
    with urllib.request.urlopen(url, timeout=30) as r:
        return r.read()


def save_jpg(raw, path, width):
    img = Image.open(io.BytesIO(raw)).convert("RGB")
    if img.width > width:
        img = img.resize((width, round(img.height * width / img.width)), Image.LANCZOS)
    img.save(path, "JPEG", quality=78, optimize=True, progressive=True)


def main():
    data = {x["id"]: x for x in json.loads(fetch(DATA_URL))}
    EX_DIR.mkdir(parents=True, exist_ok=True)
    EQ_DIR.mkdir(parents=True, exist_ok=True)

    exercises = []
    for (eid, src, name, pattern, primary, secondary, mech, requires, load, ratio, level, impact) in EX:
        s = data[src]
        imgs = []
        for i, rel in enumerate(s["images"][:2]):
            out = EX_DIR / f"{eid}-{i}.jpg"
            if not out.exists():
                save_jpg(fetch(IMG_URL.format(rel)), out, 560)
            imgs.append(f"/media/ex/{eid}-{i}.jpg")
        cues, mistakes = PATTERN_TIPS[pattern]
        o_cues, o_mistakes = OVERRIDES.get(eid, (None, None))
        steps = [t.strip() for t in s["instructions"] if t.strip()][:5]
        exercises.append({
            "id": eid, "name": name, "pattern": pattern,
            "primary": primary, "secondary": secondary, "mechanic": mech,
            "requires": requires, "load": load, "ratio": ratio,
            "level": "INTERMEDIATE" if level == "I" else "BEGINNER",
            "impact": impact, "steps": steps,
            "cues": o_cues or cues, "mistakes": o_mistakes or mistakes,
            "images": imgs,
            "source": f"free-exercise-db/{src}",
        })
        print("ex", eid)

    equipment = []
    for (qid, name, cat, src) in EQUIPMENT:
        out = EQ_DIR / f"{qid}.jpg"
        if not out.exists():
            rel = data[src]["images"][0]
            save_jpg(fetch(IMG_URL.format(rel)), out, 420)
        equipment.append({"id": qid, "name": name, "category": cat, "image": f"/media/eq/{qid}.jpg"})
        print("eq", qid)

    (RES / "catalog").mkdir(parents=True, exist_ok=True)
    (RES / "catalog/exercises.json").write_text(json.dumps(exercises, indent=1, ensure_ascii=False))
    (RES / "catalog/equipment.json").write_text(json.dumps(equipment, indent=1, ensure_ascii=False))
    print(f"done: {len(exercises)} exercises, {len(equipment)} equipment")


if __name__ == "__main__":
    main()
