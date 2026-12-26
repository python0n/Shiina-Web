package dev.osunolimits.routes.videos;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;

class PreviewTest {
    private static String preview(String info) {
        return Videos.preview(Videos.forPage(JsonParser.parseString("{\"id\":\"abc\",\"info\":" + info + "}").getAsJsonObject()));
    }

    @Test
    void everything() {
        assertEquals("99.89% | 3108x | FC | 17117pp | 5:22 | map by Sh4rq_",
                preview("{\"celnosc\":99.89,\"combo\":3108,\"miss\":0,\"pp\":\"17,116.895\",\"dlugosc\":322,\"mapper\":\"Sh4rq_\"}"));
    }

    @Test
    void wholeName() {
        assertEquals("[8.52 \u2605] MarShy2 | Vickeblanka - Black Rover (TV Size) [Extra] +DT 96.74%", Videos.fullName(Videos.forPage(JsonParser.parseString(
                "{\"id\":\"abc\",\"info\":{\"gwiazdki\":8.52,\"nick\":\"MarShy2\",\"artysta\":\"Vickeblanka\",\"tytul\":\"Black Rover (TV Size)\",\"trudnosc\":\"Extra\",\"mody\":\"DT\",\"celnosc\":96.74}}").getAsJsonObject())));
    }

    @Test
    void missesAndNothingElse() {
        assertEquals("90.00% | 12x | 3 miss", preview("{\"celnosc\":90,\"combo\":12,\"miss\":3}"));
    }
}
