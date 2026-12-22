"""Generate an offline SVG lookup from a locally saved Garmin Connect Exercises.json.
Usage: python3 tools/build_muscle_map.py /path/to/Exercises.json YYYY-MM-DD
Review redistribution rights and the SVG mapping before releasing the app.
"""
import json
import re
import sys
from collections import defaultdict
from datetime import date
from pathlib import Path

SOURCE = "https://connect.garmin.com/web-data/exercises/Exercises.json"
SLUGS = {
    "ABS": "abs", "ADDUCTORS": "adductors", "BICEPS": "biceps", "CALVES": "calves",
    "CHEST": "chest", "FOREARM": "forearm", "GLUTES": "gluteal", "HAMSTRINGS": "hamstring",
    "LATS": "upper-back", "LOWER_BACK": "lower-back", "OBLIQUES": "obliques",
    "QUADS": "quadriceps", "SHOULDERS": "deltoids", "TRAPS": "trapezius", "TRICEPS": "triceps",
    # The SVG cannot show the hip flexors. Use the gluteal area for hip abductors.
    "ABDUCTORS": "gluteal", "HIPS": None, "": None,
}


def mapped(movement):
    primary = {SLUGS[m] for m in movement.get("primaryMuscles", [])} - {None}
    secondary = {SLUGS[m] for m in movement.get("secondaryMuscles", [])} - primary - {None}
    return ",".join(sorted(primary)), ",".join(sorted(secondary))


def build(catalog, retrieved):
    lines = [
        "package com.pace.elite", "",
        f"// Derived from {SOURCE} ({retrieved}).",
        "// Regenerate with tools/build_muscle_map.py. Verify redistribution rights before release.",
        "// Only identifiers and projected SVG targets. * indicates a category default.",
        '// @category followed by primary|secondary|space-separated exercise IDs.',
        'internal val garminMuscleData = """',
    ]
    for category, data in sorted(catalog["categories"].items()):
        groups = defaultdict(list)
        if mapped(data)[0]:
            groups[mapped(data)].append("*")
        for name, item in sorted(data["exercises"].items()):
            if not re.fullmatch(r"[A-Z0-9_]+", name) or not re.fullmatch(r"[A-Z0-9_]+", category):
                raise ValueError(f"Unexpected identifier: {category}/{name}")
            groups[mapped(item)].append(name)
        lines.append("@" + category)
        for (primary, secondary), names in groups.items():
            lines.append("|".join([primary, secondary, " ".join(names)]))
    lines.append('"""')
    output = "\n".join(lines) + "\n"
    if len(output.encode()) >= 65535:
        raise ValueError("Split the Kotlin string to stay under the JVM constant limit")
    return output


if __name__ == "__main__":
    path = Path(__file__).resolve().parents[1] / "app/src/main/java/com/pace/elite/GarminMuscleData.kt"
    path.write_text(build(json.loads(Path(sys.argv[1]).read_text()), date.fromisoformat(sys.argv[2])))
