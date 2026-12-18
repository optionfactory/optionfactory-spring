package net.optionfactory.spring.data.jpa.web.scrolling;

import net.optionfactory.spring.data.jpa.filtering.filters.spi.InvalidSortRequest;
import org.springframework.core.MethodParameter;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/// Resolves a [ScrollPosition] controller argument from the cursor of a previous window.
///
/// ```java
/// final var cursors = new ScrollPositionCodec(envelope);
///
/// @Override
/// public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
///     resolvers.add(new ScrollPositionArgumentResolver(cursors));
/// }
///
/// @GetMapping("/pets")
/// public Window<Pet> scroll(FilterRequest filters, Pageable pageable, ScrollPosition position) {
///     return pets.findWindow(filters, pageable.getSort(), Limit.of(pageable.getPageSize()), position);
/// }
/// ```
///
/// A request with no cursor, or a blank one, resolves to the initial keyset position: the first
/// window. A cursor that the envelope rejects, or that holds no position, is an
/// [InvalidSortRequest] naming the parameter, answered `400` by `problems-web`.
///
/// Only parameters declared exactly as `ScrollPosition` are resolved, so spring data's own
/// resolver for `OffsetScrollPosition` parameters keeps working next to this one.
public class ScrollPositionArgumentResolver implements HandlerMethodArgumentResolver {

    /// The request parameter read when none is configured.
    public static final String DEFAULT_PARAMETER_NAME = "cursor";

    private final String parameterName;
    private final ScrollPositionCodec codec;

    /// @param parameterName the request parameter carrying the cursor
    /// @param codec the codec that wrote the cursors
    public ScrollPositionArgumentResolver(String parameterName, ScrollPositionCodec codec) {
        this.parameterName = parameterName;
        this.codec = codec;
    }

    /// Reads the [#DEFAULT_PARAMETER_NAME] parameter.
    ///
    /// @param codec the codec that wrote the cursors
    public ScrollPositionArgumentResolver(ScrollPositionCodec codec) {
        this(DEFAULT_PARAMETER_NAME, codec);
    }

    /// @param parameter the controller method parameter
    /// @return whether the parameter is declared exactly as a [ScrollPosition]
    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return ScrollPosition.class.equals(parameter.getParameterType());
    }

    /// @return the position the cursor holds, or the initial keyset position without a cursor
    /// @throws InvalidSortRequest when the cursor is rejected, naming the parameter
    @Override
    public ScrollPosition resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer, NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        final String cursor = webRequest.getParameter(parameterName);
        if (cursor == null || cursor.isBlank()) {
            return ScrollPosition.keyset();
        }
        try {
            return codec.decode(cursor);
        } catch (IllegalArgumentException ex) {
            final var rejection = new InvalidSortRequest(parameterName, null, "expected the cursor of a previous window");
            rejection.initCause(ex);
            throw rejection;
        }
    }
}
