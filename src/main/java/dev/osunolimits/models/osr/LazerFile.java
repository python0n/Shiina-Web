package dev.osunolimits.modules.osr;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.osr.OsrParser.OsrData;
import dev.osunolimits.utils.osu.LazerMods;

/** What a .osr file written by lazer says about itself, for replays sent in as files. */
public final class LazerFile {

    /** mods of TSG!cheat; a play with any of them belongs to the cheat rankings */
    private static final List<String> CHEATS = List.of("AA", "RXC", "TW", "HDR", "FLR", "ARC", "SSC", "ADC", "CAS", "CGD");

    private LazerFile() {}

    public static boolean is(OsrData osr) {
        return osr.getGameVersion() >= AnticheatChecks.LAZER_VERSION;
    }

    private static List<JsonObject> mods(OsrData osr) {
        if (osr.getLazer() == null || !osr.getLazer().has("mods") || !osr.getLazer().get("mods").isJsonArray()) return List.of();
        return osr.getLazer().getAsJsonArray("mods").asList().stream().filter(JsonElement::isJsonObject)
                .map(JsonElement::getAsJsonObject).filter(m -> m.has("acronym")).toList();
    }

    private static boolean has(OsrData osr, String acronym) {
        return mods(osr).stream().anyMatch(m -> acronym.equals(m.get("acronym").getAsString()));
    }

    /** With the settings that matter ("DT 1.25x", "AA V2"); empty for stable. */
    public static List<String> labels(OsrData osr) {
        return osr.getLazer() == null || !osr.getLazer().has("mods") ? List.of() : LazerMods.labels(osr.getLazer().get("mods").toString());
    }

    public static boolean cheat(OsrData osr) {
        return mods(osr).stream().anyMatch(m -> CHEATS.contains(m.get("acronym").getAsString()));
    }

    /** Speed set by the player for DT, NC, HT or DC, null for the usual one. */
    public static Double speed(OsrData osr) {
        for (JsonObject m : mods(osr)) {
            if (!m.get("acronym").getAsString().matches("DT|NC|HT|DC") || !m.has("settings")) continue;
            JsonObject settings = m.getAsJsonObject("settings");
            if (settings.has("speed_change")) return Math.max(0.5, Math.min(2, settings.get("speed_change").getAsDouble()));
        }
        return null;
    }

    /** For the checks: null for stable; nothing is known about the pace or the build of the game. */
    public static LazerInfo info(OsrData osr) {
        if (!is(osr)) return null;
        return osr.getLazer() == null ? LazerInfo.FILE : new LazerInfo(null, null, has(osr, "CL"), true);
    }

    /** "TSG Lazer 2026.1224.15", "osu!lazer 2026.1204.0" or "osu! stable 20260718". */
    public static String client(OsrData osr) {
        if (!is(osr)) return "osu! stable " + osr.getGameVersion();
        JsonObject lazer = osr.getLazer();
        String version = lazer == null || !lazer.has("client_version") ? "" : lazer.get("client_version").getAsString();
        if (version.equals("tsg")) return "TSG Lazer"; // downloaded from this server
        return ((ours(version) || cheat(osr)) ? "TSG Lazer " : "osu!lazer ") + version;
    }

    private static boolean ours(String version) {
        String file = App.env == null ? null : App.env.get("LAZER_CLIENTS");
        if (file == null || file.isBlank() || version.isBlank()) return false;
        try {
            return Files.readAllLines(Path.of(file)).stream().anyMatch(line -> line.startsWith(version + " "));
        } catch (Exception e) {
            return false;
        }
    }
}
