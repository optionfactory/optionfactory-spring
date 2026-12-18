package net.optionfactory.spring.context.converters;

import java.util.List;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.http.converter.ResourceRegionHttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.converter.multipart.MultipartHttpMessageConverter;
import tools.jackson.databind.json.JsonMapper;

/// Declares the message converters spring mvc reads request bodies and writes responses with, in
/// place of the ones spring picks.
///
/// Spring starts the server converters from defaults that depend on the classpath: one converter
/// for each format whose library is present. A jar arriving transitively, as
/// `jackson-dataformat-xml` does with optionfactory-spring's `upstream`, makes every api answer in
/// that format a client that prefers it, a browser's `Accept` header included. Spring boot's
/// customizers set converters on the same builder as well. [#configure()] replaces the final list,
/// after the defaults, the other configurers and the customizers, with:
///
/// - `byte[]`, `String`, form data, `Resource` and `ResourceRegion` (range requests), multipart;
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
/// Nothing changes until [#configure()] is called.
public class ApiMessageConverters {

    private final HttpMessageConverters.ServerBuilder builder;
    private final JsonMapper jsonMapper;
    private StringHttpMessageConverter text = new StringHttpMessageConverter();

    private ApiMessageConverters(HttpMessageConverters.ServerBuilder builder, JsonMapper jsonMapper) {
        this.builder = builder;
        this.jsonMapper = jsonMapper;
    }

    /// @param builder the builder spring passes to `WebMvcConfigurer.configureMessageConverters`
    /// @param jsonMapper the mapper json bodies are read and written with
    /// @return a configurer for the builder
    public static ApiMessageConverters configurer(HttpMessageConverters.ServerBuilder builder, JsonMapper jsonMapper) {
        return new ApiMessageConverters(builder, jsonMapper);
    }

    /// Replaces the `String` converter, which by default writes any media type in ISO-8859-1: to
    /// restrict it to `text/plain`, for instance, or to change its charset.
    ///
    /// @param converter the converter of `String` bodies
    /// @return this configurer
    public ApiMessageConverters text(StringHttpMessageConverter converter) {
        this.text = converter;
        return this;
    }

    /// Replaces the builder's final list of converters with the declared ones.
    public void configure() {
        final var bytes = new ByteArrayHttpMessageConverter();
        final var strings = this.text;
        final var resources = new ResourceHttpMessageConverter();
        final var json = new JacksonJsonHttpMessageConverter(jsonMapper);
        final List<HttpMessageConverter<?>> declared = List.of(
                bytes,
                strings,
                new FormHttpMessageConverter(),
                resources,
                new ResourceRegionHttpMessageConverter(),
                new MultipartHttpMessageConverter(List.of(bytes, strings, resources, json)),
                json
        );
        builder.configureMessageConvertersList(converters -> {
            converters.clear();
            converters.addAll(declared);
        });
    }
}
