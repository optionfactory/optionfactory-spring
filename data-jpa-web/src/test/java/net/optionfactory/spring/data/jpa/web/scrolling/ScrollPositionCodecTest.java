package net.optionfactory.spring.data.jpa.web.scrolling;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.OffsetScrollPosition;
import org.springframework.data.domain.ScrollPosition;

public class ScrollPositionCodecTest {

    public enum Kind {
        CAT, DOG
    }

    private final ScrollPositionCodec codec = new ScrollPositionCodec(CursorEnvelope.plain());

    @Test
    public void keysTravelAsPlainValues() {
        final var code = UUID.randomUUID();
        final var keys = new LinkedHashMap<String, Object>();
        keys.put("byKind", Kind.CAT);
        keys.put("byBirth", Instant.parse("2026-12-18T08:41:22.274Z"));
        keys.put("byDay", LocalDate.parse("2026-12-18"));
        keys.put("byStamp", Timestamp.from(Instant.parse("2026-12-18T08:41:22.274123Z")));
        keys.put("byDate", Date.from(Instant.parse("2026-12-18T08:41:22.274Z")));
        keys.put("byCode", code);
        keys.put("byWeight", new BigDecimal("12.50"));
        keys.put("byRank", null);
        keys.put("byAlive", true);
        keys.put("id", 7L);

        final var decoded = (KeysetScrollPosition) codec.decode(codec.encode(ScrollPosition.forward(keys)));

        final var expected = new HashMap<String, Object>();
        expected.put("byKind", "CAT");
        expected.put("byBirth", "2026-12-18T08:41:22.274Z");
        expected.put("byDay", "2026-12-18");
        expected.put("byStamp", "2026-12-18T08:41:22.274123Z");
        expected.put("byDate", "2026-12-18T08:41:22.274Z");
        expected.put("byCode", code.toString());
        expected.put("byWeight", new BigDecimal("12.50"));
        expected.put("byRank", null);
        expected.put("byAlive", true);
        expected.put("id", 7);
        Assertions.assertEquals(expected, new HashMap<>(decoded.getKeys()), "enums, times, dates and uuids come back as their text, numbers as numbers, the scale kept");
        Assertions.assertTrue(decoded.scrollsForward(), "the direction is kept");
    }

    @Test
    public void backwardAndOffsetPositionsTravelToo() {
        final var backward = codec.decode(codec.encode(ScrollPosition.backward(Map.of("id", 3))));
        Assertions.assertEquals(ScrollPosition.backward(Map.of("id", 3)), backward, "a backward keyset position comes back backward");
        final var offset = codec.decode(codec.encode(ScrollPosition.offset(41)));
        Assertions.assertEquals(41, ((OffsetScrollPosition) offset).getOffset(), "an offset position comes back with its offset");
    }

    @Test
    public void cursorsHoldingNoPositionAreRejected() {
        final var plain = CursorEnvelope.plain();
        Assertions.assertThrows(IllegalArgumentException.class, () -> codec.decode("not base64!"), "a cursor the envelope cannot open is rejected");
        for (String json : List.of("not json", "[1]", "{\"k\":{\"id\":[1]},\"d\":\"F\"}", "{\"k\":{\"id\":1},\"d\":\"X\"}", "{\"k\":{\"id\":1}}", "{\"o\":-1}", "{\"o\":1.5}", "{\"o\":1,\"k\":{}}")) {
            final var cursor = plain.seal(json.getBytes(StandardCharsets.UTF_8));
            Assertions.assertThrows(IllegalArgumentException.class, () -> codec.decode(cursor), "a cursor holding " + json + " is rejected");
        }
    }
}
