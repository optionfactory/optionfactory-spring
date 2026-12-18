package net.optionfactory.spring.data.jpa.web.scrolling;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.OffsetScrollPosition;
import org.springframework.data.domain.ScrollPosition;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/// Writes a [ScrollPosition] as a cursor and reads it back, through a [CursorEnvelope].
///
/// A keyset position is the json object `{"k":{"byName":"ada","id":7},"d":"F"}`: its keys by name
/// and its direction, `F` or `B`. An offset position is `{"o":41}`. Key values are written as
/// plain json: numbers, booleans and strings as they are, enums by name, the `java.time` values a
/// sort compares and UUIDs as their ISO text, a `java.util.Date` as an ISO instant. Read back, a
/// number is an `Integer`, a `Long`, a `BigInteger` or, with a fraction or an exponent, a
/// `BigDecimal`, and everything else a string: `findWindow` converts each to the type of its
/// sorter. The format uses a mapper of its own, so it does not change with the application's
/// jackson configuration.
///
/// See decision 0021.
public class ScrollPositionCodec {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    private final CursorEnvelope envelope;

    /// @param envelope what the client receives in place of the encoded position
    public ScrollPositionCodec(CursorEnvelope envelope) {
        this.envelope = envelope;
    }

    /// @param position a keyset position, or an offset position past the initial one
    /// @return the cursor for the position
    /// @throws IllegalArgumentException for an initial offset position, which needs no cursor, or
    /// a position of a kind other than keyset and offset
    /// @throws IllegalStateException for a key whose type a cursor cannot carry: the sorter is on a
    /// property `findWindow` cannot scroll by a client's cursor
    public String encode(ScrollPosition position) {
        final Map<String, Object> encoded = new LinkedHashMap<>();
        switch (position) {
            case KeysetScrollPosition keyset -> {
                final Map<String, @Nullable Object> keys = new LinkedHashMap<>();
                keyset.getKeys().forEach((name, value) -> keys.put(name, switch (value) {
                    case null -> null;
                    case Number number -> number;
                    case Boolean bool -> bool;
                    case String text -> text;
                    case Enum<?> constant -> constant.name();
                    case UUID uuid -> uuid.toString();
                    case Instant instant -> instant.toString();
                    case LocalDate date -> date.toString();
                    case LocalDateTime dateTime -> dateTime.toString();
                    case LocalTime time -> time.toString();
                    case OffsetDateTime dateTime -> dateTime.toString();
                    case ZonedDateTime dateTime -> dateTime.toString();
                    case Timestamp timestamp -> timestamp.toInstant().toString();
                    case Date date -> Instant.ofEpochMilli(date.getTime()).toString();
                    default -> throw new IllegalStateException(String.format("key %s of type %s cannot travel in a cursor", name, value.getClass().getName()));
                }));
                encoded.put("k", keys);
                encoded.put("d", keyset.scrollsForward() ? "F" : "B");
            }
            case OffsetScrollPosition offset -> {
                if (offset.isInitial()) {
                    throw new IllegalArgumentException("an initial offset position needs no cursor");
                }
                encoded.put("o", offset.getOffset());
            }
            default -> throw new IllegalArgumentException(String.format("unsupported scroll position: %s", position.getClass().getName()));
        }
        return envelope.seal(MAPPER.writeValueAsBytes(encoded));
    }

    /// @param cursor a cursor made by [#encode(ScrollPosition)] with the same envelope
    /// @return the position, its keys as plain values
    /// @throws IllegalArgumentException when the envelope rejects the cursor or what it holds is
    /// not a position
    public ScrollPosition decode(String cursor) {
        final JsonNode root;
        try {
            root = MAPPER.readTree(envelope.open(cursor));
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("not a scroll position", ex);
        }
        if (root.isObject() && root.size() == 1 && root.path("o").isIntegralNumber() && root.path("o").canConvertToLong() && root.path("o").longValue() >= 0) {
            return ScrollPosition.offset(root.path("o").longValue());
        }
        final JsonNode keys = root.path("k");
        final String direction = root.path("d").asString("");
        if (!root.isObject() || root.size() != 2 || !keys.isObject() || !(direction.equals("F") || direction.equals("B"))) {
            throw new IllegalArgumentException("not a scroll position");
        }
        final Map<String, @Nullable Object> values = new LinkedHashMap<>();
        for (final var key : keys.properties()) {
            final JsonNode value = key.getValue();
            switch (value.getNodeType()) {
                case NULL -> values.put(key.getKey(), null);
                case NUMBER -> values.put(key.getKey(), value.numberValue());
                case BOOLEAN -> values.put(key.getKey(), value.booleanValue());
                case STRING -> values.put(key.getKey(), value.stringValue());
                default -> throw new IllegalArgumentException(String.format("key %s is not a plain value", key.getKey()));
            }
        }
        return direction.equals("F") ? ScrollPosition.forward(values) : ScrollPosition.backward(values);
    }
}
