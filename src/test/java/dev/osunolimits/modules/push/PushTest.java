package dev.osunolimits.modules.push;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class PushTest {

    @Test
    void signsTheRequestForGoogle() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keys = generator.generateKeyPair();
        JsonObject account = new JsonObject();
        account.addProperty("project_id", "demo");
        account.addProperty("client_email", "push@demo.example");
        account.addProperty("private_key", "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(keys.getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----\n");

        String[] parts = new FirebaseSender(account.toString()).assertion(1000).split("\\.");
        assertEquals(3, parts.length);
        JsonObject claims = JsonParser.parseString(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("push@demo.example", claims.get("iss").getAsString());
        assertEquals(4600, claims.get("exp").getAsLong());
        Signature check = Signature.getInstance("SHA256withRSA");
        check.initVerify(keys.getPublic());
        check.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(check.verify(Base64.getUrlDecoder().decode(parts[2])));
    }

    @Test
    void isOffWithoutAKey() {
        assertNull(FirebaseSender.fromFile(null));
        assertNull(FirebaseSender.fromFile(""));
    }

    @Test
    void theSignalHasNoText() {
        JsonObject message = JsonParser.parseString(FirebaseSender.message("abc", "chat")).getAsJsonObject().getAsJsonObject("message");
        assertEquals("abc", message.get("token").getAsString());
        assertEquals("{\"k\":\"chat\"}", message.getAsJsonObject("data").toString());
        assertTrue(!message.has("notification"));
    }

    @Test
    void readsBrokenServices() {
        String json = "{\"meta\":{\"checks\":[{\"id\":\"bancho\"},{\"id\":\"search\"},{\"id\":\"new\"}]},"
                + "\"checks\":{\"bancho\":{\"ok\":true},\"search\":{\"ok\":false},\"hidden\":{\"ok\":false}}}";
        assertEquals(Set.of("search"), PushWatcher.broken(json));
    }
}
