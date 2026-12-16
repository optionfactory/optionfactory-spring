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
