package net.optionfactory.spring.context.converters;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.xml.JacksonXmlHttpMessageConverter;
import org.springframework.mock.http.MockHttpOutputMessage;
import tools.jackson.databind.json.JsonMapper;

public class ApiMessageConvertersTest {

    public record Pet(String name) {
    }

    @Test
    public void bodiesAreNeverWrittenAsXmlEvenWithXmlOnTheClasspathOrSetByAnotherCustomizer() {
        final var builder = HttpMessageConverters.forServer();
        builder.registerDefaults();
        ApiMessageConverters.configurer(builder, JsonMapper.builder().build()).configure();
        builder.withXmlConverter(new JacksonXmlHttpMessageConverter());

        final var converters = converters(builder);

        Assertions.assertAll(
                () -> Assertions.assertFalse(converters.stream().anyMatch(c -> c.canWrite(Pet.class, MediaType.APPLICATION_XML))),
                () -> Assertions.assertTrue(converters.stream().anyMatch(c -> c.canWrite(Pet.class, MediaType.APPLICATION_JSON)))
        );
    }

    @Test
    public void byteArraysAreWrittenAsTheyAreRatherThanAsJson() {
        final var builder = HttpMessageConverters.forServer();
        ApiMessageConverters.configurer(builder, JsonMapper.builder().build()).configure();

        final var writer = converters(builder).stream()
                .filter(c -> c.canWrite(byte[].class, MediaType.APPLICATION_JSON))
                .findFirst()
                .orElseThrow();

        Assertions.assertInstanceOf(ByteArrayHttpMessageConverter.class, writer);
    }

    @Test
    public void stringsAreWrittenInUtf8ByDefault() throws IOException {
        final var builder = HttpMessageConverters.forServer();
        ApiMessageConverters.configurer(builder, JsonMapper.builder().build()).configure();

        final var out = writeString(builder, "è");

        Assertions.assertArrayEquals("è".getBytes(StandardCharsets.UTF_8), out.getBodyAsBytes());
    }

    @Test
    public void aTextConverterKeepsItsOwnCharset() throws IOException {
        final var latin1 = new StringHttpMessageConverter(StandardCharsets.ISO_8859_1);
        latin1.setSupportedMediaTypes(List.of(MediaType.TEXT_PLAIN));
        final var builder = HttpMessageConverters.forServer();
        ApiMessageConverters.configurer(builder, JsonMapper.builder().build()).text(latin1).configure();

        final var out = writeString(builder, "è");

        Assertions.assertArrayEquals("è".getBytes(StandardCharsets.ISO_8859_1), out.getBodyAsBytes());
    }

    @SuppressWarnings("unchecked")
    private static MockHttpOutputMessage writeString(HttpMessageConverters.ServerBuilder builder, String body) throws IOException {
        final var writer = (HttpMessageConverter<String>) converters(builder).stream()
                .filter(c -> c.canWrite(String.class, MediaType.TEXT_PLAIN))
                .findFirst()
                .orElseThrow();
        final var out = new MockHttpOutputMessage();
        writer.write(body, MediaType.TEXT_PLAIN, out);
        return out;
    }

    private static List<HttpMessageConverter<?>> converters(HttpMessageConverters.ServerBuilder builder) {
        final var converters = new ArrayList<HttpMessageConverter<?>>();
        builder.build().forEach(converters::add);
        return converters;
    }
}
