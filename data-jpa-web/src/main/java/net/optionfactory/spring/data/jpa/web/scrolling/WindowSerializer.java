package net.optionfactory.spring.data.jpa.web.scrolling;

import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.Window;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/// Writes a [Window] as the three properties a client loading more results needs: `data`, the
/// rows of the window, `last`, whether no window follows it, and, while one does, `next`, the
/// cursor of the following window.
///
/// ```java
/// final var mapper = JsonMapper.builder()
///         .addModule(new SimpleModule().addSerializer(Window.class, new WindowSerializer(cursors)))
///         .build();
/// ```
///
/// With it a window is written as `{"data":[...],"last":false,"next":"eyJrIjp7..."}`, and the
/// [ScrollPositionArgumentResolver] reading the same codec turns `next` into the position of the
/// following window. `next` continues in the window's direction: from its last row, or from its
/// first row for a window scrolling backward. There is no cursor to the previous window: a client
/// going back reuses the cursors it was given.
///
/// The mapper must also be the one used by the http message converter for the serializer to apply
/// to controller responses.
@SuppressWarnings("rawtypes")
public class WindowSerializer extends ValueSerializer<Window> {

    private final ScrollPositionCodec codec;

    /// @param codec the codec writing the `next` cursor
    public WindowSerializer(ScrollPositionCodec codec) {
        this.codec = codec;
    }

    @Override
    public void serialize(Window window, JsonGenerator gen, SerializationContext ctxt) {
        gen.writeStartObject();
        gen.writePOJOProperty("data", window.getContent());
        gen.writeBooleanProperty("last", !window.hasNext());
        if (window.hasNext() && !window.isEmpty()) {
            final boolean backward = window.positionAt(0) instanceof KeysetScrollPosition keyset && keyset.scrollsBackward();
            gen.writeStringProperty("next", codec.encode(window.positionAt(backward ? 0 : window.size() - 1)));
        }
        gen.writeEndObject();
    }
}
