package net.optionfactory.spring.context.converters;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.http.converter.ResourceRegionHttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.converter.multipart.MultipartHttpMessageConverter;
import org.springframework.util.Assert;
import tools.jackson.databind.json.JsonMapper;

/// Declares the message converters spring mvc reads request bodies and writes responses with, in
/// place of the ones spring picks.
///
/// Spring starts the server converters from defaults that depend on the classpath: one converter
/// for each format whose library is present. A jar arriving transitively, as
/// `jackson-dataformat-xml` does with optionfactory-spring's `upstream`, makes every api answer in
/// that format a client that prefers it, a browser's `Accept` header included. Spring boot's
/// customizers set converters on the same builder as well. [#configure()] replaces the list the
/// builder builds, after its defaults and spring boot's customizers, with:
///
/// - `byte[]`, `String` (utf-8, any media type), form data, `Resource` and `ResourceRegion` (range
///   requests), multipart;
/// - json, through the given mapper.
///
/// ```java
/// @Configuration
/// public class WebConfig implements WebMvcConfigurer {
///
///     @Override
///     public void configureMessageConverters(HttpMessageConverters.ServerBuilder builder) {
///         ApiMessageConverters.configurer(builder, jsonMapper)
///                 .configure();
///     }
/// }
/// ```
///
/// Nothing changes until [#configure()] is called. What the list does not cover:
///
/// - spring mvc skips the builder altogether when any `WebMvcConfigurer` adds a converter in the
///   deprecated `configureMessageConverters(List)`, and the deprecated `extendMessageConverters`
///   or a `configureMessageConvertersList` registered by a later configurer change the list after
///   this one;
/// - in spring boot, `HttpMessageConverter` beans and `spring.http.converters.*` properties no
///   longer apply;
/// - the json converter writes `ProblemDetail` with the given mapper as it is: spring's default
///   converter adds a mixin that writes its properties as top level fields.
public class ApiMessageConverters {

    private final HttpMessageConverters.ServerBuilder builder;
    private final JsonMapper jsonMapper;
    private StringHttpMessageConverter text = new StringHttpMessageConverter(StandardCharsets.UTF_8);

    private ApiMessageConverters(HttpMessageConverters.ServerBuilder builder, JsonMapper jsonMapper) {
        Assert.notNull(jsonMapper, "jsonMapper must not be null");
        this.builder = builder;
        this.jsonMapper = jsonMapper;
    }

    /// @param builder the builder spring passes to `WebMvcConfigurer.configureMessageConverters`
    /// @param jsonMapper the mapper json bodies are read and written with
    /// @return a configurer for the builder
    public static ApiMessageConverters configurer(HttpMessageConverters.ServerBuilder builder, JsonMapper jsonMapper) {
        return new ApiMessageConverters(builder, jsonMapper);
    }

    /// Replaces the `String` converter, which by default reads and writes any media type in
    /// utf-8: to restrict it to `text/plain`, for instance, or to change its charset. Multipart
    /// parts keep a converter of their own.
    ///
    /// @param converter the converter of `String` bodies, supporting `text/plain`
    /// @return this configurer
    public ApiMessageConverters text(StringHttpMessageConverter converter) {
        Assert.notNull(converter, "converter must not be null");
        Assert.isTrue(converter.getSupportedMediaTypes().stream().anyMatch(MediaType.TEXT_PLAIN::equalsTypeAndSubtype), "converter must support text/plain");
        this.text = converter;
        return this;
    }

    /// Replaces the builder's final list of converters with the declared ones.
    public void configure() {
        final var json = new JacksonJsonHttpMessageConverter(jsonMapper);
        // MultipartHttpMessageConverter sets its charset on the part converters: they must not be the top level ones
        final var parts = List.<HttpMessageConverter<?>>of(
                new ByteArrayHttpMessageConverter(),
                new StringHttpMessageConverter(),
                new ResourceHttpMessageConverter(),
                json
        );
        final List<HttpMessageConverter<?>> declared = List.of(
                new ByteArrayHttpMessageConverter(),
                text,
                new FormHttpMessageConverter(),
                new ResourceHttpMessageConverter(),
                new ResourceRegionHttpMessageConverter(),
                new MultipartHttpMessageConverter(parts),
                json
        );
        builder.configureMessageConvertersList(converters -> {
            converters.clear();
            converters.addAll(declared);
        });
    }
}
