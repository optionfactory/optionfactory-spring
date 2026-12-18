package net.optionfactory.spring.data.jpa.web.scrolling;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Window;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

public class WindowSerializerTest {

    private final ScrollPositionCodec codec = new ScrollPositionCodec(CursorEnvelope.plain());
    private final JsonMapper mapper = JsonMapper.builder()
            .addModule(new SimpleModule().addSerializer(Window.class, new WindowSerializer(codec)))
            .build();

    @Test
    public void aWindowWithMoreToReadCarriesTheCursorOfItsLastRow() {
        final var window = Window.from(List.of("a", "b"), i -> ScrollPosition.forward(Map.of("id", i)), true);
        final var json = mapper.readTree(mapper.writeValueAsString(window));
        Assertions.assertEquals(mapper.readTree("[\"a\",\"b\"]"), json.get("data"), "the rows are written as data");
        Assertions.assertFalse(json.get("last").booleanValue(), "a window with more to read is not the last");
        Assertions.assertEquals(ScrollPosition.forward(Map.of("id", 1)), codec.decode(json.get("next").stringValue()), "next continues after the last row");
    }

    @Test
    public void theLastWindowHasNoNextCursor() {
        final var window = Window.from(List.of("a"), i -> ScrollPosition.forward(Map.of("id", i)), false);
        Assertions.assertEquals(mapper.readTree("{\"data\":[\"a\"],\"last\":true}"), mapper.readTree(mapper.writeValueAsString(window)), "the last window is its rows and last only");
    }

    @Test
    public void aBackwardWindowContinuesFromItsFirstRow() {
        final var window = Window.from(List.of("a", "b"), i -> ScrollPosition.backward(Map.of("id", i)), true);
        final var json = mapper.readTree(mapper.writeValueAsString(window));
        Assertions.assertEquals(ScrollPosition.backward(Map.of("id", 0)), codec.decode(json.get("next").stringValue()), "next keeps scrolling backward, before the first row");
    }
}
