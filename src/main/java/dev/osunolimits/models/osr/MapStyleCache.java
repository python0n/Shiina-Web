package dev.osunolimits.modules.osr;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.osunolimits.common.Database;
import dev.osunolimits.common.MySQL;

/**
 * Styles of osu! maps (stream, burst, jump, tech) kept in sh_map_style. A map that is not there yet
 * is worked out in the background: from the .osu file bancho already has, otherwise downloaded once
 * from osu.ppy.sh (one map at a time, at most one download a second, the file is not kept).
 */
public final class MapStyleCache {

    private static final Logger log = LoggerFactory.getLogger(MapStyleCache.class);
    private static final int MAX_QUEUED = 30;
    private static final long MAX_OSU_BYTES = 4L * 1024 * 1024;
    private static final Path TMP = Path.of("data", "map-style");
    private static final Set<Integer> QUEUED = ConcurrentHashMap.newKeySet();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "map-style");
        t.setDaemon(true);
        return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private MapStyleCache() {}

    /** map id -> style for the maps whose style is known already */
    public static Map<Integer, String> known(MySQL mysql, Collection<Integer> ids) {
        Map<Integer, String> out = new HashMap<>();
        if (ids.isEmpty()) return out;
        String in = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        try {
            ResultSet rs = mysql.Query("SELECT map_id, style FROM sh_map_style WHERE map_id IN (" + in + ")");
            while (rs != null && rs.next()) out.put(rs.getInt("map_id"), rs.getString("style"));
        } catch (Exception e) {
            log.warn("Could not read map styles: {}", e.getMessage());
        }
        return out;
    }

    /** Works out the style of the map in the background, unless it is queued already or the queue is full. */
    public static void request(int mapId) {
        if (QUEUED.size() >= MAX_QUEUED || !QUEUED.add(mapId)) return;
        WORKER.submit(() -> {
            try {
                compute(mapId);
            } catch (Exception e) {
                log.debug("Map style of {} failed: {}", mapId, e.getMessage());
            } finally {
                QUEUED.remove(mapId);
            }
        });
    }

    private static void compute(int mapId) throws Exception {
        Path local = Path.of(dev.osunolimits.utils.BanchoData.beatmaps() + mapId + ".osu");
        Path file = local;
        boolean downloaded = false;
        if (!Files.isReadable(local)) {
            Files.createDirectories(TMP);
            file = TMP.resolve(mapId + ".osu");
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://osu.ppy.sh/osu/" + mapId))
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "taksiegra-shiina (map style)")
                    .GET().build();
            HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (res.statusCode() != 200 || res.body().length == 0 || res.body().length > MAX_OSU_BYTES) {
                Thread.sleep(1000);
                return;
            }
            Files.write(file, res.body());
            downloaded = true;
        }
        try {
            var osu = OsuFileParser.parse(file.toString());
            if (osu.getMode() != 0) return;
            MapStyle.Style s = MapStyle.of(osu);
            try (MySQL mysql = Database.getConnection()) {
                mysql.Exec("REPLACE INTO sh_map_style (map_id, style, stream, burst, jump) VALUES (?, ?, ?, ?, ?)",
                        mapId, s.name(), s.stream(), s.burst(), s.jump());
            }
        } finally {
            if (downloaded) {
                Files.deleteIfExists(file);
                Thread.sleep(1000); // be gentle with osu.ppy.sh
            }
        }
    }
}
