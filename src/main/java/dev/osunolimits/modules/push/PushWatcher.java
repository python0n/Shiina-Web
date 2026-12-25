package dev.osunolimits.modules.push;

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.osunolimits.common.Database;
import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Looks every few seconds for new notifications and unread private messages, whoever added
 * them (bancho or this website), and at the status page, and tells phones to have a look.
 */
public final class PushWatcher implements Runnable {

    private static final long EVERY_MS = 3000;
    private static final int STATUS_EVERY = 10; // rounds
    private static final int MAX_DEVICES = 5;

    private record Signal(int userId, String kind) {}

    private final FirebaseSender sender;
    private final String statusUrl;
    private long lastNotification = -1;
    private long lastMail = -1;
    private Set<String> down;
    private Set<String> suspected = Set.of();
    private int round;

    private PushWatcher(FirebaseSender sender, String statusUrl) {
        this.sender = sender;
        this.statusUrl = statusUrl;
    }

    public static void start(String keyFile, String statusUrl) {
        FirebaseSender sender = FirebaseSender.fromFile(keyFile);
        if (sender == null) return;
        Thread thread = new Thread(new PushWatcher(sender, statusUrl), "push-watcher");
        thread.setDaemon(true);
        thread.start();
        App.log.info("Push to phones is on");
    }

    @Override
    public void run() {
        while (true) {
            try {
                Thread.sleep(EVERY_MS);
                messages();
                if (statusUrl != null && !statusUrl.isBlank() && ++round % STATUS_EVERY == 0) status();
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                App.log.warn("Push watcher: " + e.getMessage());
            }
        }
    }

    private void messages() throws Exception {
        Set<Signal> signals = new LinkedHashSet<>();
        try (MySQL mysql = Database.getConnection()) {
            if (lastNotification < 0) { // whatever was there before the start is old
                lastNotification = max(mysql, "SELECT COALESCE(MAX(id), 0) FROM notifications");
                lastMail = max(mysql, "SELECT COALESCE(MAX(id), 0) FROM mail");
                return;
            }
            ResultSet rs = mysql.Query("SELECT id, user_id FROM notifications WHERE id > ? ORDER BY id LIMIT 200", lastNotification);
            while (rs != null && rs.next()) {
                lastNotification = rs.getLong("id");
                signals.add(new Signal(rs.getInt("user_id"), "site"));
            }
            rs = mysql.Query("SELECT id, to_id FROM mail WHERE id > ? AND `read` = 0 ORDER BY id LIMIT 200", lastMail);
            while (rs != null && rs.next()) {
                lastMail = rs.getLong("id");
                signals.add(new Signal(rs.getInt("to_id"), "chat"));
            }
            for (Signal signal : signals) {
                send(mysql, devices(mysql, "SELECT token FROM sh_app_devices WHERE user_id = ?", signal.userId()), signal.kind());
            }
        }
    }

    private static long max(MySQL mysql, String sql) throws Exception {
        ResultSet rs = mysql.Query(sql);
        rs.next();
        return rs.getLong(1);
    }

    private static List<String> devices(MySQL mysql, String sql, Object... args) throws Exception {
        List<String> tokens = new ArrayList<>();
        ResultSet rs = mysql.Query(sql, args);
        while (rs != null && rs.next()) tokens.add(rs.getString("token"));
        return tokens;
    }

    private void send(MySQL mysql, List<String> tokens, String kind) {
        for (String token : tokens) {
            if (sender.send(token, kind) == FirebaseSender.Result.GONE) forget(mysql, token);
        }
    }

    /** A service counts as broken (or repaired) when two looks in a row say so, a restart is not an outage. */
    private void status() throws Exception {
        Set<String> now;
        try (Response response = App.sharedClient.newCall(new Request.Builder().url(statusUrl).build()).execute()) {
            if (!response.isSuccessful()) return;
            now = broken(response.body().string());
        }
        if (down == null) down = now;
        boolean sure = now.equals(suspected);
        suspected = now;
        if (!sure || now.equals(down)) return;
        down = now;
        try (MySQL mysql = Database.getConnection()) {
            send(mysql, devices(mysql, "SELECT token FROM sh_app_devices"), "status");
        }
    }

    static Set<String> broken(String statusJson) {
        JsonObject root = JsonParser.parseString(statusJson).getAsJsonObject();
        JsonObject checks = root.getAsJsonObject("checks");
        Set<String> broken = new TreeSet<>();
        for (JsonElement el : root.getAsJsonObject("meta").getAsJsonArray("checks")) {
            String id = el.getAsJsonObject().get("id").getAsString();
            if (checks.has(id) && !checks.getAsJsonObject(id).get("ok").getAsBoolean()) broken.add(id);
        }
        return broken;
    }

    /** Adds a phone of a player; only the newest few are kept. */
    public static void remember(MySQL mysql, int userId, String token) {
        mysql.Exec("INSERT INTO sh_app_devices (token, user_id) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE user_id = VALUES(user_id), seen_at = CURRENT_TIMESTAMP", token, userId);
        mysql.Exec("DELETE FROM sh_app_devices WHERE user_id = ? AND token NOT IN (SELECT token FROM (SELECT token FROM sh_app_devices "
                + "WHERE user_id = ? ORDER BY seen_at DESC LIMIT " + MAX_DEVICES + ") AS newest)", userId, userId);
    }

    public static void forget(MySQL mysql, String token) {
        mysql.Exec("DELETE FROM sh_app_devices WHERE token = ?", token);
    }
}
