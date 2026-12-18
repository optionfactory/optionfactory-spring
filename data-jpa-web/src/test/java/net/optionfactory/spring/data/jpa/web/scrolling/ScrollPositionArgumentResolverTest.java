package net.optionfactory.spring.data.jpa.web.scrolling;

import java.util.Map;
import net.optionfactory.spring.data.jpa.filtering.filters.spi.InvalidSortRequest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

public class ScrollPositionArgumentResolverTest {

    private final ScrollPositionCodec codec = new ScrollPositionCodec(CursorEnvelope.plain());

    private ScrollPosition resolve(MockHttpServletRequest request) {
        return new ScrollPositionArgumentResolver(codec).resolveArgument(null, null, new ServletWebRequest(request), null);
    }

    @Test
    public void noCursorAsksForTheFirstWindow() {
        Assertions.assertEquals(ScrollPosition.keyset(), resolve(new MockHttpServletRequest()), "a request without a cursor resolves to the initial keyset position");
    }

    @Test
    public void aCursorResolvesToItsPosition() {
        final var request = new MockHttpServletRequest();
        request.addParameter("cursor", codec.encode(ScrollPosition.forward(Map.of("byName", "ada", "id", 7))));
        Assertions.assertEquals(ScrollPosition.forward(Map.of("byName", "ada", "id", 7)), resolve(request), "the cursor resolves to the position it was made from");
    }

    @Test
    public void aRejectedCursorIsAnInvalidSortRequestNamingTheParameter() {
        final var request = new MockHttpServletRequest();
        request.addParameter("cursor", "not a cursor!");
        final var thrown = Assertions.assertThrows(InvalidSortRequest.class, () -> resolve(request), "a cursor holding no position is rejected");
        Assertions.assertEquals("cursor", thrown.sorter, "the rejection names the parameter");
        Assertions.assertNotNull(thrown.getCause(), "the reason the codec gave is kept as the cause");
    }
}
