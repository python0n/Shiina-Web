package dev.osunolimits.utils.osu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Mods of a score as lazer sent them (column data of lazer_scores), short enough for a list. */
public final class LazerMods {

    private LazerMods() {}

    /** mods: the "mods" array, or null for a score from stable. */
    public static List<String> labels(String mods) {
        List<String> out = new ArrayList<>();
        if (mods == null || mods.isBlank()) return out;
        try {
            for (JsonElement element : JsonParser.parseString(mods).getAsJsonArray()) {
                JsonObject mod = element.getAsJsonObject();
                JsonObject settings = mod.has("settings") && mod.get("settings").isJsonObject()
                        ? mod.getAsJsonObject("settings") : new JsonObject();
                out.add(label(mod.get("acronym").getAsString(), settings));
            }
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
        return out;
    }

    private static String label(String acronym, JsonObject settings) {
        switch (acronym) {
            case "AA":
                return "AA " + switch (text(settings, "assist_type", "2")) {
                    case "0", "Correction" -> "Correction";
                    case "1", "V1" -> "V1";
                    case "3", "V3" -> "V3";
                    default -> "V2";
                };
            case "TW":
                return "TW " + number(settings, "speed_change", 1) + "x";
            case "ARC":
                return "AR " + number(settings, "approach_rate", 9);
            default:
                return settings.has("speed_change") ? acronym + " " + number(settings, "speed_change", 1) + "x" : acronym;
        }
    }

    private static String text(JsonObject settings, String name, String standard) {
        return settings.has(name) ? settings.get(name).getAsString() : standard;
    }

    /** 1.25 -> 1.25, 1.5 -> 1.5, 9.0 -> 9 */
    private static String number(JsonObject settings, String name, double standard) {
        double value = settings.has(name) ? settings.get(name).getAsDouble() : standard;
        return String.format(Locale.ROOT, "%.2f", value).replaceAll("\\.?0+$", "");
    }
}
