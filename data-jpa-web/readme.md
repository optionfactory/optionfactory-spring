# optionfactory-spring/data-jpa-web

Spring MVC support for `data-jpa`, including `FilterRequest` parsing and simplified `Page` serialization.

## Maven

```xml
<dependency>
    <groupId>net.optionfactory.spring</groupId>
    <artifactId>data-jpa-web</artifactId>
</dependency>
```

Note: `net.optionfactory.spring:data-jpa` is a transitive dependency.

## Usage

### FilterRequestArgumentResolver

Register the `FilterRequestArgumentResolver` in your `WebMvcConfigurer` to automatically parse `FilterRequest` from request parameters:

```java
@Override
public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
    resolvers.add(new FilterRequestArgumentResolver());
}
```

Now you can use `FilterRequest` in your controller methods:

```java
@GetMapping("/api/people")
public Page<Person> search(FilterRequest filter, Pageable pageable) {
    return personRepository.findAll(filter, pageable);
}
```

A `filters` parameter that cannot be read — not json, or not an object mapping filter names to
arrays of values — is rejected with an `InvalidFilterRequest` naming the parameter, and a filter
without an array of values with one naming the filter; with `problems-web`, both are answered `400`.

Requests are also bounded, so an oversized one is rejected with a `400` naming the offending
filter instead of generating enormous predicate trees or hitting database limits: at most
**64 filters** and **1024 values per filter** are accepted. Both limits are configurable:

```java
resolvers.add(new FilterRequestArgumentResolver("filters", mapper, 32, 256));
```

### PageMixin

Configure `PageMixin` on your `JsonMapper` to serialize `Page` objects in a simplified form:

```java
JsonMapper mapper = JsonMapper.builder()
    .addModule(new SimpleModule().setMixInAnnotation(Page.class, PageMixin.class))
    .build();
```

Page instances will be serialized as:

```json
{
    "data": [...],
    "size": 10
}
```

### SliceMixin

`SliceMixin` does the same for a `Slice`, such as the one returned by `findSlice`. Register it
next to `PageMixin`: a `Page` is also a `Slice`, and is still written as above.

```java
JsonMapper mapper = JsonMapper.builder()
    .addMixIn(Slice.class, SliceMixin.class)
    .addMixIn(Page.class, PageMixin.class)
    .build();
```

Slice instances will be serialized as:

```json
{
    "data": [...],
    "last": false
}
```

### Scrolling windows

`findWindow` returns a `Window`, whose position travels to the client as a cursor (decision
0021). Three pieces share one `ScrollPositionCodec`: the `WindowSerializer` writes the `next`
cursor, and the `ScrollPositionArgumentResolver` reads it back from the `cursor` parameter.

```java
final var cursors = new ScrollPositionCodec(CursorEnvelope.plain());

JsonMapper mapper = JsonMapper.builder()
    .addModule(new SimpleModule().addSerializer(Window.class, new WindowSerializer(cursors)))
    .build();

@Override
public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
    resolvers.add(new ScrollPositionArgumentResolver(cursors));
}

@GetMapping("/api/people")
public Window<Person> scroll(FilterRequest filter, Pageable pageable, ScrollPosition position) {
    return personRepository.findWindow(filter, pageable.getSort(), Limit.of(pageable.getPageSize()), position);
}
```

The first request has no `cursor` and gets the first window; each answer carries the cursor of
the following one while there is more to read:

```json
{
    "data": [...],
    "last": false,
    "next": "eyJrIjp7ImJ5TmFtZSI6ImFkYSIsImlkIjo3fSwiZCI6IkYifQ"
}
```

A cursor that holds no position, or that the envelope rejects, is an `InvalidSortRequest` naming
the `cursor` parameter; with `problems-web`, a `400`. There is no cursor to the previous window: a
client going back reuses the cursors it was given.

The `CursorEnvelope` decides what a client can do with a cursor, and is chosen explicitly.
`CursorEnvelope.plain()` writes the position as base64url: a client can read the sort values of
the last row of each window and its id, and can write a cursor of its own, which works as a range
filter on the sorted fields. That is harmless when every sorter is on a field the client sees
anyway. When some are not, or the ids are private, use an envelope that encrypts and
authenticates; the javadoc of `CursorEnvelope` shows one over json-message-authentication.
Whatever the envelope, numeric keys are limited as filter values are.
