package dev.osunolimits.modules.push;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.osunolimits.main.App;
import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Sends signals to phones with the app through Firebase Cloud Messaging (HTTP v1).
 * A signal only says where to look ("site", "chat", "status"), the app fetches the
 * text from this website by itself, so nothing written by players goes to Google.
 */
public final class FirebaseSender {

    public enum Result { SENT, GONE, FAILED }

    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final String project;
    private final String email;
    private final PrivateKey key;
    private String access;
    private long accessUntil;

    FirebaseSender(String serviceAccountJson) throws GeneralSecurityException {
        JsonObject account = JsonParser.parseString(serviceAccountJson).getAsJsonObject();
        project = account.get("project_id").getAsString();
        email = account.get("client_email").getAsString();
        String pem = account.get("private_key").getAsString().replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
    }

    /** The sender from the key file in the settings, or null when there is none and phones get nothing. */
    public static FirebaseSender fromFile(String file) {
        if (file == null || file.isBlank()) return null;
        try {
            return new FirebaseSender(Files.readString(Path.of(file)));
        } catch (Exception e) {
            App.log.warn("Push to phones is off, the Firebase key could not be read: " + e.getClass().getSimpleName());
            return null;
        }
    }

    /** The signed request for an access token (RFC 7523), valid for an hour. */
    String assertion(long now) throws GeneralSecurityException {
        JsonObject claims = new JsonObject();
        claims.addProperty("iss", email);
        claims.addProperty("scope", SCOPE);
        claims.addProperty("aud", TOKEN_URL);
        claims.addProperty("iat", now);
        claims.addProperty("exp", now + 3600);
        String unsigned = encode("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8)) + "."
                + encode(claims.toString().getBytes(StandardCharsets.UTF_8));
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(key);
        signature.update(unsigned.getBytes(StandardCharsets.US_ASCII));
        return unsigned + "." + encode(signature.sign());
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private synchronized String access() throws IOException, GeneralSecurityException {
        long now = System.currentTimeMillis() / 1000;
        if (access == null || now > accessUntil - 300) {
            RequestBody form = new FormBody.Builder().add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer")
                    .add("assertion", assertion(now)).build();
            try (Response response = App.sharedClient.newCall(new Request.Builder().url(TOKEN_URL).post(form).build()).execute()) {
                if (!response.isSuccessful()) throw new IOException("Google refused the key, HTTP " + response.code());
                JsonObject answer = JsonParser.parseString(response.body().string()).getAsJsonObject();
                access = answer.get("access_token").getAsString();
                accessUntil = now + answer.get("expires_in").getAsLong();
            }
        }
        return access;
    }

    static String message(String token, String kind) {
        JsonObject data = new JsonObject();
        data.addProperty("k", kind);
        JsonObject android = new JsonObject();
        android.addProperty("priority", "HIGH");
        android.addProperty("collapse_key", kind);
        android.addProperty("ttl", "86400s");
        JsonObject message = new JsonObject();
        message.addProperty("token", token);
        message.add("data", data);
        message.add("android", android);
        JsonObject body = new JsonObject();
        body.add("message", message);
        return body.toString();
    }

    public Result send(String token, String kind) {
        try {
            Request request = new Request.Builder().url("https://fcm.googleapis.com/v1/projects/" + project + "/messages:send")
                    .header("Authorization", "Bearer " + access()).post(RequestBody.create(message(token, kind), JSON)).build();
            try (Response response = App.sharedClient.newCall(request).execute()) {
                if (response.isSuccessful()) return Result.SENT;
                String why = response.body().string();
                // the app was removed from that phone, or the token was never real
                if (response.code() == 404 || why.contains("UNREGISTERED") || (response.code() == 400 && why.contains("message.token"))) return Result.GONE;
                App.log.warn("Push to a phone failed, HTTP " + response.code());
            }
        } catch (Exception e) {
            App.log.warn("Push to a phone failed: " + e.getMessage());
        }
        return Result.FAILED;
    }
}
