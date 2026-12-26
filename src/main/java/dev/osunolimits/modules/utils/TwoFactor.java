package dev.osunolimits.modules.utils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.google.gson.Gson;

import dev.osunolimits.common.Database;
import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;
import dev.osunolimits.models.UserInfoObject;
import dev.osunolimits.utils.Auth;
import dev.osunolimits.utils.osu.PermissionHelper.Privileges;
import spark.Request;
import spark.Response;

/**
 * A code from a phone before the admin panel opens. Moderators, administrators and developers
 * have to use it, nominators can. Works only with TWO_FACTOR_KEY in .env, which also encrypts
 * the secrets, so a copy of the database alone does not give the codes away.
 */
public final class TwoFactor {

    /** One code opens the panel in this browser for so long. */
    private static final int PASS_SECONDS = 12 * 60 * 60;
    private static final int SETUP_SECONDS = 15 * 60;
    private static final int RECOVERY_CODES = 8;
    private static final int MAX_FAILS = 5;
    private static final long FAIL_WINDOW_MS = 15 * 60 * 1000L;

    private static final int REQUIRED = Privileges.STAFF.getValue();
    private static final int ALLOWED = REQUIRED | Privileges.NOMINATOR.getValue();

    private static final Gson GSON = new Gson();
    private static final Map<Integer, Deque<Long>> FAILS = new ConcurrentHashMap<>();

    /** What is kept about somebody who has it on. */
    public record Enrolled(String secret, long lastStep, List<String> recovery) {
    }

    private TwoFactor() {
    }

    // --- who and when ---------------------------------------------------------

    public static boolean on() {
        String key = App.env.get("TWO_FACTOR_KEY");
        return key != null && !key.isBlank();
    }

    public static boolean required(int priv) {
        return (priv & REQUIRED) != 0;
    }

    public static boolean allowed(int priv) {
        return (priv & ALLOWED) != 0;
    }

    /** Stands before everything in the panel. People without rights there are sent away by the pages. */
    public static void guard(Request req, Response res) throws Exception {
        String token = req.cookie("shiina");
        if (!on() || token == null) {
            return;
        }
        Auth.SessionUser user = GSON.fromJson(App.appCache.get("shiina:auth:" + token), Auth.SessionUser.class);
        if (user == null || passed(token, user.id)) {
            return;
        }
        UserInfoObject info = GSON.fromJson(App.appCache.get("shiina:user:" + user.id), UserInfoObject.class);
        if (info == null || !allowed(info.priv)) {
            return;
        }
        if (!required(info.priv)) {
            try (MySQL mysql = Database.getConnection()) {
                if (find(mysql, user.id) == null) {
                    return;
                }
            }
        }
        if (!"GET".equals(req.requestMethod())) {
            spark.Spark.halt(403, "Open /2fa and type the code from your phone first");
        }
        String query = req.queryString();
        String path = req.pathInfo() + (query == null ? "" : "?" + query);
        res.redirect("/2fa?path=" + URLEncoder.encode(path, StandardCharsets.UTF_8));
        spark.Spark.halt();
    }

    /** Only pages of the panel, so the form cannot send anybody elsewhere. */
    public static String safePath(String path) {
        return path != null && path.matches("/ap/[A-Za-z0-9/_\\-?=&%.+]*") ? path : "/ap/start";
    }

    private static String passKey(String token) {
        return "shiina:2fa:pass:" + token;
    }

    public static boolean passed(String token, int userId) {
        return token != null && String.valueOf(userId).equals(App.appCache.get(passKey(token)));
    }

    public static void pass(String token, int userId) {
        App.appCache.set(passKey(token), String.valueOf(userId), PASS_SECONDS);
    }

    // --- guessing ---------------------------------------------------------------

    public static boolean blocked(int userId) {
        Deque<Long> times = FAILS.get(userId);
        if (times == null) {
            return false;
        }
        synchronized (times) {
            long from = System.currentTimeMillis() - FAIL_WINDOW_MS;
            while (!times.isEmpty() && times.peekFirst() < from) {
                times.pollFirst();
            }
            return times.size() >= MAX_FAILS;
        }
    }

    /** Counts a wrong code or password. True when it was the last one allowed. */
    public static boolean fail(int userId) {
        Deque<Long> times = FAILS.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (times) {
            times.addLast(System.currentTimeMillis());
            return times.size() == MAX_FAILS;
        }
    }

    // --- turning on and off ---------------------------------------------------------

    /** The secret shown on the setup page; the same one until it is used or gets old. */
    public static String setupSecret(int userId) {
        String key = "shiina:2fa:setup:" + userId;
        String secret = App.appCache.get(key);
        if (secret == null) {
            secret = Totp.random(32);
            App.appCache.set(key, secret, SETUP_SECONDS);
        }
        return secret;
    }

    public static String otpauth(String issuer, String name, String secret) {
        String who = encode(issuer);
        return "otpauth://totp/" + who + ":" + encode(name) + "?secret=" + secret + "&issuer=" + who;
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Saves the secret from the setup page. Returns the recovery codes, or null when the code is wrong. */
    public static List<String> enroll(MySQL mysql, int userId, String code) {
        String secret = setupSecret(userId);
        long step = Totp.check(secret, digits(code), 0, System.currentTimeMillis());
        if (step < 0) {
            return null;
        }
        List<String> codes = new ArrayList<>();
        List<String> hashes = new ArrayList<>();
        for (int i = 0; i < RECOVERY_CODES; i++) {
            String made = Totp.random(12);
            codes.add(made.substring(0, 4) + "-" + made.substring(4, 8) + "-" + made.substring(8));
            hashes.add(hash(userId, made));
        }
        // never over an existing one: a phone is changed by turning it off with a code first
        int saved = mysql.Exec("INSERT IGNORE INTO `sh_two_factor` (`user_id`, `secret`, `last_step`, `recovery`) VALUES (?,?,?,?)",
                userId, encrypt(secret, userId), step, String.join(",", hashes));
        App.appCache.del("shiina:2fa:setup:" + userId);
        return saved == 1 ? codes : null;
    }

    public static Enrolled find(MySQL mysql, int userId) throws SQLException {
        ResultSet rs = mysql.Query("SELECT `secret`, `last_step`, `recovery` FROM `sh_two_factor` WHERE `user_id` = ?", userId);
        if (rs == null) {
            // no answer from the database is not the same as nothing set up
            throw new SQLException("sh_two_factor cannot be read");
        }
        if (!rs.next()) {
            return null;
        }
        String recovery = rs.getString("recovery");
        return new Enrolled(rs.getString("secret"), rs.getLong("last_step"),
                recovery.isEmpty() ? List.of() : Arrays.asList(recovery.split(",")));
    }

    /** A code from the app, or a recovery code. Each works once. */
    public static boolean verify(MySQL mysql, int userId, String typed) throws SQLException {
        Enrolled row = find(mysql, userId);
        if (row == null || typed == null) {
            return false;
        }
        String code = digits(typed);
        if (code.matches("\\d{6}")) {
            long step = Totp.check(decrypt(row.secret(), userId), code, row.lastStep(), System.currentTimeMillis());
            return step > 0 && mysql.Exec("UPDATE `sh_two_factor` SET `last_step` = ? WHERE `user_id` = ? AND `last_step` < ?",
                    step, userId, step) == 1;
        }
        List<String> left = new ArrayList<>(row.recovery());
        if (!left.remove(hash(userId, code.replace("-", "").toUpperCase(Locale.ROOT)))) {
            return false;
        }
        return mysql.Exec("UPDATE `sh_two_factor` SET `recovery` = ? WHERE `user_id` = ? AND `recovery` = ?",
                String.join(",", left), userId, String.join(",", row.recovery())) == 1;
    }

    public static void turnOff(MySQL mysql, int userId) {
        mysql.Exec("DELETE FROM `sh_two_factor` WHERE `user_id` = ?", userId);
        for (Object token : App.appCache.lrange("shiina:user:" + userId + ":tokens", 0, -1)) {
            App.appCache.del(passKey((String) token));
        }
    }

    private static String digits(String code) {
        return code == null ? "" : code.replaceAll("\\s", "");
    }

    // --- keeping secrets ----------------------------------------------------------------

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hash(int userId, String code) {
        return Base64.getEncoder().withoutPadding().encodeToString(sha256(userId + ":" + code));
    }

    private static byte[] cipher(int mode, byte[] nonce, byte[] data, int userId) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(sha256(App.env.get("TWO_FACTOR_KEY")), "AES"), new GCMParameterSpec(128, nonce));
            // tied to the account, so a secret moved to another row does not work there
            cipher.updateAAD(String.valueOf(userId).getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("two-factor secret of user " + userId + " cannot be read, was TWO_FACTOR_KEY changed?", e);
        }
    }

    private static String encrypt(String secret, int userId) {
        byte[] nonce = new byte[12];
        new java.security.SecureRandom().nextBytes(nonce);
        Base64.Encoder base64 = Base64.getEncoder();
        return base64.encodeToString(nonce) + ":"
                + base64.encodeToString(cipher(Cipher.ENCRYPT_MODE, nonce, secret.getBytes(StandardCharsets.UTF_8), userId));
    }

    private static String decrypt(String kept, int userId) {
        String[] parts = kept.split(":");
        Base64.Decoder base64 = Base64.getDecoder();
        return new String(cipher(Cipher.DECRYPT_MODE, base64.decode(parts[0]), base64.decode(parts[1]), userId), StandardCharsets.UTF_8);
    }
}
