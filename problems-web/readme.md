# optionfactory-spring/problems-web

REST exception resolver for reporting errors in API responses (e.g., validation errors) using the `problems` module types.

## Maven

```xml
<dependency>
    <groupId>net.optionfactory.spring</groupId>
    <artifactId>problems-web</artifactId>
</dependency>
```

Note: `net.optionfactory.spring:problems` is a transitive dependency.

## Usage

Configure the exception resolvers in your `WebMvcConfigurer`:

```java
@Override
public void extendHandlerExceptionResolvers(List<HandlerExceptionResolver> resolvers) {
    ExceptionResolvers.configurer(resolvers)
            .rest(jsonMapper) // Registers RestExceptionResolver
            .configure();
}
```

This will automatically map standard Spring exceptions (like `MethodArgumentNotValidException`) and custom `Failure` exceptions to a unified JSON error response.

### Classifying another library's exceptions

A library whose exceptions describe a bad request can have them answered as one without
depending on this module, and without this module depending on it. The library ships an
`ExceptionClassifier`, usually as part of a `ProblemsModule` bundling everything it contributes,
and the application registers the module on the rest resolver once:

```java
ExceptionResolvers.configurer(resolvers)
        .rest(jsonMapper, rest -> rest.withModule(new MyLibraryProblemsModule()))
        .configure();
```

Classifiers are consulted in registration order, and the first that does not decline answers.
A classified exception is answered with the classifier's status and problems and logged at
`DEBUG`, rather than as an `ERROR` with a stack trace; when every classifier declines, the resolver
answers with spring's status for the exception, or its `@ResponseStatus`, or `500`: a `4xx` is
reported as a `REQUEST_ERROR` and logged at `DEBUG`, anything else as an unexpected
`SERVER_ERROR`. A classifier that throws is logged as an `ERROR`, with the exception
it was offered attached, and skipped, so a bug in one classifier cannot hide the exception it failed
on. A classifier receives the request being answered together with the resolver's message source
and locale, so it can localize what it reports.

The resolver's own cases are modules too, consulted after every classifier you register, as the
defaults — specific before general, as with `catch` clauses. A classifier you register can
therefore refine one of them, answering a subclass of `Failure` its own way for instance, and for
the same reason must decline every exception it does not own:

| module | answers |
| ------ | ------- |
| `SpringWebProblemsModule` | an unreadable body, a failed binding or method validation, a missing or mistyped parameter or part, a `ResponseStatusException`, a failed `RestClient` call |
| `BeanValidationProblemsModule` | a jakarta `ConstraintViolationException` |
| `FailureProblemsModule` | the `Failure`s your application throws |
| `SpringSecurityProblemsModule` | an `AccessDeniedException`: `401 UNAUTHORIZED` for anonymous callers, `403 FORBIDDEN` for authenticated ones |
| `ErrorResponseProblemsModule` | spring's other standard errors, those implementing `ErrorResponse`: an unsupported body type, an unacceptable response type, a missing header, with their own status and headers |

Denials by method security usually bypass `SpringSecurityProblemsModule`: with
`@EnableMethodSecurity`, spring security rethrows them ahead of the resolver, and its
`ExceptionTranslationFilter` answers them, an authenticated caller getting a `403` with no body.
Clients rely on the status for those.

`BeanValidationProblemsModule` and `SpringSecurityProblemsModule` are registered when their library
is on the classpath, like the integrations below; both libraries are currently dependencies of this
module, so today they always are.

A classifier can honour a `@ResponseStatus` declared on its exceptions with
`ExceptionClassifier.annotatedStatusOr(ex, fallback)`, as the built-in ones do.

A module contributes classifiers and transformers and nothing else, so it cannot change how the
resolver itself is configured. In particular, it cannot include details in production: detail
omission runs after every transformer, a module's included. A single classifier can also be
registered on its own, with `withClassifier(...)`.

A `FailureTransformer` cannot do a classifier's job: it transforms a failure the resolver has
already classified, and by then an unknown exception has already been logged as an error.

## Integrations

The other `optionfactory-spring` modules are supported here, each through an optional dependency,
and each integration is registered by default whenever its module is on the classpath: add the
module to your application and its integration is on, whichever form of `rest(...)` configures the
resolver. Applications not using a module never load its integration's classes.

### data-jpa

A filter or sort request the repository rejects — an unknown filter or sorter name, an operator
outside the whitelist, a value that doesn't parse — is the client's mistake, and so is a `filters`
parameter `data-jpa-web` cannot read. The rejection is an
`IllegalArgumentException`, though, which spring's JPA exception translation rewraps as an
`InvalidDataAccessApiUsageException`, which no built-in case answers: unhelped, it is logged as an
`ERROR` and answered `500`. With `data-jpa` on the classpath, `DataJpaProblemsModule` answers it
with a `400`:

```json
[{"type": "FIELD_ERROR", "context": "byBirthDate", "reason": "cannot parse 'not-a-date' as a local date: ...", "details": null}]
```

It's a field error, whose `context` is the filter or sorter name the client sent — so a UI can
highlight the offending filter — and whose `reason` is phrased in terms of its request, so neither
reveals the entity behind the name. The full message, which does name it, is kept in `details`,
omitted in production.

### upstream

A failed call to an upstream is answered `502`. With `upstream` on the classpath, a handler can
instead forward the upstream's status and problems with `@UpstreamProblems.Forward`, and rewrite
their contexts with `@UpstreamProblems.MapContext`.

## Resolvers

Each is opt-in, and `configure()` places them in the order below.

| option | resolver | answers |
| ------ | -------- | ------- |
| `undeliverables()` | `UndeliverableResponseExceptionResolver` | nothing, for requests that can no longer be answered |
| `rest(mapper)` | `RestExceptionResolver` | a json problem document, for `@ResponseBody` handlers |
| `binaries()` | `BinaryResponseExceptionResolver` | a status, for downloads and streamed binaries |
| `pages()` | `PagesExceptionResolver` | an error view, for everything left |

### undeliverables()

Add it when the application has an endpoint that streams, such as server-sent
events or a `StreamingResponseBody` download.

A streaming endpoint commits its response with the first byte it sends, and the
usual way such a stream ends is that the client goes away. The resolvers behind
this one answer an exception by setting a status and rendering a body, neither
of which is possible once the response is committed, so the attempt throws a
second exception that buries the first. Without it, one server-sent events
client closing its tab produced two stack traces: the disconnect reported as an
unexpected error with a json problem document that could not be written, then
the failure to write it, escaping `render` where no resolver can catch it and
surfacing as a container level `ERROR`.

It declines every other exception, so the resolvers behind it are unaffected.
A disconnect is recognised through spring's `DisconnectedClientHelper`, which
reads the whole cause chain and excludes `DataAccessException` and
`RestClientException`, so a broken pipe to an upstream of yours still reports
loudly. A genuine fault on an already committed response is still logged at
`WARN`: it cannot be told to the client, but it is still worth knowing.

