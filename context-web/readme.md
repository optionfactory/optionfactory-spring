# optionfactory-spring/context-web

Spring MVC configuration: direct field access binding, a custom locale resolver, and the message
converters an api answers with.

## Maven

```xml
<dependency>
    <groupId>net.optionfactory.spring</groupId>
    <artifactId>context-web</artifactId>
</dependency>
```

## Usage

### EnableCustomWebMvc

To be used in place of `@EnableWebMvc`, enforcing access to bean fields instead of referencing getters and setters. It also supports a custom `LocaleResolver` if a bean named `customLocaleResolver` is present.

```java
@Configuration
@EnableCustomWebMvc
public class MyWebConfig {
}
```

**The custom resolver must be named `customLocaleResolver`.** A bean named `localeResolver` is
deliberately *not* picked up: `WebMvcConfigurationSupport` already defines a bean with exactly
that name, so a conventional-named bean either collides with it or is overridden by it, and this
configuration could not reliably resolve it. Name the bean `customLocaleResolver` (or annotate it
with `@Qualifier("customLocaleResolver")`); when none is present the default
`AcceptHeaderLocaleResolver` applies and a WARN says so. Two custom resolvers fail startup.

Direct field access is the point of the annotation: use plain `@EnableWebMvc` when you do not
want it.

### What direct field access protects from, and what it costs

Spring's default data binder writes request parameters (query strings, forms: `@ModelAttribute`
and other complex handler arguments) through setters only. A DTO class with public fields and no
setters is left empty, without any binding error. Direct field access binds those fields. It does
not affect `@RequestBody`, `@RequestParam`, `@PathVariable` or responses.

The costs:

- **records cannot be bound from request parameters**: the request is answered `400` ("Field is
  not accessible"), and a class with a nested record property fails with a `500`. Plain
  `@EnableWebMvc` binds them correctly.
- **every field is bindable**, private ones without setters included: a request parameter named
  after an internal field writes it.

It can be dropped once every type bound from request parameters is a record or a JavaBean; types
read only from json bodies do not count. See [ADR 0011](../docs/decisions/0011-field-binding.md).

### ApiMessageConverters

Spring starts the server message converters from defaults that depend on the classpath: one
converter for each format whose library is present. A library arriving transitively adds a format
to every api: `jackson-dataformat-xml` comes with `upstream`, and an api then answers in xml a
client that prefers it, a browser's `Accept` header included. Spring boot's customizers set
converters on the same builder as well.

`ApiMessageConverters` replaces the list the builder builds, after its defaults and spring boot's
customizers, with `byte[]`, `String`, form data, `Resource`, `ResourceRegion` (range requests),
multipart, and json through the application's mapper:

```java
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void configureMessageConverters(HttpMessageConverters.ServerBuilder builder) {
        ApiMessageConverters.configurer(builder, jsonMapper)
                .configure();
    }
}
```

The `String` converter reads and writes any media type in UTF-8; `.text(converter)` replaces it,
to restrict it to `text/plain` or change its charset. The converter must support `text/plain`;
multipart parts keep a `String` converter of their own:

```java
final var textPlain = new StringHttpMessageConverter(StandardCharsets.UTF_8);
textPlain.setSupportedMediaTypes(List.of(MediaType.TEXT_PLAIN));
ApiMessageConverters.configurer(builder, jsonMapper)
        .text(textPlain)
        .configure();
```

What the list does not cover:

*   spring mvc skips the builder altogether when any `WebMvcConfigurer` adds a converter in the
    deprecated `configureMessageConverters(List)`, and the deprecated `extendMessageConverters`
    or a `configureMessageConvertersList` registered by a later configurer change the list after
    this one;
*   in spring boot, `HttpMessageConverter` beans and `spring.http.converters.*` properties no
    longer apply;
*   the json converter writes `ProblemDetail` with the given mapper as it is: spring's default
    converter adds a mixin that writes its properties as top level fields.
