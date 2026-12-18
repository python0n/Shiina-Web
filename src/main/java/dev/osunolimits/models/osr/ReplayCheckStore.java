package dev.osunolimits.modules.osr;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.osunolimits.common.APIRequest;
import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;

/**
 * Replays the staff upload in /ap/replaycheck to look at them with the analyzer: replays from
 * outside the server (other servers, official bancho, sent on Discord). They are kept for
 * KEEP_DAYS days in data/replay-checks, never go into scores, and the .osu files they need are
 * kept next to them by md5, so bancho's own folder is only read.
 */
public final class ReplayCheckStore {

    private static final Logger log = LoggerFactory.getLogger(ReplayCheckStore.class);

    public static final int KEEP_DAYS = 30;
    public static final long MAX_SIZE = 10L * 1024 * 1024;
    private static final int MAX_OSU_BYTES = 8 * 1024 * 1024;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private ReplayCheckStore() {}

    public static Path dir() {
        return Path.of("data", "replay-checks");
    }

    public static Path osr(int id) {
        return dir().resolve(id + ".osr");
    }

    private static Path osuCache(String md5) {
        return dir().resolve("osu").resolve(md5 + ".osu");
    }

    /** What the server knows about a map. */
    public record MapInfo(int id, int setId, String artist, String title, String version, float diff) {
        public String name() {
            return artist + " - " + title + " [" + version + "]";
        }
    }

    public static boolean isMd5(String s) {
        return s != null && s.matches("[0-9a-f]{32}");
    }

    /**
     * The map of the md5: from the server's maps table, else from bancho, which asks the osu! API
     * (and adds the map to the server the same way opening it would). null when nobody knows it.
     */
    public static MapInfo findMap(MySQL mysql, String md5) {
        if (!isMd5(md5)) return null;
        try {
            ResultSet rs = mysql.Query("SELECT id, set_id, artist, title, version, diff FROM maps WHERE md5 = ?", md5);
            if (rs != null && rs.next()) {
                return new MapInfo(rs.getInt("id"), rs.getInt("set_id"), rs.getString("artist"),
                        rs.getString("title"), rs.getString("version"), rs.getFloat("diff"));
            }
        } catch (Exception e) {
            log.warn("Map lookup failed for {}: {}", md5, e.getMessage());
        }
        try (okhttp3.Response res = App.sharedClient.newCall(APIRequest.build("/v1/get_map_info?md5=" + md5)).execute()) {
            if (res.code() != 200 || res.body() == null) return null;
            JsonObject root = JsonParser.parseString(res.body().string()).getAsJsonObject();
            if (!root.has("map")) return null;
            JsonObject m = root.getAsJsonObject("map");
            return new MapInfo(m.get("id").getAsInt(), m.get("set_id").getAsInt(), m.get("artist").getAsString(),
                    m.get("title").getAsString(), m.get("version").getAsString(),
                    m.has("diff") ? m.get("diff").getAsFloat() : 0f);
        } catch (Exception e) {
            log.warn("bancho map lookup failed for {}: {}", md5, e.getMessage());
            return null;
        }
    }

    /**
     * The .osu file of exactly this version of the map: bancho's copy when its md5 matches, else the
     * kept download, else a download from osu.ppy.sh (kept only when its md5 matches, so a map
     * that was updated since the replay is not analyzed against the wrong notes). null if not to be had.
     */
    public static Path osuFile(MapInfo map, String md5) {
        try {
            Path bancho = Path.of(dev.osunolimits.utils.BanchoData.beatmaps() + map.id() + ".osu");
            if (Files.isReadable(bancho) && md5.equals(md5(Files.readAllBytes(bancho)))) return bancho;
            Path cached = osuCache(md5);
            if (Files.isReadable(cached)) return cached;
            if (map.id() <= 0 || map.setId() >= 1073741824) return null; // maps uploaded to this server only
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://osu.ppy.sh/osu/" + map.id()))
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "taksiegra-shiina (replay check)")
                    .GET().build();
            HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
            byte[] body = res.body();
            if (res.statusCode() != 200 || body.length == 0 || body.length > MAX_OSU_BYTES) return null;
            if (!md5.equals(md5(body))) return null;
            Files.createDirectories(cached.getParent());
            Files.write(cached, body);
            return cached;
        } catch (Exception e) {
            log.warn(".osu download failed for {}: {}", map.id(), e.getMessage());
            return null;
        }
    }

    /** Deletes the kept .osu files no upload uses any more. */
    public static void dropUnusedOsu(java.util.Set<String> usedMd5) {
        Path osuDir = dir().resolve("osu");
        if (!Files.isDirectory(osuDir)) return;
        try (var files = Files.list(osuDir)) {
            files.forEach(f -> {
                String name = f.getFileName().toString();
                if (name.endsWith(".osu") && !usedMd5.contains(name.substring(0, name.length() - 4))) {
                    try { Files.deleteIfExists(f); } catch (Exception ignored) { }
                }
            });
        } catch (Exception e) {
            log.warn("Cleaning kept .osu files failed: {}", e.getMessage());
        }
    }

    public static String md5(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(data));
    }
}
