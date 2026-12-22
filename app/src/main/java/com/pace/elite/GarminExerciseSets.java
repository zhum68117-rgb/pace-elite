package com.pace.elite;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/** Normalizes Connect exerciseSets responses while keeping old detail readers usable. */
final class GarminExerciseSets {
    private GarminExerciseSets() {}

    static JSONArray parse(Object response) throws JSONException {
        JSONArray rows = response instanceof JSONArray ? (JSONArray) response : null;
        if (response instanceof JSONObject root) {
            for (String field : new String[]{"exerciseSets", "activityExerciseSets", "sets", "exercises", "exerciseSetList"}) {
                rows = root.optJSONArray(field);
                if (rows != null) break;
            }
        }
        JSONArray result = new JSONArray();
        if (rows == null) return result;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            String type = text(row, "setType", "setTypeName").toUpperCase(Locale.ROOT);
            if ("REST".equals(type) || "RECOVERY".equals(type)) continue;
            JSONObject chosen = row.optJSONObject("exercise");
            if (chosen == null || chosen.length() == 0) chosen = bestCandidate(row.optJSONArray("exercises"));
            String name = text(row, "exerciseName");
            if (name.isEmpty() && row.opt("exercise") instanceof String) name = text(row, "exercise");
            if (name.isEmpty()) name = text(chosen, "name", "exerciseName", "displayName");
            if (name.isEmpty()) name = text(row, "name", "displayName");
            String category = text(row, "exerciseCategory", "category");
            if (category.isEmpty()) category = text(chosen, "category", "exerciseCategory");
            String side = text(row, "side", "exerciseSide", "bodySide");
            if (side.isEmpty()) side = text(chosen, "side", "exerciseSide", "bodySide");
            int reps = (int) number(row, "repetitionCount", "reps", "repetitions", "repCount");
            double seconds = number(row, "durationSec", "duration", "time");
            if (seconds == 0) seconds = number(row, "durationMs", "durationMillis") / 1000.0;
            // A recorded active set can have an unknown movement. Keep its reps and time.
            if (category.isEmpty() && name.isEmpty() && reps == 0 && seconds == 0 && type.isEmpty()) continue;
            double kg = weightKg(row);
            result.put(new JSONObject()
                    .put("index", result.length() + 1)
                    .put("name", name.isEmpty() ? category : name)
                    .put("category", category)
                    .put("side", side)
                    .put("reps", reps)
                    .put("weightKg", kg)
                    .put("weight", kg)
                    .put("durationSec", seconds)
                    .put("setType", type));
        }
        return result;
    }

    private static JSONObject bestCandidate(JSONArray candidates) {
        if (candidates == null) return null;
        double high = -1;
        JSONObject best = null;
        boolean tied = false;
        for (int i = 0; i < candidates.length(); i++) {
            JSONObject candidate = candidates.optJSONObject(i);
            if (candidate == null) continue;
            double p = candidate.optDouble("probability", Double.NaN);
            if (Double.isNaN(p) && candidates.length() == 1 && candidate.isNull("probability")) return candidate;
            if (!Double.isFinite(p) || p <= 0) continue;
            if (p > high) {
                best = candidate;
                high = p;
                tied = false;
            } else if (p == high) {
                tied = true;
            }
        }
        // Do not substitute a low-probability guess for an UNKNOWN winner.
        return tied ? null : best;
    }

    static double weightKg(JSONObject row) {
        if (!row.isNull("weightKg")) return number(row, "weightKg");
        if (!row.isNull("weightGrams")) return number(row, "weightGrams") / 1000.0;
        double weight = number(row, "weight", "weightValue");
        // Connect exerciseSets.weight is in grams. Version 3.6.0 cache rows copied it as-is.
        return switch (text(row, "weightUnit", "unitKey").toLowerCase(Locale.ROOT)) {
            case "kg", "kilogram", "kilograms" -> weight;
            case "lbs", "lb", "pound", "pounds" -> weight * 0.45359237;
            case "g", "gram", "grams" -> weight / 1000.0;
            case "" -> row.isNull("weight") ? weight : weight / 1000.0;
            default -> 0;
        };
    }

    private static double number(JSONObject obj, String... keys) {
        for (String key : keys) {
            double value = obj.optDouble(key, Double.NaN);
            if (Double.isFinite(value) && value >= 0) return value;
        }
        return 0;
    }

    private static String text(JSONObject obj, String... keys) {
        if (obj == null) return "";
        for (String key : keys) {
            Object value = obj.opt(key);
            if (value instanceof JSONObject nested) {
                value = text(nested, "key", "typeKey", "unitKey", "name", "displayName");
            }
            if (!(value instanceof String)) continue;
            String s = ((String) value).trim();
            if (!s.isEmpty() && !"null".equalsIgnoreCase(s) && !"unknown".equalsIgnoreCase(s)) return s;
        }
        return "";
    }
}
