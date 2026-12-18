package net.optionfactory.spring.context.converters;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.http.converter.xml.JacksonXmlHttpMessageConverter;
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

    private static List<HttpMessageConverter<?>> converters(HttpMessageConverters.ServerBuilder builder) {
        final var converters = new ArrayList<HttpMessageConverter<?>>();
        builder.build().forEach(converters::add);
        return converters;
    }
}
