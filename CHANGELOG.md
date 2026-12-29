# version 30.11

## `pdf`

*   [DEP] **openhtmltopdf 1.5.8 lays out more css as browsers do.** `display: flex` and
    `inline-flex` are now laid out instead of falling back to blocks, floats are placed as high as
    they fit, `word-break: break-all` breaks long words anywhere instead of at punctuation, and
    `box-shadow` is painted with its blur radius. A template using these renders differently; the
    others render the same. Gradients, `@supports` and `details` are newly supported, svg text is
    written as searchable text, and an image PDFBox cannot decode (WebP) is embedded through
    ImageIO. PDFBox stays at 3.0.8.

## `thymeleaf`

*   [DEP] **Thymeleaf 3.1.8 restricts what expressions can reach.** Expressions can no longer call
    methods of infrastructure objects (data sources, entity managers, template engine internals,
    handler mappings and similar), some static methods are no longer callable, and a fragment
    signature with text after its parameter list is rejected. `@environment.getProperty(...)`,
    `#authentication`, `#authorization.expression(...)`, session attributes, beans of the
    application and `T(...)` on `java.time` types and on the application's own classes keep
    working.

## Dependencies

*   [DEP] **Bumped dependencies:** thymeleaf 3.1.8 (with thymeleaf-spring6 and
    thymeleaf-extras-springsecurity6), openhtmltopdf 1.5.8, h2 2.6.260, classgraph 6.0.4,
    maven-source-plugin 3.5.0.

# version 30.10

## `context-web`

*   [FIX] **`ApiMessageConverters` keeps the charset of its `String` converter.** The multipart
    converter shared the top level `byte[]`, `String` and `Resource` converters and set UTF-8 on
    them, so `String` bodies were UTF-8 whatever the converter given to `.text(converter)` said.
    Multipart parts now have converters of their own. The default `String` converter is now
    explicitly UTF-8, the charset applications already got; a converter given to `.text` keeps
    its own and must support `text/plain`. The documentation lists what the declared list does not
    cover: deprecated list configurers, spring boot converter beans and properties, `ProblemDetail`
    with the given mapper.

# version 30.9

## `context-web`

*   [NEW] **`ApiMessageConverters` declares the formats an api answers in.** Spring 7 adds a
    server message converter for every format whose library is on the classpath, and a
    `configureMessageConverters(ServerBuilder)` that only sets the json converter keeps them: with
    `jackson-dataformat-xml`, which `upstream` brings, an api answers in xml a client preferring
    it, a browser included. `ApiMessageConverters.configurer(builder, jsonMapper).configure()`
    replaces the final list with `byte[]`, `String`, form, `Resource`, `ResourceRegion`,
    multipart and json through the given mapper, whatever the classpath and spring boot's
    customizers add; `.text(converter)` replaces the `String` converter. `context-web` now depends
    on `jackson-databind`.

# version 30.8

## Dependencies

*   [FIX] **`thymeleaf` and `log4j-api` are managed with the libraries that need them.** We
    managed `thymeleaf-spring6` and `log4j-core` but not the `thymeleaf` core and the
    `log4j-api` they are released with, so an application declaring another version of either
    ran a mismatched pair. They are now managed at 3.1.7.RELEASE and 2.26.1. The versions
    resolved by a project that only imports this BOM do not change.

# version 30.7

## Dependencies

*   [FIX] **httpcore5 is managed with httpclient5.** 30.6 managed httpclient5 5.7 but not the
    httpcore5 5.5.1 it needs, so an application with an older httpcore5 nearer in its tree, such
    as the 5.4.4 `opensearch-java` declares or the one a Spring Boot 4.2.0 import manages, ran
    httpclient 5.7 on it and failed with a `NoSuchMethodError` (the async client of OpenSearch at
    startup). `httpcore5` and `httpcore5-h2` are now managed at 5.5.1.

# version 30.6

## `data-jpa`

*   [FIX] **Filter values cannot span thousands of digits.** A value for a boxed numeric type,
    `BigInteger` and `BigDecimal` included, longer than 1000 characters, or a `BigDecimal` with a
    scale beyond ±1000, is now an `InvalidFilterRequest` (`400`). Before, a value such as
    `1e100000000` in a `NumberCompare` or `InList` filter on a `BigDecimal` property reached the
    database: H2 spent minutes expanding it, the MySQL driver built a 100 MB query, and Postgres
    rejected it as a `500`. Only requests with such values are affected.
*   [FIX] **Fluent queries honour the sort whitelist.** The `Sort` given to `findBy(spec, q -> ...)`
    and `findBy(example, q -> ...)`, through `sortBy` or within the `Pageable` of `page`/`slice`,
    was applied as entity properties with no whitelist check, and sorter names were rejected. It
    now takes sorter names, as every other repository method does, and an entity property that
    is not a sorter is rejected with an `InvalidSortRequest`. Callers sorting fluent queries by
    entity property switch to the sorter name, or mark the order as trusted with
    `JpaSort.unsafe(...)`.
*   [NEW] **`JpaSort.unsafe` orders bypass the whitelist.** An order made with `JpaSort.unsafe`
    is trusted server-side code: every repository method applies it as Spring Data does, and it
    can follow or precede sorter names in the same `Sort`. Before, `findAll(Sort)` and the
    `FilterRequest` methods rejected it.
*   [NEW] **Keyset scrolling.** `WhitelistFilteringRepository.findWindow([base,] filters, sort,
    limit, position)` returns a `Window<T>` by keyset or offset position (decision 0021). The
    `ORDER BY`, the condition and the keys use the same sorter expressions as `findAll`, joins and
    `@FilterTraversal` overrides included, with the id attributes appended as tie-breaker; nulls
    are placed as the database places them. Keys are named by sorter; a position whose keys do
    not match the sort, or do not convert to the sorted types, is an `InvalidSortRequest`, and
    numeric keys are limited as filter values are.

## `data-jpa-web`

*   [NEW] **Window cursors.** `WindowSerializer` writes a `Window` as `{"data":[...],"last":...,
    "next":"<cursor>"}`, and `ScrollPositionArgumentResolver` resolves a `ScrollPosition`
    controller parameter from the `cursor` request parameter, the first window when absent; a
    cursor holding no position is an `InvalidSortRequest` (`400`). Both share a
    `ScrollPositionCodec`, whose `CursorEnvelope` the application chooses: `CursorEnvelope.plain()`
    leaves the cursor readable and editable, an envelope of its own can encrypt it (decision 0021).

## `upstream`

*   [FIX] **`disableDefaultUserAgent` works again.** HttpClient 5.7 made
    `HttpClientBuilder.disableDefaultUserAgent()` a no-op, so `@Upstream.HttpComponents(
    disableDefaultUserAgent = true)` and `HcRequestFactories.Builder.disableDefaultUserAgent()`
    would have sent `Apache-HttpClient/5.7`: the header httpclient adds is now removed again, and a
    `User-Agent` the request sets is kept.
*   [FIX] **`HcSocketStrategies.system()` reads `https.protocols` and `https.cipherSuites` again.**
    HttpClient 5.7 stopped reading them and made its `createSystemDefault()` a synonym of
    `createDefault()`.
*   [DEP] **HttpClient 5.7 changes an upstream may notice.** `HcSocketStrategies.defaults()`, which
    is also what a client with no TLS strategy uses, now follows the `javax.net.ssl.*` system
    properties: with `javax.net.ssl.keyStore` set, it presents that client certificate. A
    `HcSocketStrategies.builder()` with the `CLIENT` or `BOTH` hostname verification policy and
    no hostname verifier now fails at `build()` with an `IllegalArgumentException`, where it
    skipped the client side verification. The default retry strategy waits 1 second before
    retrying a request that failed with an I/O error. Cookies are validated more strictly
    (RFC 6265), and system proxy credentials are no longer sent to the origin server.

## Dependencies

*   [DEP] **Bumped dependencies:** spring framework 7.1.1, spring boot 4.2.1, spring security
    7.2.1, spring data 2026.1.1, micrometer 1.18.1, httpclient5 5.7 (httpcore5 5.5.1),
    libphonenumber 9.0.46, openhtmltopdf 1.2.9.

# version 30.5

## `data-jpa`

*   [NEW] **Filtered slices.** `WhitelistFilteringRepository.findSlice([base,] filters, pageable)`
    returns a `Slice<T>` with the same filters and whitelisted sorters as `findAll(..., Pageable)`,
    without the count query: one row more than the page size is fetched to compute `hasNext()`.
    An unpaged `Pageable` returns every match in one slice.
*   [NEW] **`exists` by filters.** `WhitelistFilteringRepository.exists([base,] filters)` tells
    whether at least one entity matches, with a query stopping at the first matching row instead
    of counting every match.

## `data-jpa-web`

*   [NEW] **`SliceMixin`.** Registered on `Slice.class`, it writes a slice as
    `{"data":[...],"last":false}`, as `PageMixin` does for a page. Registered together with
    `PageMixin`, a `Page` is still written as `{"data":[...],"size":N}`.

# version 30.3

## `metrics`

*   [NEW] **Prometheus metrics module.** `PrometheusMetrics.builder()` builds a
    `PrometheusMeterRegistry` with the JVM and system meters bound, plus HikariCP (`hikari(...)`)
    and hibernate (`hibernate(entityManagerFactory)`, which fails when the statistics are
    disabled) when asked; `PrometheusMetrics.scrape(path, meters)` serves the scrape in the
    negotiated exposition format. `ObservationMetrics.registry(meters)` records observations as
    timers, and `ObservationMetrics.configurer(observations)` observes the requests in the
    security filter chain (another `ServerHttpObservationFilter` left registered would record
    each request twice).
    Nothing is registered by the module: the application calls the factories in its own `@Bean`
    methods (see decision 0020).
    Replacing a hand-written copy of this configuration changes two things: hibernate metrics
    appear where an `ObjectProvider<SessionFactory>` found no bean, and requests rejected by the
    firewall (`400`) are no longer recorded.

## Dependencies

*   [DEP] **Managed versions:** micrometer 1.18.0 (`micrometer-core`,
    `micrometer-registry-prometheus`) and prometheus `prometheus-metrics-exposition-textformats`
    1.10.0, aligned with the ones spring boot 4.2 uses.

# version 30.1

## `upstream`

*   [FIX] **Request parts are sent as multipart again when the endpoint declares no content type.**
    Since 30.0 the `json()` and `xml()` clients registered their mapper as a custom converter,
    ahead of spring's multipart converter, so an endpoint with `@RequestPart` parameters and no
    `contentType = MediaType.MULTIPART_FORM_DATA_VALUE` had its parts written as a single JSON (or
    XML) body. The mappers now sit in spring's JSON and XML slots, after the multipart converter.

## Dependencies
*   [DEP] **Bumped dependencies:** hibernate validator 9.2.0, maven api 3.10.2
    (`downstream-maven-plugin`).

# version 30.0

## `upstream`

*   [BREAKING] **`String` bodies without a charset are UTF-8.** The `json()` and `xml()` clients read
    and write a `String` body whose content type names no charset (e.g. `text/plain`, `text/xml`)
    as UTF-8, where they used ISO-8859-1. Spring Framework 7.1 sets UTF-8 on every converter its
    multipart converter writes parts with, the client's own `String` converter included; the
    clients now declare UTF-8 explicitly instead of inheriting it. An upstream that sends or
    expects ISO-8859-1 must name the charset in the content type.
*   [DEP] **Ported to Spring Framework 7.1.** Url encoded forms and multipart forms are written by
    separate converters, so `json()` and `xml()` register the url encoded one and let spring's
    multipart converter write the parts through the client's converters, its mapper included.
    The clients still have no converter besides the configured ones: since 7.1 a `RestClient`
    registers spring's defaults unless told not to, which would have let a `json()` client read
    an xml response with a default mapper.
*   [BREAKING] **The response error handlers reach the `RestClient` as one error handler.** Spring
    Framework 7.1 deprecates `ResponseErrorHandler` for removal, and its replacement decides from
    the status code alone, while `@Upstream.ErrorOnResponse` looks at the whole response: the
    handlers are now consulted, in the same order and with the same first-claim-wins rule, by a
    single `ErrorHandlerChainAdapter`. `ScopeHandler.adapt(UpstreamResponseErrorHandler)` is
    replaced by `adaptErrorHandlers(List)`, and `ResponseErrorHandlerAdapter` by
    `ErrorHandlerChainAdapter`; `UpstreamResponseErrorHandler` is unchanged.

## Dependencies
*   [DEP] **Bumped dependencies:** spring framework 7.1.0, spring boot 4.2.0, spring security
    7.2.0, spring data 2026.0.3.

# version 29.1

## `downstream-maven-plugin`

*   [FIX] **A server war as plugin dependency generates again.** Since 28.5 (ClassGraph 6) a war on
    the plugin's classpath contributed no class: ClassGraph 6 no longer reads `WEB-INF/classes` as
    a package root, and the plugin's class loader never did, so the setup the readme shows
    discovered no endpoint and generated nothing, the build failing only later, when the client
    code did not compile. A war is now read in place from its `WEB-INF/classes`, alongside the
    dependencies its pom declares, `provided` ones included, which the plugin resolves through the
    build's repository session (offline mode, mirrors and reactor included) since Maven resolves
    none for a war. The generated sources are the same 28.4 produced.
*   [FIX] **A server not packaged yet is generated with its dependencies.** In a reactor build
    stopping before `package` (e.g. `mvn test-compile`), the war dependency is its directory of
    classes, which Maven puts on the plugin's class loader without any of its dependencies: a
    server class using a dependency's type in a signature (e.g. a `MultipartFile` parameter) failed
    the generation with a missing class, in 28.4 as well. The server classes are now loaded with
    their dependencies, ahead of the plugin's class loader.
*   [BREAKING] **The generation fails when no endpoint is found.** Finding no `@Downstream.Method`
    for the client, typically because the server is not a dependency of the plugin, generated
    nothing and let the build go on; it now fails with a message saying where the server goes.

# version 29.0

## `optionfactory-spring-bom` and `optionfactory-spring-dependencies`

*   [BREAKING] **`optionfactory-spring-bom` manages the optionfactory-spring modules only.** It no
    longer inherits the reactor's parent, so importing it no longer brings the versions of the
    third-party dependencies (Spring, Jackson, Hibernate, Tomcat, the JDBC drivers, JUnit and the
    others): an application declaring one of them without a version fails to build with
    `dependencies.dependency.version is missing`. To keep the whole stack aligned with one import,
    import `optionfactory-spring-dependencies` instead; to manage the third-party versions on your
    own, keep importing `optionfactory-spring-bom` and state them.
*   [NEW] **`optionfactory-spring-dependencies`: the modules and the third-party dependencies they
    are built and tested with.** It extends `optionfactory-spring-bom`, imports the Spring
    Framework, Spring Security, Spring Data and Jackson BOMs and manages the rest of the platform
    (0004): one import aligns the whole stack, as `optionfactory-spring-bom` did up to 28.x.

    ```xml
    <dependency>
        <groupId>net.optionfactory.spring</groupId>
        <artifactId>optionfactory-spring-dependencies</artifactId>
        <version>29.0</version>
        <type>pom</type>
        <scope>import</scope>
    </dependency>
    ```
*   [BREAKING] **The BOMs no longer impose scopes, nor versions the library only builds with.** Up to
    28.x importing the BOM forced the `test` scope on `junit-jupiter`, `junit-platform-launcher` and
    `hamcrest`, transitive dependencies included, and the `provided` scope on
    `jakarta.servlet-api`; it also managed `hamcrest`, `json-path`, `junit-platform-launcher` and
    `jakarta.xml.soap-api`, which the library only uses to build itself. Neither BOM declares a
    scope now, and the build-only versions stay in the reactor's parent (`jakarta.xml.soap-api`,
    unused, is gone). The break is silent: a `jakarta.servlet-api` declared without a scope is now
    a `compile` dependency and ends up in the war, and a test library declared without a scope ends
    up on the runtime classpath. Declare the scopes explicitly: `provided` for the servlet api,
    `test` for JUnit and the other test libraries.

## `problems`

*   [BREAKING] **`Problem` is a record.** Its public mutable fields are gone: read them with the
    accessors `type()`, `context()`, `reason()` and `details()`, and build changed copies with
    `withContext`, `withReason` and `withDetails`. Two problems are now equal when their components
    are, no longer only when they are the same instance. The factories are unchanged. Serialized,
    a problem's properties now come in component order, `type`, `context`, `reason`, `details`,
    instead of alphabetically.

## `problems-web`

*   [BREAKING] **Transformers no longer rewrite problems in place.** `OmitDetails`, the localization of
    a `Failure`'s reasons and `UpstreamProblems.MapContext` answer with new problems, leaving those
    they were given unchanged: a `Failure`'s own problems are no longer localized after it is
    answered. A custom `FailureTransformer` that modified problems in place must return a new
    `HttpStatusAndProblems` with copies instead.

# version 28.5

## `downstream-maven-plugin`

*   [DEP] **Ported to ClassGraph 6: the plugin now needs JDK 25 to run.** ClassGraph 6 is compiled
    for Java 25, so a Maven running on an older JDK fails to load the plugin with an
    `UnsupportedClassVersionError`, consistently with the platform policy (JDK 25 first, JDK 21 best
    effort). The scan reads the same classes as before: the plugin's class loader and its parents,
    with class, method and annotation info enabled explicitly since ClassGraph 6 no longer enables
    them implicitly. ClassGraph no longer loads classes, so `Endpoints.discover(ScanResult,
    ClassLoader)` now takes the class loader the scan read, and loads the classes with it without
    initializing them.

## Dependencies
*   [DEP] **Bumped dependencies:** tomcat 11.0.27, httpclient5 5.6.5, libphonenumber 9.0.41,
    postgresql 42.7.14, openhtmltopdf 1.1.97, javapoet 0.21.0 and classgraph 6.0.0
    (downstream-maven-plugin), central-publishing-maven-plugin 0.12.0.

# version 28.4

## `upstream`

*   [FIX] **Endpoints take type-level annotations from their own interface hierarchy only.** Since
    28.2 the type-level lookup of `@Upstream.Logging`, `@Upstream.AlertOnResponse`,
    `@Upstream.AlertOnRemotingError` and `@Upstream.ErrorOnResponse` started from the proxied
    interface and walked all of its super-interfaces: proxying `interface C extends A, B` gave the
    endpoints declared in `B` the annotations of `A` whenever `C` had none, ahead of `B`'s own (e.g.
    `A`'s larger logging limits, or `A`'s `ErrorOnResponse` failing `B`'s calls); likewise, proxying
    `interface C extends A, B` where `B extends A` gave `B`'s endpoints `A`'s annotations instead of
    `B`'s own. The lookup now runs in two passes, breadth first: the proxied interface and the ones
    between it and the declaring interface, which override what they inherit, then the declaring
    interface's own hierarchy. Interfaces unrelated to the declaring one are never searched.
*   [FIX] **Redeclared methods keep the method-level annotations of the declaration they override.**
    A subinterface redeclaring an endpoint (e.g. `@Override String get();` to narrow its return
    type) kept it as an endpoint, with its `@HttpExchange` and `@Upstream.Endpoint`, but silently
    lost every other method-level annotation of the overridden declaration: `@Upstream.Header`,
    `Cookie`, `QueryParam`, `PathVariable`, `SoapAction`, `Mock`, `Logging`, `AlertOnResponse`,
    `AlertOnRemotingError` and `ErrorOnResponse`. They now come from the most specific declaration
    carrying them, generic overrides included; a redeclaration with its own annotations still
    replaces the inherited ones as a whole. Mock resources inherited this way are resolved next to
    the interface whose declaration carries the `@Upstream.Mock`. `Annotations.declaration`,
    `onMethod` and `onMethodRepeatable` expose the lookup.
*   [FIX] **An endpoint with more than one `@Upstream.Principal` parameter fails the build.** Only
    the first parameter annotated, or whose type is, became the principal; the others were silently
    ignored as principals and, being claimed by the context argument resolver, never sent either:
    such an endpoint could never work as written. `UpstreamBuilder.build()` now rejects it with an
    `IllegalArgumentException` naming the endpoint.

# version 28.3

## All modules

*   [DOC] **Every public type and member has `///` javadoc.** The remaining `/** */` comments were
    converted, inline comments moved into the javadoc or removed, and the docs state contracts,
    failure modes and limitations as the code actually behaves.
*   [DOC] **Architecture decision records.** `docs/decisions` records the choices that constrain the
    whole library: explicit configuration, compile-time breaks for behaviour changes, versioning,
    platform, error format, whitelisted filters and the others.
*   [TEST] **Tests cover the public behaviour of every module**, and every assertion states the
    expected behaviour in its message.

## `upstream`

*   [BREAKING] **Interceptors see the annotated headers, cookies and query params, and
    `DigestAuthenticator` is an interceptor.** `@Upstream.Header`, `Cookie` and `QueryParam` were
    applied after the application's interceptors, and `DigestAuthenticator`, an initializer, ran
    before any interceptor: digests never covered the annotated query params, so every such
    endpoint was rejected, and no interceptor could sign the request as sent. The annotated values
    are now applied first, then the application's interceptors run, then logging and alerts.
    `DigestAuthenticator` implements `UpstreamHttpInterceptor`: register it with
    `.interceptor(...)` instead of `.initializer(...)`, which no longer compiles.
*   [FIX] **A failing alert never fails the upstream call.** An `@Upstream.AlertOnResponse` or
    `@Upstream.AlertOnRemotingError` condition that failed to evaluate (e.g. `#json_path` over a
    body that is not json), or an event publisher that threw, reached the caller in place of the
    response or of the remoting error. They are now logged at `ERROR`, naming the upstream and
    endpoint, no alert is raised, and the call completes as if alerting were not configured.
*   [FIX] **Redacting a header for logging no longer changes the request sent upstream.** The
    headers redactor wrote the replacements into the request's own headers, so with
    `.redact(r -> r.header("Authorization"))` and logging on, the upstream received
    `Authorization: @redacted@` (whatever the headers strategy). The redacted headers are now a copy.
*   [FIX] **Multipart parts are redacted according to their own `Content-Type`.** Every part was
    rendered with the multipart media type, so json, xml and form parts were logged unredacted.
*   [FIX] **Form bodies with media type parameters are redacted.** A body typed
    `application/x-www-form-urlencoded;charset=UTF-8` was logged raw; the match now ignores
    parameters.
*   [FIX] **Json pointer redactions unescape `~0`/`~1` and support the root pointer.** `/a~1b` added
    a field `a~1b` and left `a/b` in clear; `""` threw and the body was logged raw. Now `/a~1b`
    redacts `a/b`, and `""` replaces the whole document.
*   [FIX] **Uri and form redactions keep the original encoding and parameter order.** Redacting
    re-encoded existing escapes (`%20` became `%2520`) and moved the redacted query param to the end
    of the uri; the rest of the query/body is now kept as it is, the redacted param stays in place,
    and the replacement is encoded.
*   [FIX] **`MultipartStrategy.RENDER_RECAP` is honoured.** Parts were always rendered in full; with
    `RENDER_RECAP` each part is now rendered with its headers and its body size (`size: 123B`).
*   [FIX] **Json mock templates evaluate the fields kept by `#if` and support directives outside
    arrays.** A true `#if` emitted the remaining fields unevaluated; a false `#if` at the root or as a
    field value, and an `#each` as a field value, threw `NullPointerException`. Now a false `#if`
    drops its field (renders `null` at the root) and `#each` renders an array.
*   [FIX] **Request values transformers keep the api version and the body value type.**
    `HttpRequestValuesTransformer.valuesBuilder` dropped both, so every endpoint using
    `@Upstream.PathVariable` lost them.
*   [FIX] **`toString()` works on upstream clients.** It threw `NullPointerException`; it now returns
    `upstream client <interface>`, and other non-endpoint methods fail with `IllegalStateException`.
*   [FIX] **A mock `Content-Type` overrides `@Upstream.Mock.DefaultContentType`.** A `Content-Type`
    from the `.headers` resource or from `@Upstream.Mock(headers)` was added after the default one,
    and `getContentType()` returned the default. Invoking a mocked endpoint without `@Upstream.Mock`
    now fails with a `RestClientException` naming it (and is warned about at build) instead of a
    `NullPointerException`.
*   [FIX] **An empty SOAP body is reported as not readable.** An envelope with an empty
    `<soap:Body/>` threw `NullPointerException` instead of `HttpMessageNotReadableException`.
*   [FIX] **`@Upstream.HttpComponents.maxConnectionsType` and `maxConnectionsPerRouteType` are
    honored.** `maxConnections` and `maxConnectionsPerRoute` were always evaluated as SpEL
    expressions, whatever type was declared, so `TEMPLATED` values failed the build and `STATIC`
    ones were evaluated anyway. Both attributes now default to `EXPRESSION`, so clients that never set
    them behave as before.
*   [FIX] **`@Upstream.ErrorOnResponse` listing `CLIENT_ERROR` or `SERVER_ERROR` provides the reason of
    a matching `4xx`/`5xx` response.** The built-in status handler ran first and claimed every error
    status, so those annotations could never fire and the reason was always the status (e.g. `404 Not
    Found`). The annotation handler now runs before it; responses no annotation matches, and clients
    that never declared an error series, still get the status as reason.
*   [FIX] **`@Upstream.ErrorOnResponse` can be repeated on an interface.** Its container targeted
    methods only, so repeating the annotation on a type did not compile, although a single one was
    accepted there.
*   [FIX] **An exception thrown by an alert condition or publisher is not a remoting error.** It
    went through the `@Upstream.AlertOnRemotingError` handling, possibly raising a remoting alert
    (or publishing twice); see the entry above for what happens to it now. Remoting errors are
    timestamped with the client clock (`UpstreamBuilder#clock`) instead of the system clock.
*   [FIX] **The elapsed time logged for a failed exchange is measured with the client clock.** It was
    computed from the request timestamp (client clock) to `Instant.now()`, so it was wrong for clients
    built with a non-system `UpstreamBuilder#clock`.
*   [FIX] **`DigestAuth` rejects a challenge without `realm` or `nonce` with an
    `IllegalStateException` naming the missing parameter.** It used to fail with a
    `NullPointerException`.
*   [FIX] **Variables set on an `UpstreamBuilder` after `build()` no longer change the clients already
    built.** `Expressions` kept a reference to the builder's variable map instead of copying it.

## `authentication-tokens`

*   [BREAKING] **A custom token processor is registered on its own header and scheme.**
    `processor(TokenProcessor)` registered no header with the filter, so a custom processor only saw
    tokens on headers some other configuration registered, and never ran on its own. It is now
    `processor(headerName, authScheme, processor)`: the header is searched, the processor sees the
    tokens found there only, and one shadowed by a strict static token fails at startup.
*   [BREAKING] **`JweAuthenticationConfigurer.match(Match)` is `matchToken(Match)`**, as on
    `JwsAuthenticationConfigurer` and as the configurer's own `matchToken(JweMatcher)`.
*   [FIX] **A strict static token that shadows other configurations fails the security chain
    build.** `bearerStrict`/`tokenStrict` reject every other token on their header and scheme, and
    the `jws`/`jwe` configurations always run after the static ones, so a JWT configuration, or a
    static token configured later, on the same header and scheme was accepted at startup and then
    never authenticated anything. It is now rejected with an `IllegalStateException` naming the
    header and scheme.
*   [FIX] **A token no longer authenticates the session of the request it arrives with.** The
    filter wrote the token's authentication into the request's existing security context, which,
    for a request with a session, is the very instance stored in the `HttpSession`: the token's
    identity replaced the session's and stuck to it, so later requests on that session were
    authenticated as the token's principal, with its roles, without presenting any token. The
    request now gets a new context holding the token's authentication, and the session keeps its
    own, as documented.
*   [FIX] **`ClaimsPolicy.exact(...)` compares numeric claims by value.** JSON integers are parsed as
    `Long` and decimals as `Double`, and values were compared with `equals`, so
    `exact("level", 1)` (an `Integer`) never matched, and neither did a `Short`, `Byte` or `Float`.
    These are now converted to the `Long` or `Double` they equal; integers still never match
    decimals, so `1` does not match `1.5`.
*   [FIX] **`HttpHeaderAuthenticationFilter` sets the token's authentication on the application's
    `SecurityContextHolderStrategy`.** It wrote to the static `SecurityContextHolder`, so an
    application declaring its own strategy bean never saw the token's authentication in its
    authorization rules, and every token request was rejected. The configurer now gives the filter
    the chain's shared strategy, else the application context's unique `SecurityContextHolderStrategy`
    bean, else `SecurityContextHolder`'s, and the filter has a `setSecurityContextHolderStrategy(...)`.
    Applications without a custom strategy are unaffected.

## `authentication`

*   [FIX] **`PrincipalsConfigurer.principal(...)` returns a `PrincipalsConfigurer<R>`, so mappings
    chain with their types.** The three overloads returned the raw `PrincipalsConfigurer`, so every
    mapping chained after the first was raw: its lambda parameters were `Object` and the replacement
    was not type-checked. Existing code keeps compiling.
*   [FIX] **`Principals.coalescing(...)` coalesces the principal on the application's
    `SecurityContextHolderStrategy`.** The configurer only looked for a strategy shared on the
    chain, which `HttpSecurity` never registers, so it always used `SecurityContextHolder`'s: an
    application declaring its own strategy bean never saw the coalesced principal. The filter now
    uses the chain's shared strategy, else the application context's unique
    `SecurityContextHolderStrategy` bean, else `SecurityContextHolder`'s. Applications without a
    custom strategy are unaffected.

## `authentication-authorization-code`

*   [BREAKING] **`ConfigurableOauth2UserService` no longer takes an `ApplicationEventPublisher`.** The
    parameter was never used; drop it from the constructor call.
*   [FIX] **`ConfigurableOauth2UserService` fails the login with an `OAuth2AuthenticationException`
    when `groups` is not a list of strings.** A `groups` attribute holding a string, or a list with
    anything but strings, threw a `ClassCastException`, which bypassed the login's failure handler.
    It is now an authentication failure with the `invalid_user_info_response` error code.

## `problems`

*   [DOC] **`Failure.forbidden(...)` is answered `400`, by design.** The javadoc of `Failure`,
    `Problem.TYPE_FORBIDDEN` and `FailureProblemsModule` says that a failure's status does not
    depend on its problem types, and that a `403` takes a `@ResponseStatus(FORBIDDEN)` subclass or
    an `AccessDeniedException`.
*   [NEW] **`Problem.TYPE_UNAUTHORIZED` and `Problem.unauthorized(...)`** for a caller that must
    authenticate, next to `TYPE_FORBIDDEN` for one that is not allowed.
*   [FIX] **A `Failure` built by `Failure.Builder` no longer changes when the builder does.** The
    failure shared the builder's list, so problems added after `build()`/`enforce()` appeared in the
    failures already built; each failure now gets its own copy.

## `problems-web`

*   [FIX] **Page errors keep the status of spring's client errors.** `PagesExceptionResolver`
    answered every unmapped exception but `ResponseStatusException` and `RestClientException` with
    `500` and a `WARN` stack trace, so an unknown url (`NoResourceFoundException`), an unsupported
    method or a missing parameter rendered the error page as a server error. Unmapped spring
    `ErrorResponse`s now keep their status, an exception class annotated with `@ResponseStatus` gets
    that status, and `4xx` are logged at `DEBUG`. Mappings without a status still leave the status
    as it is, for redirects.
*   [FIX] **An unclassified exception answered with a `4xx` is a client error.** An exception no
    classifier claims, but that spring answers with a `4xx` (a `TypeMismatchException`) or whose
    class is annotated `@ResponseStatus` with a `4xx` (an application's `NotFound`), got the right
    status but a `SERVER_ERROR` problem, and was logged as an unexpected error, at `ERROR` with a
    stack trace for the annotated ones. It is now a `REQUEST_ERROR` problem logged at `DEBUG`;
    `5xx` statuses are reported and logged as before.
*   [FIX] **An `AccessDeniedException` thrown at an anonymous caller is answered `401`.** The
    built-in classifier answered every `AccessDeniedException` from a `@ResponseBody` handler
    (method security, typically) with a `403`, so anonymous api callers were told they were
    forbidden rather than that they must authenticate. Anonymous callers (no request principal, or
    an anonymous authentication on `SecurityContextHolder`) now get a `401` with an `UNAUTHORIZED`
    problem, in the problems format and never as a login redirect, whatever authentication entry
    point the application configured; authenticated callers keep the `403` with a `FORBIDDEN`
    problem.
*   [FIX] **`RestExceptionResolver` recognizes spring's internal errors again.** It looked for the
    `javax.servlet.error.exception` request attribute, which Spring 7 no longer sets; it now checks
    `RequestDispatcher.ERROR_EXCEPTION` and logs such errors (e.g. `HttpMessageNotWritableException`)
    once, as internal errors of spring, at `WARN`.
*   [FIX] **`@BinaryResponseErrorStatus` on a controller class is honoured.** The annotation targets
    types, but only the method's was read; a class-level annotation now marks every handler of the
    class as a download with its status, and a method annotation still wins.
*   [FIX] **`PagesExceptionResolver` answers each request with its own `ModelAndView`.** Every request
    received the same configured instances, so a change made while rendering one request leaked into
    concurrent and later ones; each resolution now gets a copy. The resolver also copies the
    builder's mappings, so mappings registered after `build()` no longer reach it.

## `validators`

*   [FIX] **`@MultipartFilenameMaxLength` is inclusive.** A filename had to be strictly shorter
    than `value`, so `@MultipartFilenameMaxLength(100)` admitted 99 characters. `value` is now the
    longest filename accepted, and its default goes from `256` to `255`, so the default limit is
    unchanged; an explicit `value` admits one more character than before.
*   [FIX] **`@StrictEmail(message = ...)` now reports the given message.** The violation is raised by
    the composing `@Email`, whose message was fixed, so a custom message was silently ignored; the
    attribute is now propagated with `@OverridesAttribute`. The default message is unchanged.
*   [FIX] **`@MultipartFileContentType` reports an unparseable content type as a violation.** A
    client-sent content type spring could not parse made the validator throw, surfacing as a
    `ValidationException` (HV000028) instead of a constraint violation; it is now invalid.
*   [FIX] **`@PhoneNumber(types = {})` fails with a message naming the problem.** An empty `types`
    can never accept a number; initialization failed with `EnumSet.copyOf`'s "Collection is empty",
    it now fails with "@PhoneNumber must accept at least one type".
*   [FIX] **`ItalianTaxCodes.controlCodePartitaIva` and `controlCodeCodiceFiscale` return empty on
    short or `null` input.** They threw `StringIndexOutOfBoundsException` for values shorter than
    10/15 characters, and `controlCodeCodiceFiscale` a `NullPointerException` for `null`, despite
    returning an `Optional`.

## `data-jpa`

*   [FIX] **Repositories refuse to run outside a transaction, as `MANDATORY` intended.** Repositories
    enabled by `@EnableJpaWhitelistFilteringRepositories` never open their own transactions, and the
    `@Transactional(readOnly = true, propagation = MANDATORY)` on `JpaWhitelistFilteringRepositoryBase`
    meant to require the caller's had no effect, since spring data ignores the base class'
    annotations with default transactions off: reads outside a transaction silently ran on a
    throwaway entity manager, and writes failed deep in the persistence layer. The new default
    `repositoryFactoryBeanClass`, `WhitelistFilteringRepositoryFactoryBean`, makes every repository
    method fail fast with an `IllegalTransactionStateException` naming the repository and method
    when no transaction is active, and the dead annotation is gone. Call repositories from
    transactional services; turning `enableDefaultTransactions` on lifts the check.
*   [FIX] **`@NumberCompare` on a `char` property is rejected when the repository is built.**
    The configuration was accepted, but the value was converted to a `Character` and cast to
    `Number`, so every request carrying a value failed with a `ClassCastException`; it now fails at
    startup with an `InvalidFilterConfiguration`.
*   [FIX] **An empty `operators` (or `TextCompare` `caseSensitivity`) array is reported as an
    `InvalidFilterConfiguration`.** `@NumberCompare`, `@TextCompare`, `@BooleanCompare`,
    `@LocalDateCompare` and `@InstantCompare` failed at startup with an
    `ArrayIndexOutOfBoundsException` that did not name the filter; they now fail with a message
    naming the filter and the empty attribute.
*   [FIX] **`FilterRequest.Builder.build()` returns a request independent of the builder.** The
    request shared the builder's map, so filters added or removed after `build()` showed up in
    requests already built; `build()` now copies the filters.
*   [TEST] **The determinism, folding, text-compare and full-text index tests check what they
    claim.** `DeterministicPredicatesTest` compared `"<criteria>"` with itself and now compares the
    rendered HQL; `AutoTraversalTest` now has a row that only folding excludes; `TextCompareTest`
    has rows each operator must exclude; postgres and example tests no longer rely on unordered
    results; the mysql index tests EXPLAIN the rendered SQL instead of a hand-written predicate; a
    duplicate `CollectionQuantifierTest` case was removed.

## `data-jpa-test`

*   [DOC] **The remaining implementation notes are javadoc.** The inline comments in
    `SharedContainersExtension` and `TransactionalPhasesTestExecutionListener` moved to `///`.

## `pem`

*   [FIX] **The PEM readers never close the stream they are given.** The parser closed a stream
    it read to the end and left open one it failed on, unlike `KeyStore.load` and every JDK reader
    of a caller's stream. The stream now always belongs to the caller; `PemSources` opens and
    closes its own, for when there is no stream to hold.
*   [FIX] **A read failure of a PEM stream now fails the parsing with a `PemException`.** The JavaCC
    token manager took any `IOException` for the end of input, so a keystore could silently load only
    the entries read before the failure; the `IOException` is now the cause of the `PemException`.
*   [FIX] **Every PEM parse failure is now a `PemException`.** A `-----BEGIN -----` line without a
    label failed with `NullPointerException`, base64 of invalid length with `IllegalArgumentException`
    and a malformed PKCS#1 key with `DerException`; they are now wrapped, keeping the cause.
*   [FIX] **`KeyStore.load(null, ...)` on a `PEM` keystore gives an empty keystore.** It failed with
    `NullPointerException`, against the `KeyStore` contract.
*   [FIX] **`KeyStore.getCertificateChain` returns `null` for unknown aliases and trusted
    certificates.** It returned an empty array and a one-element array respectively, against the
    `KeyStoreSpi` contract; key entries are unaffected.
*   [FIX] **The `PemProvider` registration is now at `META-INF/services/java.security.Provider`.** It
    was outside `services/` and therefore ignored, so `security.provider.<n>=PEM` in the JVM security
    properties could not resolve the provider; how to install the provider is now documented.
*   [FIX] **`DerValue` reads UTCTime years 50-99 as 19YY, as X.509 does.** They were read as 20YY;
    `DerWriter.utcTime` now rejects instants outside 1950-2049 with `IllegalArgumentException`
    instead of writing them with the wrong century.
*   [FIX] **`DerValue.bits()` reads BIT STRINGs.** It required an OCTET STRING tag, rejecting actual
    bit strings.
*   [FIX] **`DerValue` accessors check the tag class.** Only the tag number was compared, so an
    implicitly tagged value such as a context specific `[2]` was read as an `INTEGER`.
*   [FIX] **`DerWriter.nul()` returns a new array and `DerWriter.oid` rejects single-arc oids with
    `IllegalArgumentException`.** `nul()` returned a shared mutable array and `oid("1")` threw
    `IndexOutOfBoundsException`; `DerWriter.implicitPrimitive` encodes implicitly tagged primitive
    types, which `implicit` (always constructed) cannot.

## `pdf`

*   [FIX] **`PdfSigner` rejects an unsupported key or an empty certificate chain at construction.**
    They were only detected on each `sign` call, with `IllegalArgumentException` and
    `ArrayIndexOutOfBoundsException`; such a signer could never sign. A signing time outside
    1950-2049, which UTCTime cannot represent, now fails the signing instead of being signed with the
    wrong century.
*   [DOC] **The readme shows the actual signing API.** It showed a `Pkcs7PdfSigner(keystore, alias,
    password)` constructor and a `sign(InputStream, ...)` method that do not exist; it now shows
    `PdfSigner(key, chain)` and `sign(Resource, SignatureInfo)`.

## `email`

*   [FIX] **`CssInliner` names the selector it cannot inline.** A `data-inlined` rule with a
    selector jsoup cannot parse, such as `:hover`, failed the email with jsoup's
    `SelectorParseException`; it is now an `IllegalArgumentException` naming the selector and
    saying to move the rule to a style element without `data-inlined`.
*   [FIX] **`EmailMessage.TemplateEngineFactory.string(mode, ms, dialects...)` registers the given
    dialects.** The dialects were silently ignored, unlike `text()` and `html()`, so custom
    expression objects were unavailable to string templates; they are now added to the engine.
*   [FIX] **A message without an html body builds even when an `HtmlBodyPostprocessor` is
    configured.** The postprocessor was invoked with `null` for text-only messages, so a prototype
    with a `CssInliner` failed every text-only build with a `NullPointerException`; the
    postprocessor is now invoked only when there is an html body.
*   [FIX] **`CssInliner` is thread-safe.** It shared one css parser across calls, resetting its
    document handler each time, so an inliner held by a `Prototype` and used by concurrent threads
    could mix up or lose the inlined rules; each call now uses its own parser.
*   [DOC] **The readme shows the real `CssInliner` API.** It referenced a non-existent `inline(...)`
    method; it now shows `postprocess(...)` and its use as an html body postprocessor.

## `upstream-alerts-email`

*   [DOC] **The readme shows the real `AlertsEmailsSpooler` configuration API.** It showed a removed
    `AlertsEmailsSpooler.bufferedScheduled(paths, ...)` factory; it now shows
    `AlertsEmailsSpooler.builder(paths, ac, ts)...bufferedScheduled(prototype)`.

## `marshaling-jackson`

*   [FIX] **`@Quirks.TemporalFormat` writes `Instant`s, in a configurable zone.** The formatter had
    no zone, so writing an `Instant` always failed with `Unsupported field: YearOfEra`. A new
    `zone` attribute, `UTC` unless given, is the zone `Instant`s are written in; reading, and the
    other types, are unaffected. An unknown zone fails when the serializer is built.
*   [FIX] **`@Quirks.Rename` binds a field or setter property to the fixed name only.** The
    renamed property was added next to the original one, so a field or setter property was read
    from both the fixed name and the java name, while a record component or creator property was
    read from the fixed name only. The java name is now an unknown property for all of them:
    ignored, or rejected with `FAIL_ON_UNKNOWN_PROPERTIES`.
*   [FIX] **`@Quirks.Timestamp` on a property that cannot hold an `Instant` is rejected when the
    (de)serializer is built.** It used to be accepted silently: serializing wrote the property
    without a value (invalid json) and deserializing failed with a cast error. It now throws an
    `IllegalStateException` from `writerFor`/`readerFor`, like the other quirks' placement checks;
    `Instant` and its supertypes (e.g. `Object`) are still accepted.
*   [FIX] **`@Quirks.TemporalFormat` configuration errors fail when the (de)serializer is built.**
    Serialization did not check the property type, so a `String` property failed with a
    `ClassCastException` at every write; it now throws an `IllegalStateException` unless the type
    can hold a `TemporalAccessor`. An invalid pattern surfaced only on first use, as an
    `InvalidDefinitionException`, because jackson's `writerFor`/`readerFor` swallow it; it is now
    an `IllegalStateException` thrown by `writerFor`/`readerFor`.
*   [FIX] **`Quirks.Builder.build()` gives the module a copy of the handlers.** The module shared
    the builder's live list, so a handler added to the builder after `build()` also reached the
    modules already built; it no longer does.

## `marshaling-jaxb`

*   [FIX] **`XsdDecimalToLongCents` reads `xs:decimal` amounts strictly.** It parsed the longest
    number at the start of the value and ignored the rest: `12abc` was 1200 cents, `1,000` was 100,
    `1E2` was accepted, fractions of a cent were truncated and amounts beyond a `long` overflowed,
    while a leading `+` and surrounding whitespace, valid in `xs:decimal`, were rejected. The whole
    value must now match the `xs:decimal` lexical form and be a whole amount of cents within range.
*   [DOC] **The readme lists the adapters that exist.** It listed an `XsdTimeToLocalTime` adapter
    that does not exist, and omitted `money.XsdDecimalToLongCents`.

## `downstream`

*   [FIX] **`@Downstream.Ignore` works on record components and getters.** The annotation did not
    target `RECORD_COMPONENT` nor `METHOD`: on a record component it did nothing, and a getter
    could not be annotated at all. Both now leave the property out of the generated type and
    stop the walk into its type.

## `downstream-maven-plugin`

*   [FIX] **`generate-dtos` references the generated class for parameterized payloads.** A
    `Page<User>` property where `Page` is a payload was generated as the server's `Page` of the
    generated `User`; a generic class translated to a payload, or to a binary `Outer$Inner` name,
    was not resolved either. The raw class now goes through the same mapping as any other class.
*   [FIX] **`generate-ts` maps translation targets to TypeScript.** A target with no TypeScript
    counterpart was emitted verbatim (the readme's own `MultipartFile` → `byte[]` example produced
    `byte[]`); array targets are now mapped component by component (`byte[]` becomes `number[]`).
    A translation targeting an aliased class referenced the simple name of the translated class,
    an undeclared type; it now references the alias.
*   [FIX] **`sourceBasePackage` matches whole package names.** The match was a plain string
    prefix, so `com.example` also collected payloads from `com.examples`; it now matches the
    package and its subpackages only.
*   [DOC] **The readme marks `targetClientName` as required for `generate-ts`**, as the mojo
    always did, and documents `typeAliases`.

## `client-reports`

*   [DOC] **Who can post reports, and what `SameSite` has to do with it.** The javadoc and readme
    state that the endpoint is open by design, that a report carries the principal of the session
    cookie sent with it, and that `SameSite=Lax`/`Strict` session cookies keep other sites from
    posting reports attributed to a visitor, while `SameSite=None` does not.

## `thymeleaf`

*   [FIX] **`Money.parseCents` reads amounts strictly, and `Money` rounds half-up.** Parsing
    ignored trailing text (`12abc` was 1200 cents), did not check grouping (`1.2.3,4` was 12340)
    and truncated fractions of a cent (`1,999` was 199); it now requires a whole amount, grouped
    by thousands or not, with at most two decimals, surrounding spaces aside. Formatting rounded
    half-even, so hiding the cents showed `1234,50` as `1.234`; it now rounds half-up (`1.235`).

## `applications-web-tomcat`

*   [FIX] **`TomcatStartupListener` logs through its own logger.** It logged under the
    `TomcatDefaultsCustomizer` category, so the startup report could not be configured
    separately; it now logs under `TomcatStartupListener`.

# version 28.2

## Dependencies

*   [DEP] **Bumped dependencies:** h2 2.5.252, libphonenumber 9.0.40, openhtmltopdf 1.1.87,
    maven-core/maven-plugin-api 3.10.0 (downstream-maven-plugin).

## `context-web`

*   [DOC] **`EnableCustomWebMvc` says how the locale resolver is chosen.** The custom resolver
    must be named `customLocaleResolver`; a conventionally named `localeResolver` bean is not
    picked up, because `WebMvcConfigurationSupport` already defines a bean with exactly that
    name, so the conventional name either collides or is overridden. The readme states the
    contract, the fallback logs at WARN (naming the expected bean) instead of INFO, the ambiguity
    error lists the conflicting resolvers, and the module gained its first tests covering the
    three branches.

## `client-reports`

*   [FIX] **Reports are received under a servlet context path.** The filter compared the
    configured `reportUri` against `getRequestURI()`, which carries the deployment's context
    path: an application deployed under `/app` silently never received any client error report.
    The comparison now happens against the request path with the context path stripped. The
    body cap also reads at most exactly `maxBodySize` bytes (the previous range copy read one
    byte too many); the larger-than-cap truncation contract is unchanged.

## `authentication-tokens`

*   [FIX] **A rejected or ambiguous token no longer strips authentication established earlier in
    the chain.** `HttpHeaderAuthenticationFilter` called `SecurityContextHolder.clearContext()`
    when a token was rejected and when a request carried more than one of the configured tokens:
    a stale `Authorization` header added by a proxy or extension downgraded an otherwise validly
    authenticated request (session, resource-server, remember-me) to anonymous, silently. A
    failed token now simply contributes no authentication and invalidates nothing, matching the
    documented fall-through contract; ambiguity is announced at WARN, naming headers and schemes,
    never tokens, and rejection at DEBUG.
*   [FIX] **The authentication provider is registered before the shared `AuthenticationManager` is
    built.** `HttpHeaderAuthentication`'s configurer registered its provider in `configure`,
    after `HttpSecurity` had already built the shared `AuthenticationManager` the filter captures:
    it only worked because Spring Security 7.1's `ProviderManager` holds the builder's live,
    mutable provider list. The registration now happens in `init` (the pattern Spring's own
    configurers use), removing the reliance on that undocumented internals detail. Note that an
    application setting its own `http.authenticationManager(...)` never receives configurer-
    registered providers by design; such setups must include the token provider in their own
    manager, as before.

## `authentication-authorization-code`

*   [FIX] **The logout `redirect_uri` never carries the incoming request's query string.**
    `OidcLogoutSuccessHandler` rebuilt the redirect target with `replacePath` only, so the
    query string of the logout request rode into `redirect_uri`: an attacker-chosen query
    landed on the post-logout target (or made the IdP's exact match reject the redirect).
    The target is now exactly scheme, host, port and the configured path, as the handler's
    documentation always stated. Reflecting the request's host remains the documented
    contract, backed by the IdP's exact-match validation.

## `data-jpa-web`

*   [ENH] **Filter requests are bounded.** The `FilterRequestArgumentResolver` accepted any
    number of filters and any number of values per filter: a client could force huge predicate
    trees and IN lists, turning a bad request into a 500 at the database's mercy. Requests are
    now rejected with an `InvalidFilterRequest` (a `400` under `problems-web`) naming the
    offending filter when they exceed 64 filters or 1024 values per filter; both limits are
    configurable through a new constructor.

## `data-jpa-test`

*   [FIX] **`@Nested` test classes get phase transactions for the enclosing instance's lifecycle
    methods.** `TransactionalPhasesTestExecutionListener` detected `@BeforeEach`/`@AfterEach` on
    the test class and its superclasses only, but JUnit also executes the enclosing instance's
    lifecycle methods for `@Nested` classes: those ran untransactioned, failing confusingly
    against repositories that mandate an active transaction. The listener now walks up non-static
    enclosing classes, the same search the shared-container support already used.

## `data-jpa`

*   [FIX] **The `@TextSearch` index tests EXPLAIN the query the filter renders.** The
    expression-index tests ran `EXPLAIN` against hand-written SQL that looked like the predicate:
    they stayed green through any change to the rendered SQL (dialect, escaping, literal
    handling) that stopped matching the index expression. A statement inspector now captures the
    SQL Hibernate actually sends for a repository search and that statement is the one EXPLAINed:
    a rendering change that stops using the index fails the tests. The inspector is registered in
    the psql test configuration only and is inert outside `capture(...)`.
*   [FIX] **`SessionPolicy.clearIf` clears after every mod-th row.** The streaming `findAll`
    counted rows in a `peek` stage, which runs before the callback and started at `-1`: the
    first callback saw `current() == 0` and `0 % mod == 0` cleared the persistence context
    after the very first row, then every `mod` rows. The counter is incremented in the mapper,
    right before the callback: `current()` is now the 1-based row number (code reading it shifts
    by one), `clearIf(mod)` fires exactly on multiples of `mod`. The streaming contract is now
    documented on the interface: consume within the caller's transaction, close the stream to
    release the JDBC scroll, counting assumes linear consumption.
*   [DOC] **The readme says where the sort whitelist applies.** Every `Sort`/`Pageable` reaching a
    `WhitelistFilteringRepository` (FilterRequest endpoints, plain `findAll(Sort)`/`findAll(Pageable)`,
    `Specification` queries) is validated against `@Sortable` names, server-built ones included;
    derived query methods are implemented by query derivation and never pass through the base
    class, so their sorts bypass the whitelist entirely and must not receive client-supplied
    sorts. Both halves were undocumented; the readme now states them.

## `upstream`

*   [FIX] **Non-standard response statuses no longer crash the status handlers.** A proxy or
    server answering with a status outside 100-599 (e.g. 6xx, 999) made
    `UpstreamErrorOnResponseHandler` throw `IllegalArgumentException: No matching constant` from
    `Series.valueOf`, failing the whole request; such statuses now resolve to no series, fall
    through the annotated handlers, and are delivered to the caller as-is.
*   [FIX] **Redaction failures are logged.** When a body's payload did not match its declared
    content type (malformed JSON/XML/form), the redaction silently fell back to rendering the raw
    payload. The fallback stays, by choice, but is now announced by a WARN naming the content
    type and the cause: `ABBREVIATED_REDACTED` degrading to raw on a weird payload is visible in
    logs instead of happening invisibly.
*   [FIX] **Type-level annotations on the proxied subinterface configure inherited endpoints.**
    `Annotations.closest(Method, ...)` searched the declaring interface only: proxying
    `interface B extends A` left `@Upstream.Logging`, `@Upstream.AlertOnResponse`,
    `@Upstream.AlertOnRemotingError` and `@Upstream.ErrorOnResponse` declared on `B` invisible for
    endpoints inherited from `A`, inconsistently with endpoint discovery. The lookup overloads
    now take the proxied interface and search it first; method-level annotations still win.
*   [ENH] **Client-credentials and password grants cache their access token.**
    `OauthClientCredentialsAuthenticator` and `OauthPasswordAuthenticator` executed a full grant
    for every upstream request, doubling traffic to the token endpoint and discarding `expires_in`.
    They now share `OauthAccessTokenCache`: one grant per validity window, retired 60s (default,
    configurable via `refreshMargin`) before the declared `expires_in`; a missing or non-positive
    `expires_in` is cached conservatively for one minute; a token response without a usable
    `access_token` fails fast instead of sending an empty `Bearer`. Both builders gained
    `refreshMargin` and `clock`.
*   [FIX] **Digest authentication signs the actual request.** The authenticator computed the
    digest response over a hard-coded `POST` and the path only: any GET/PUT/DELETE request, and
    any request with a query string, produced a response the server rejected, since RFC 7616
    covers the actual method and the request-target (query included) in A2. `DigestAuthClient`
    gained `authenticate(DigestAuth, HttpMethod, URI)` and the authenticator now passes the
    request's method and target; the old two-argument default method is deprecated and keeps the
    POST behavior. `DigestAuth` also no longer emits `opaque="null"` when the server sends no
    opaque directive.
*   [FIX] **Sub-second HC5 timeouts are no longer truncated to "no timeout".** The request-factory
    builder converted every Duration (connection timeout, socket timeout, connection TTL,
    validate-after-inactivity) with `toSeconds()`: a 900ms timeout became 0 seconds, which in
    socket semantics disables the timeout entirely, and 2.5s silently became 2s. All conversions
    now keep millisecond precision.
*   [FIX] **Streaming responses whose body is never obtained release their connection.**
    `StreamingUpstreamHttpResponse.close()` was a no-op so that RestClient's post-conversion close
    would not kill the stream handed to the caller, but on paths where no converter ever asked for
    the body (interceptor or status-handler failure before conversion, discarded response) nothing
    released the pooled connection, which HC5 then held until pool exhaustion. The response now
    tracks whether a body was obtained and closes the inner response when it never was; once
    obtained, ownership stays with the consumer, exactly as before. Bodies that are obtained and
    then abandoned without closing (Spring's body probe on paths that fail afterwards, discarded
    response bodies) are released by a cleaner once they become unreachable.
*   [FIX] **`@Upstream.QueryParam` no longer double-encodes the existing query string.** The
    interceptor rebuilt the request URI with `UriComponentsBuilder.build()`, which treats the
    already-encoded URI (encoding happens in the URI factory, before interceptors run) as raw
    input: every `%` in a pre-existing query value was re-encoded to `%25`, so adding a single
    query param corrupted the rest of the query. The builder now treats components as encoded and
    the added keys/values are encoded once, with query-param rules.

## `downstream-maven-plugin`

*   [FIX] **`outputStyleOverrides` generates the overridden style again.** The emitter computed the
    per-dto style (`useClasses`) to choose between a class and a record builder, but then branched on
    the global `outputStyle` when emitting members: a dto overridden to `CLASSES` under a `RECORDS`
    default got a record constructor on a class builder, and one overridden to `RECORDS` under a
    `CLASSES` default got public instance fields on a record builder; both crashed code generation.
    Every override now produces the style it names.

## `localized-enums`

*   [FIX] **An enum whose constants have bodies no longer breaks the scan.** The category was read from
    the annotation of `enumValue.getClass()`, which for a constant with a body is an anonymous subclass
    carrying no annotation, so `ResourceBundleEnumsLocalizationService` threw a `NullPointerException`
    at construction as soon as such an enum was annotated anywhere under the scanned package. It reads
    the declaring class now. `values(Class, Locale)` also accepts an enum that is not annotated, using
    its simple name as the category, where it threw the same exception.
*   [DOC] **The readme matches the api.** The configuration example used a constructor that does not
    exist and the Thymeleaf one a `#enums.describe` function that does not exist; it now documents the
    bundle keys, the scanned root, the resolution modes and the four dialect functions.

# version 28.1

## Dependencies

*   [DEP] **Bumped dependencies:** jackson 3.2.3, slf4j 2.0.20, classgraph 4.8.196.

# version 28.0

## `data-jpa`

*   [ENH] **Rejected filter and sort requests say what was rejected, in terms safe to show the
    client.** `InvalidFilterRequest` and `InvalidSortRequest` expose `filter`/`sorter` — the name the
    client sent — and `reason`, phrased in terms of the client's request. Their message still names the
    entity (`in filter byDate@Pet: …`), which is useful in a log but is exactly what the name-based
    contract keeps private, so anything answering a client should use the fields rather than the
    message. See `problems-web`'s `DataJpaProblemsModule`.
*   [FIX] **A join-type conflict between two declarations is a configuration error, not a bad
    request.** `Filters.path` reported two traversals disagreeing on the join type of the same hop as an
    `InvalidFilterRequest`, i.e. as the client's fault, with a reason naming the entity's attribute. No
    request can fix it, so it is now an `InvalidFilterConfiguration`. Only custom filters passing
    hand-built traversals could ever reach it: join types of the built-in filters come from
    `@FilterTraversal`, resolved per path, and cannot disagree. The check stays at request time, the
    only point where a hand-built traversal is visible, and its message now names both the existing and
    the requested join type.
*   [BREAKING] **Streaming `findAll` now requires an explicit `SessionPolicy.Mode`.** The
    `findAll(base, filters, sort, fetchSize, BiFunction)` overloads are gone: policy-based streaming
    call sites must state `SessionPolicy.Mode.DEFAULT` (managed, mutable entities, dirty-checked —
    today's behavior) or `SessionPolicy.Mode.READ_ONLY` explicitly, so the cheaper mode is a choice
    rather than a discovery problem.
*   [NEW] **Opt-in read-only streaming.** `Mode.READ_ONLY` sets Hibernate's per-query read-only hint
    on the streaming query: no dirty-check snapshot is kept (roughly halving persistence-context
    memory per entity) and mutations made by the callback are silently ignored at flush. The hint
    scopes to the entities this query loads, never the rest of the caller's transaction, and
    entities still accumulate until evicted — `SessionPolicy.detaching` per row or bulk
    `clear()`/`clearIf(n)` remain the tools for that. A `Function`-based shorthand
    (`findAll(base, filters, sort, fetchSize, mapper)`) compiles to `READ_ONLY` plus automatic
    detach right after mapping, so pure entity-to-DTO streams need no session management at all;
    the mapper must not retain the entity for lazy access after returning.
*   [FIX] **A malformed filter value is now always an `InvalidFilterRequest`.** The library was
    meticulous about whitelisting names and careless about what it threw when a whitelisted filter got
    a value it could not parse, letting the underlying parser's exception escape. Two of those are not
    even `IllegalArgumentException`s — `DateTimeParseException` and `StringIndexOutOfBoundsException` —
    so an application mapping by exception type answered a malformed date with a server error rather
    than a bad request, from the very component whose job is validating client input. Every conversion
    of a request value now reports `InvalidFilterRequest`, naming the filter, the value and the target
    type: `@LocalDateCompare` and `@InstantCompare` (all four formats) on unparseable text,
    `Values.convert` on any numeric conversion, and a `char` property on a value that is not exactly
    one character (previously an empty value threw `StringIndexOutOfBoundsException` from
    `charAt(0)`). `@TextCompare` parsed its operator through `Filters.parseEnum` and its case
    sensitivity through a raw `valueOf` one line below, so an unknown mode produced `No enum constant`
    instead of the library's own message; both now go through the same path. The typed `FilterRequest`
    builders take a `LocalDate`, an `Instant` or a `Number` and so were never able to express these
    values: they arrive from the wire, which is where the new tests put them.
*   [BREAKING] **Filtering across a collection is now quantified, and the `EXISTS` is genuinely
    correlated.** A filter path crossing a collection asks something about the row's elements, which is
    two independent questions: the condition, and whether *some* element must satisfy it or *none*.
    Only the first was expressible, so negation was written as `ANY` over a negated operator — and the
    empty-collection case was patched by outer-joining inside the subquery, which made a row with no
    elements match whenever that particular operator's SQL happened to tolerate `NULL`. The result
    depended on the operator rather than on the filter: `tags.label NEQ 'x'` returned rows with no tags
    *and* rows having both an `x` and a `y` tag, and `tags.label EQ null` — "has an element whose label
    is null" — returned rows with no elements at all, which is simply a wrong row.
    Every path-based filter annotation now takes `match`: `Match.ANY` (the default, `EXISTS`) keeps a
    row when at least one element satisfies the condition, `Match.NONE` (`NOT EXISTS`) keeps it when
    none does. A filter meaning "without a tag x" is declared `match = NONE` over the condition `EQ x`,
    never `ANY` over `NEQ x`, and the two partition the rows the way a filter widget implies. The
    quantifier is part of a subquery group's identity: filters sharing one are folded as before (one
    element must satisfy every condition), filters disagreeing on it get a subquery each, so there is
    nothing to reconcile. `Match` lives on the filter, not on `@FilterTraversal`, because the same
    collection routinely carries both a "with" and a "without" filter; `@TextSearch` and `@Sortable`
    have no quantifier, neither accepting a collection-crossing path. `match = NONE` on a path without
    a collection is rejected when the repository is built, rather than ignored: with nothing to
    quantify over, the annotation would state the opposite of what the filter does.
    **A filter crossing a collection must state its quantifier, or the repository fails to build.**
    Rows whose collection is empty no longer match an `ANY` filter, whatever the operator, so the same
    filter can return different rows than before; rather than change them silently, `match` defaults
    to `Match.UNSTATED`, which is rejected with an `InvalidFilterConfiguration` naming the filter on a
    path crossing a collection, and accepted on one crossing none. Filters that cross no collection
    need no change. For each rejected filter: one used only with positive operators states
    `match = Match.ANY` and returns what it always did; one used with `NEQ` or a null value was relying
    on the old shape, and `match = Match.NONE` over the positive condition is almost certainly what it
    meant. Custom filters get the same check: the three-argument `Filters.traversal(entity, name, path)`
    states no quantifier and is rejected on a collection-crossing path, so such a filter moves to
    `Filters.traversal(entity, name, path, match)`.
    The subquery now correlates the row instead of selecting the root table a second time
    (`exists(select 1 from tag t where t.pet_id = p.id and ...)`), so the root is read once. A path
    crossing a singular association before the collection still joins the root inside the subquery,
    since an outer join cannot hang off a correlated row; declare that hop
    `@FilterTraversal(joinType = INNER)` to avoid it. The join into the collection is always `INNER`,
    an outer join there being vacuously true, so a `joinType` on a plural hop is now ignored — as it
    already was on an embedded one.
*   [ENH] **An unfiltered `FilterRequest` no longer emits `1=1`.** `WhitelistFilteringSpecificationAdapter`
    returned `builder.and()` over zero predicates, which renders as a `1=1` restriction; it now returns
    `null`, the `Specification` contract's "unrestricted", so the where clause is dropped entirely and a
    filtered finder called with no filters emits exactly what the plain `JpaRepository` finder does. SPI
    callers invoking the adapter directly must accept a `null` predicate (`CriteriaQuery.where(null)` is
    fine; a hand-rolled `builder.and(mine, theirs)` is not).
*   [ENH] **The emitted predicates no longer depend on map iteration order.** Requested filters are now
    visited in filter-name order and subquery groups are held in a `TreeMap`, so the same logical request
    always renders the same SQL text. Isolated subquery groups (`@FilterTraversal(reuse = false)`) are
    keyed by path and filter name instead of a `UUID` minted at startup: the token is still unique per
    filter, but it is now stable across restarts and across nodes, so a database can keep reusing the
    cached plan for those queries. `AND` is commutative, so no result changes.
*   [DOC] **Indexing case-insensitive comparisons.** The readme now spells out that `IGNORE_CASE` with
    `EQ`/`NEQ`/ranges/`BETWEEN` compares `lower(column)` and needs a functional index on that expression,
    while `CONTAINS`/`STARTS_WITH`/`ENDS_WITH` render as `ILIKE` and are served by a `pg_trgm` GIN index.
*   [BREAKING] **`@Sortable` paths are now resolved through the filters' traversal engine, and
    collection-crossing paths are rejected at startup.** Sorting used to hand the whitelisted path
    straight to spring's `QueryUtils`, which walks it with its own join logic: none of the traversal
    rules that keep filtering safe applied. A `@Sortable` whose path crossed a collection was
    accepted silently and rendered as a join from the root, multiplying rows — and since the `LIMIT`
    then counts joined rows while the count query counts entities, pages came back short, some
    entities repeated across pages and others never appeared at all (measured on 20 parents with 3
    children each, pages of 10: 15 distinct entities over 3 pages, 5 of them twice). An `ORDER BY`
    has to name an expression of the selected row, so a plural hop cannot be folded into an `EXISTS`
    the way a filter's is: such paths are now rejected with `InvalidSortConfiguration` when the
    repository is built. Sort the child entity, or map an aggregate, instead. Singular paths are
    navigated with `Filters.path` like a filter's, so a filter and a sorter on the same association
    provably share one join and `@FilterTraversal` overrides apply to both. `@Sortable` paths also
    get the startup validation filters always had: an unresolvable path fails when the repository is
    built rather than on the first request that uses that sorter. `Sort.Order`'s `ignoreCase` and
    null handling keep working as before. Path syntax is now the metamodel dot-notation filters use,
    so spring `PropertyPath` spellings that were never valid for a filter (e.g. camel-cased
    `ownerName` for `owner.name`) now fail at startup. One shape gets a join it did not have:
    `@Sortable(path = "owner.id")` now renders `left join owner ... order by owner.id` where spring
    used the `owner_id` foreign key column already on the root table — matching what a filter on the
    same path has always emitted. SPI: `Repositories.allowedSorters` returns
    `Map<String, Filters.Traversal>` instead of `Map<String, String>`, and
    `Sorters.validateAndTransform` is replaced by `Sorters.traversal` (startup) and
    `Sorters.orders`/`Sorters.order` (request time).
*   [NEW] **`@TextSearch`: full-text search filter for postgres and mysql/mariadb.** Searches a document
    composed of one or more text `paths` with a client-facing `syntax` and a document `language`.
    `PLAIN` (default) requires every term, no client syntax; `WEBSEARCH` opt-in exposes `"quoted
    phrases"`, `OR` and `-term`; `PHRASE` requires terms adjacent and in order. Those semantics hold
    on every engine; recall does not: postgres normalizes per `language` (the regconfig, so `cats`
    finds `cat`), mysql matches whole words case-folded by collation. Rendering is engine-specific:
    postgres emits `to_tsvector(lang, coalesce(p1,'') || ' ' || coalesce(p2,'')) @@ <query>` (paired
    with a GIN expression index over exactly that expression, since `concat_ws` is unindexable and
    the planner only matches the `@@` operator, not its function form); mysql/mariadb emit
    `MATCH(p1, p2) AGAINST(<query> IN BOOLEAN MODE)` (paired with a `FULLTEXT` index on the same
    columns in the same order; without one the query errors). The engine is chosen from the dialect
    at filter construction via the injected `EntityManagerFactory`: unsupported dialects fail fast
    with `InvalidFilterConfiguration`, and on mysql paths crossing associations are rejected there
    too, since `MATCH()` needs root-table columns, as are path lists longer than 8 (one rendering is
    registered per arity). Collection-crossing paths are rejected at startup on every engine: a
    deliberate, revisitable scope decision — the known design folds each collection group into a
    correlated `EXISTS` component in the adapter, making the document a disjunction of components
    (all terms must match within one component); until that trade is wanted, search the child entity
    or use a `@Filterable` custom filter. Queries are bound as inlined, quote-escaped literals; every
    mysql term is double-quoted so client text can never inject boolean operators. MariaDB dispatches
    through the same engine but is not covered by the test suite, which exercises postgres 18 and
    mysql 8.
    The module's `FunctionContributor` (`TextSearchFunctions`) registers `of_ts_matches` (`@@`) and
    `of_match_against_N` (`MATCH...AGAINST`); additive and inert unless used.
*   [ENH] **Case-insensitive `CONTAINS`/`STARTS_WITH`/`ENDS_WITH` now render as a native `ILIKE`.** `@TextCompare`
    with `IGNORE_CASE` used to compile to `lower(column) like '%value%'`, forcing a per-row `lower()` on the column
    and requiring a functional index on `lower(column)` to be servable. The predicate is now built as a
    case-insensitive Hibernate `ilike`, translated at render time by the dialect: postgres and h2 emit
    `column ilike ? escape '\'`, so plain pg_trgm GIN indexes become usable, while dialects without native
    case-insensitive matching keep the `lower(column) like lower(?)` emulation. `LIKE` wildcard escaping (`%`,
    `_`, `\`) is preserved in every mode, and `IGNORE_CASE` comparison operators (`EQ`, `NEQ`, ranges, `BETWEEN`)
    still compile to `lower()` comparisons.

## `problems-web`

*   [FIX] **A parameter the client got wrong is reported under the name it sent.** A mistyped or invalid
    request parameter, path variable or header was reported with the handler's java parameter name as its
    `context`: `@RequestParam("q") int query` sent `?q=abc` was answered with a field error on `query`, a
    field the client never sent, while a missing `q` was correctly reported as `q`. A mistyped value is now
    reported under the name spring matched it by, and one failing method validation — spring mvc's own, or a
    `@Validated` controller's through a `MethodValidationPostProcessor` — under the name declared on its
    `@RequestParam`, `@PathVariable`, `@RequestHeader`, `@CookieValue`, `@MatrixVariable` or `@RequestPart`,
    falling back to the java name for a parameter without one. Where the two names already coincided,
    nothing changes. A violation in a bean the handler calls keeps its java path, since it is not about the
    request: the violated method is now matched against the handler's before its parameters are renamed,
    which also stops a service's parameter being dropped from its path when it merely shared its name with
    the handler's request body parameter.
*   [FIX] **A client error is no longer logged as a warning.** `RestExceptionResolver` extends spring's
    `DefaultHandlerExceptionResolver`, whose constructor enables a warn log category, so every exception it
    resolved — a `Failure`, a failed validation, a missing parameter — also logged a `Resolved [...]` line
    at `WARN`, next to the resolver's own `DEBUG` line for client errors. That category is now disabled:
    client errors are logged at `DEBUG` only, and unexpected errors keep being logged at `ERROR` or `WARN`,
    with their stack trace, by the resolver itself. Anything monitoring those `WARN` lines stops seeing
    client errors.
*   [ENH] **Spring's other standard errors are answered as what they are.** An unsupported request body
    type, a response type the client does not accept, a missing request header and spring's other
    exceptions implementing `ErrorResponse` reached the resolver's fallback: the status was right, but the
    problem was a `SERVER_ERROR` without a reason, logged as an unexpected error. The built-in
    `ErrorResponseProblemsModule`, consulted after every other built-in module, answers them with their own
    status and headers — a `415` keeps the `Accept` header listing the supported types — a problem typed
    after the status (`UNSUPPORTED_MEDIA_TYPE`, `NOT_ACCEPTABLE`, `BAD_REQUEST`), as a
    `ResponseStatusException` already was, and, for a client error, spring's detail as the reason,
    localizable through its message code. A server error among them, such as a path variable missing from
    the mapping, has no reason, like the resolver's own server errors, keeps the detail in `details`,
    omitted in production, and still logs a `WARN`. A request for an unsupported method never reaches
    the resolver, since it fails before a handler exists, and spring keeps answering it `405` with an
    `Allow` header.
*   [ENH] **Our modules are registered whenever the library they integrate is on the classpath.** The
    resolver registers, besides the always-on `SpringWebProblemsModule` and `FailureProblemsModule`, each
    of its own modules whose library is present: `DataJpaProblemsModule` with `data-jpa`,
    `UpstreamProblemsModule` with `upstream`, `BeanValidationProblemsModule` with jakarta validation and
    `SpringSecurityProblemsModule` with spring security. A module is only loaded when it is registered, so
    one whose library is missing is never loaded. This is not classpath scanning: only the modules this
    library ships are registered this way, and any other module is still registered with `withModule`.
    It fixes a gap between the two ways of configuring the resolver: `ExceptionResolvers.rest(mapper)`
    registered upstream support but `rest(mapper, customizer)` never did, so an application switching to
    the second form to register a module silently lost `@UpstreamProblems.Forward` and `MapContext`; both
    forms now register the same modules. `withUpstreamTransformer()` and
    `withUpstreamTransformerIfPresent()` are deprecated and do nothing, the first still failing when
    `upstream` is missing. `DataJpaProblemsModule` no longer needs registering; registering it anyway is
    harmless, as the copy registered first answers.
*   [NEW] **`DataJpaProblemsModule`: a filter or sort request `data-jpa` rejects is a `400`.** A
    malformed filter value, an operator outside the whitelist or an unknown filter or sorter name reached
    the resolver as an `InvalidDataAccessApiUsageException` — spring's JPA exception translation rewraps
    every `IllegalArgumentException` leaving a repository — which no built-in case answers: it was logged
    at `ERROR` and answered `500`. Registered by default whenever `data-jpa` is on the classpath, its
    `FilteringExceptionClassifier` finds the rejection in the cause chain and answers `400` with a
    `FIELD_ERROR` problem whose `context` is the filter or sorter name and whose `reason` is phrased in
    terms of the client's request, so neither reveals the entity behind the name; the full message goes
    in `details`, omitted in production. It lives here, in `net.optionfactory.spring.problems.web.datajpa`,
    next to the `upstream` integration: `data-jpa` is an optional dependency of `problems-web`, so
    applications not using it are unaffected and never load these classes, and neither `data-jpa` nor
    `data-jpa-web` depends on `problems-web`.
*   [ENH] **`RestExceptionResolver` is assembled from modules, its own cases included.** The resolver
    answered spring mvc's, bean validation's, spring security's exceptions and `Failure`s from one
    `switch`; each group is now a built-in `ProblemsModule` — `SpringWebProblemsModule`,
    `BeanValidationProblemsModule`, `FailureProblemsModule`, `SpringSecurityProblemsModule` — consulted
    after every classifier an application or library registers, as the defaults: specific before general,
    as with `catch` clauses. A registered classifier can therefore refine a built-in case — answering a
    subclass of `Failure`, `RestClientException`, `ResponseStatusException` or `AccessDeniedException`
    its own way, which built-ins consulted first made impossible — and for the same reason must decline
    every exception it does not own. Built-in modules contribute transformers as well as classifiers;
    theirs run before the application's, so an application's transformer sees the answer the built-ins
    produced, and detail omission still runs last. The resolver is left with what only it can do:
    consulting the classifiers, falling back to spring's defaults and reporting unexpected errors,
    running the transformers and rendering. Answers are unchanged, pinned by a test per built-in case written before
    the move and passing on both sides of it. Two things observably differ: each client error is logged by
    one `DEBUG` line, `Classified failure at <uri>: <problems>`, instead of a case-specific one, and a
    failed upstream call is logged at `WARN` by `SpringWebProblemsModule`'s logger instead of the
    resolver's — worth knowing if you filter logs by logger name. The groups follow the dependency each
    one needs, so that spring security and bean validation can later become optional.
    `ExceptionClassifier.annotatedStatusOr(ex, fallback)` exposes the `@ResponseStatus` lookup the
    built-in cases use, for library classifiers to honour it on their own exceptions.
*   [NEW] **`ExceptionClassifier` and `ProblemsModule`: let another library's exceptions be answered as
    what they are.** An exception the `RestExceptionResolver` has no case for is logged at `ERROR` with a
    stack trace and answered `500`. That is right for a bug, and wrong for a library whose exceptions
    describe a bad request — and the only way around it used to be a dependency between this module and
    that library, in one direction or the other. An `ExceptionClassifier` answers such an exception with a
    status and its problems; a library bundles its classifiers and transformers into a `ProblemsModule`,
    and the application registers it once, with `RestExceptionResolver.Builder#withModule`, so neither
    module depends on the other and the library can later contribute more without the application
    changing its configuration. Classifiers are consulted in registration order, the first not declining
    answering, and before the resolver falls back to reporting an unexpected error; a classified
    exception is logged at `DEBUG`. A classifier that throws is logged at `ERROR`, with the exception it
    was offered attached as suppressed, and skipped for the next one: a bug in a library's classifier
    would otherwise escape the resolver, replacing the exception it failed on with its own and turning
    the request into a container error. A classifier receives an `ExceptionClassifier.Context` — the
    request, response and handler, plus the resolver's message source and locale — so it can localize; a
    parameter object rather than a list of parameters, so it can grow without breaking classifiers
    already written. A
    module contributes classifiers and transformers and nothing else, so it cannot reconfigure the
    resolver: in particular it cannot include details in production, since detail omission runs after
    every transformer, a module's included. `FailureTransformer` could not do a classifier's job: it runs
    after the resolver has classified the exception, by which point an unknown one has already been
    logged as an error.
*   [BREAKING] **`RestExceptionResolver`'s constructor takes the classifiers.** The three-argument
    constructor is replaced by a four-argument one, with the classifiers ahead of the transformers.
    Applications building the resolver through `RestExceptionResolver.builder()` or `ExceptionResolvers`
    are unaffected.

## `data-jpa-web`

*   [FIX] **A `filters` parameter that cannot be read is a rejected filter request.** `FilterRequestArgumentResolver`
    let Jackson's exception escape for a parameter that is not json, or not an object mapping filter names
    to arrays of values, and threw a `NullPointerException` for a `null` parameter or a filter without an
    array: every one was an unexpected error, answered `500`. They are now rejected with an
    `InvalidFilterRequest` naming the parameter — or the filter, for a filter without values — with
    Jackson's exception as its cause, which `problems-web`'s `DataJpaProblemsModule` answers with a
    `400` field error.

## `authentication-tokens`

*   [BREAKING] **An unauthenticated token no longer reveals the token it carries.** `UnauthenticatedToken`
    returned the raw token as its principal, which `toString()` and `getName()` expose — and both are what
    spring, applications and audit listeners on failed-authentication events log — so a rejected or
    mistyped secret ended up in the logs, next to its source address. Its principal is now where the token
    was found, the `HeaderAndScheme`; the token stays available, masked, as the credentials, which is where
    `HttpHeaderAuthenticationProvider` has always read it. `getPrincipal()` is declared to return a
    `HeaderAndScheme`, so code reading it as a `String` stops compiling.
*   [BREAKING] **A JWT's claims are checked against a policy every configuration states.** A `jws(...)`
    or `jwe(...)` configuration that never called `claims(...)` checked `exp` and `nbf` only when the
    token carried them, and neither issuer nor audience, while the default authorities converter turned
    the token's `roles`, `groups` and `scope` into authorities: a token signed by the same key for another
    service, or never expiring, was accepted with the roles it claimed. The policy is now the mandatory
    first argument of `jws(ClaimsPolicy, customizer)` and `jwe(ClaimsPolicy, customizer)`, and of
    `JwsAuthenticationConfigurer.builder(ClaimsPolicy)` and `JweAuthenticationConfigurer.builder(ClaimsPolicy)`:
    the single-argument forms and `builder()` are gone, as are `claims(...)` and `claimsVerifier(...)`
    inside the customizer, so every existing configuration stops compiling rather than changing what it
    accepts at runtime. `ClaimsPolicy.issuer(...)` and `ClaimsPolicy.audience(...)` start a standard
    policy, which requires `exp` and constrains the issuer and/or the audience — it cannot be started
    without one of them; `ClaimsPolicy.permissive()` keeps the previous behaviour, for tokens carrying
    none of these claims, and can still pin the claims they do carry; `ClaimsPolicy.custom(verifier)`
    takes any Nimbus verifier. Migrating:

    ```java
    // before                                        // after
    c.jws(jc -> {                                    c.jws(ClaimsPolicy.issuer("my-issuer").audience("example.com"), jc -> {
        jc.verify(key);                                  jc.verify(key);
        jc.claims(Duration.ofSeconds(60), claims -> {    jc.principal("service-name");
            claims.audience("example.com");          });
            claims.exact("iss", "my-issuer");
        });
        jc.principal("service-name");
    });

    c.jws(jc -> { ... });                            // exactly as before, now stated:
                                                     c.jws(ClaimsPolicy.permissive(), jc -> { ... });
    ```

    A `claims(...)` configuration without `exp` in its required claims accepted tokens without one; its
    standard-policy migration now rejects them, which is the point, while `permissive()` reproduces it.
*   [FIX] **A request carrying two tokens proceeds unauthenticated instead of failing.** When more than
    one configured header held a token, `HttpHeaderAuthenticationFilter` threw a `BadCredentialsException`
    from the filter itself, outside any authentication entry point, so the request ended in a server
    error. It is now treated like a rejected token: neither is authenticated, the security context is
    cleared, and the request goes on to be refused (or served anonymously) by the authorization rules.
*   [FIX] **A `LAX` JWT processor passes a token it rejects on to the next one.** `Match.LAX` was
    meant to let several processors share a header, each trying the token in turn, but a lax processor
    whose signature, decryption or principal check failed ended the search with no authentication, and
    one whose claims check failed rejected the token outright: a second issuer on the same header was
    never reached. Any rejection by a lax processor now moves on to the next processor, and a token is
    rejected only when none accepts it; `STRICT` (the default) still rejects a token it claims without
    consulting later processors, and `SKIP` still leaves it to them. Each JWE processor now decrypts
    its own copy of the token: one that decrypted it and then failed the inner signature left it
    decrypted, and every later processor failed on it. The three modes are documented on `Match`.
*   [FIX] **The token is cut from a header value where its scheme ends.** The filter upper-cased the
    whole value to match the scheme, then cut the token from the original at the scheme's length; a
    character whose upper case is longer (`ß` becomes `SS`) shifted the two apart, and a mangled token
    was authenticated. The scheme is now compared in place, ignoring case, character by character,
    which also stops upper-casing every token on every request.

# version 27.13

## `problems-web`

*   [NEW] **`UndeliverableResponseExceptionResolver`:** declines, ahead of every other resolver, when the client has
    gone or the response is already committed, so the resolvers behind it are never asked to write a response
    that no longer exists. Register it with `ExceptionResolvers.configurer(...).undeliverables()`. A streaming
    endpoint commits its response with its first byte and normally ends because the client navigated away, and
    until now that produced two stack traces per disconnect: `RestExceptionResolver` logged the disconnect as an
    unexpected error and rendered a json problem document, then failed to write it, and the second failure
    escaped `render` where no resolver can catch it and surfaced as a tomcat `ERROR`. A plain `@Controller`
    fared worse, `PagesExceptionResolver` having no applicability test at all and answering a
    `text/event-stream` with an html error page. Disconnects are recognised through spring's
    `DisconnectedClientHelper`, which walks the cause chain and excludes `DataAccessException` and
    `RestClientException`, so a broken pipe to an upstream of ours still reports loudly; a genuine fault on an
    already committed response is still logged at `WARN`, since it cannot be told to the client but is still
    worth knowing.

# version 27.10

## `authentication`

*   [FIX] **An anonymous request no longer needs a principal mapping.** `AuthenticationsCoalescingFilter`
    threw `IllegalStateException: unmappable principal 'anonymousUser'` for spring's anonymous
    authentication unless the application registered a mapping for it, so adding
    `Principals.coalescing(...)` broke every request to a `permitAll` endpoint until that was
    discovered. An anonymous request carries no identity to normalise and is now left as spring made
    it. Registering a mapping for it still works, for applications that do want a guest principal of
    their own type, and an *authenticated* principal that nothing maps is still an
    `IllegalStateException`. That remains a misconfiguration worth failing on.

## `authentication-resource-server`

*   [DOC] **`JwtTokenResolverAdapter` now says what it is for.** It existed undocumented, and the
    reason it exists is not obvious: `BearerTokenAuthenticationFilter` claims every bearer token its
    resolver returns, hands it to the configured `JwtDecoder` and fails the request when the decoder
    cannot verify it, without checking whether another mechanism already authenticated the caller. So
    a resource server sharing the `Authorization` header with `authentication-tokens` rejects the
    static integration tokens and locally signed jws that its neighbour has just accepted. Removing
    the resolver from one application here failed 6 of its 9 authentication tests with
    `JwtDecoderInitializationException`. The class docs now carry that, the caveat that the predicate
    reads an unverified header and must therefore route rather than decide, and a usage example.
    `searchToken` is documented too.

## `authentication-tokens`

*   [FIX] **A schemeless header now matches.** `HeaderAndScheme` composed its matcher as
    `authScheme.toUpperCase().trim() + " "`, so a blank scheme produced `" "` and the filter looked for
    a header value starting with a space -- which a header carrying a bare token never has. Blank
    schemes are now normalised to `""`, for which the filter's existing `startsWith` / `substring`
    logic was already correct. Use `matchHeaderWithoutScheme(header)` on the JWS/JWE configurers, or
    `HeaderAndScheme.schemeless(header)` directly. Motivating case: a frontend that sends a jwt in a
    bare `jwt-auth` header, which previously needed a request-wrapping filter to translate.
*   [FIX] **`HeaderAndScheme` normalises in its constructor**, so every construction path is correct
    rather than only the builders that remembered to normalise. This also fixes direct construction
    with an un-suffixed scheme -- `new HeaderAndScheme("Authorization", "Bearer")` used to match
    nothing, because the matcher compares against an upper-cased value and expects the trailing
    space. Normalisation is idempotent, so already-correct values are unaffected.

# version 27.9

## `upstream-interceptor-jws`

*   [NEW] **`UpstreamJwtBearerGrantAuthenticator`:** signs an assertion (`iss`/`sub`/`aud`/`iat`/`exp`/`jti`/`scope`
    claims, `typ: JWT` header, RS256 by default), exchanges it for an access token at the token endpoint via the
    `upstream` module's `OauthClient`, and attaches the token as the `Authorization: Bearer` header value. The
    access token is cached thread-safely and refreshed 60 seconds (configurable) before the `expires_in` declared
    by the token endpoint. `sub` defaults to `iss` (service accounts) and is overridable for domain-wide
    delegation. This is the flow Google uses for service accounts.
*   [BREAKING] **`UpstreamJwsAuthenticator` accepts asymmetric signers:** the `byte[]`-secret constructor has
    been replaced by a `JWSSigner`-based one (HMAC users pass a `new MACSigner(secret)`), enabling
    RS256/RS384/RS512 and ES256 signatures; a `builder(...)` is also available, and the produced JWTs now carry
    a `typ: JWT` header.

## `upstream`

*   [NEW] **`OauthClient.jwtBearer(assertion)`:** exchanges a signed assertion for an access token using the
    RFC 7523 `urn:ietf:params:oauth:grant-type:jwt-bearer` grant, alongside the existing client_credentials,
    password and authorization_code grants.
*   [ENH] **`StreamHttpMessageConverter`:** the unreachable write path now throws a descriptive
    `UnsupportedOperationException` ("only supports reading, `canWrite()` is permanently false") instead of the
    autogenerated "Not supported yet.".

## `thymeleaf`

*   [NEW] **`VersionedResourceDialect`:** cache-busting attribute processor that appends a version query
    parameter to `href`/`src` attributes so browsers do not serve stale resources across deployments. Register
    it with `engine.addDialect(new VersionedResourceDialect(() -> version))` and annotate the tag with
    `version:append` (or the HTML5-friendly `data-version-append`); `/resource.js` renders as
    `/resource.js?version=xxxx`. An existing query string is extended with `&`, a pre-existing `version`
    parameter is never overridden, and empty attributes are left untouched.

## `upstream-alerts-email`

*   [BREAKING] [NEW] **Alert emails grouped by `EmailMessage.Prototype`:** `AlertsEmailsSpooler` now takes a
    `Function<String, EmailMessage.Prototype>` (resolved from `invocation().endpoint().upstream()`) instead of a
    single fixed prototype, so each integration's failures can be mailed to its own owners instead of everyone
    receiving every alert. The existing behavior is still available as `builder(...).bufferedScheduled(prototype)`
    (every alert to one prototype), alongside the new `bufferedScheduled(prototypeByUpstream)`. The selector must
    be stable (return the same instance per upstream, since prototypes are grouped by identity) and total (a `null`
    or throwing selector drops only its own alert, logged at WARN, not the whole batch).
*   [BREAKING] **Layout template independent of alert template location:** use the new
    `AlertsEmailsSpooler.templateEngine(prefix, messageSource, dialects...)` factory to build the engine: it
    resolves the shipped `alert-layout.html` (also available as `AlertsEmailsSpooler.LAYOUT`) from this module
    while resolving the application's alert templates from any prefix, so alert templates may now live anywhere
    in the classpath and still include `~{alert-layout.html :: alerts(...)}`.

## `client-reports`

*   [BUG] **Unparseable reports no longer fail the request:** `ClientReportFilter.bodyToJson` caught only
    `IOException`, but Jackson 3 signals malformed JSON with the unchecked `JacksonException`, so an unparseable
    (or over-truncated) client error report escaped the filter and produced a server error instead of the
    intended "unparseable report" fallback event. The fallback path is now covered by tests.

## `upstream-interceptor-jws` (test diagnostics)

*   [TEST] **Restored the missing `log4j-slf4j2-impl` test dependency:** test logging was silently disabled and
    `log4j2-test.properties` ignored.

## Test coverage

*   [TEST] **`authentication-tokens`:** header/scheme selector enforcement for JWS/JWE processors (tokens valid
    for one processor must not authenticate via a header/scheme that processor did not select), closing a
    long-standing TODO.
*   [TEST] **New suites** for `upstream-interceptor-spring-oauth2`, `client-reports`,
    `authentication-resource-server`, `thymeleaf` (`Money`, `SingletonDialect`) and `context`
    (`@ApplicationProperties`).

## Dependencies and build

*   [DEP] **Bumped dependencies:** jsoup 1.23.2, libphonenumber 9.0.38, openhtmltopdf (core and pdfbox)
    1.1.83, classgraph 4.8.194.
*   [DEP] **Pinned Maven plugin versions:** core build plugins (clean, jar, surefire 3.5.6, site, resources,
    compiler 3.15.0, source, gpg, javadoc, central-publishing) are now pinned in the parent `pluginManagement`
    for reproducible builds.

# version 27.7

## `data-jpa-test`

*   [NEW] **New test-scoped module for JPA integration tests**, extracted from `data-jpa`'s own test sources:
    *   [NEW] **`@SharedContainer` / `ContainerDefinition`:** Testcontainers shared by every test in the JVM,
        started lazily before the first test class declaring them and stopped once after the last test (JUnit
        root store close). With Spring, the definition's `properties()` are exposed to the test `Environment`
        with `@DynamicPropertySource` precedence via an auto-registered `ContextCustomizerFactory`.
    *   [BREAKING] **`@TransactionalPhases` / `TransactionalPhasesTestExecutionListener`:** moved from `data-jpa`
        test sources, where they were `@PerMethodTransactional` / `PerPhaseTransactionListener` in package
        `net.optionfactory.spring.data.jpa.filtering`, to `net.optionfactory.spring.data.jpa.test`. Runs
        `@BeforeEach`, `@Test` and `@AfterEach` in separate transactions, each committing unless that phase
        throws or marks the transaction rollback-only. Behaviour change: the `@AfterEach` phase used to always
        roll back; it now commits, so cleanup performed there sticks.

# version 27.0

## `data-jpa`: whitelist filtering optimization

This release introduces a massive architectural refinement of the query compilation engine. The framework now
uses the **JPA Metamodel** as a single source of truth to auto-deduce database joining and subquery strategies
dynamically, completely eliminating the need for manual, verbose, string-based filter relationship decorations.

*   [BREAKING] **Removed `@FilterGroup`:** the `@FilterGroup` annotations (`@FilterGroup.Join` and
    `@FilterGroup.Subselect`) have been removed.
*   [BREAKING] **Removed startup join validation:** because relationship paths and subquery boundaries are now
    evaluated and adapted dynamically at runtime based on the JPA Metamodel, the startup check
    `Repositories.validateJoinTypes` has been entirely removed.
*   [ENH] **JPA metamodel-driven auto-deduction (zero-configuration defaults):** the engine inspects the
    structural type of your entity relationships segment-by-segment as it parses dot-notated filter paths:
    *   Singular relationships (`@ManyToOne`, `@OneToOne`): paths crossing singular attributes automatically
        default to an inline `JoinType.LEFT`, so parent entities are not inadvertently dropped from search
        results during negation (`NEQ`) or nullability filtering.
    *   Plural relationships (`@OneToMany`, `@ManyToMany`): paths crossing collection boundaries automatically
        group themselves and execute via an optimized `EXISTS` subquery, protecting queries from
        row-multiplication side effects and keeping Spring Data JPA pagination safe on collections.
    *   Safe structural fallbacks: paths targeting non-association fields (embeddables, records, or Postgres
        JSON columns mapped via `@JdbcTypeCode(SqlTypes.JSON)`) fall back to clean dot-notated object paths
        with zero injected SQL joins.
*   [ENH] **Automatic nested subquery folding:** when traversing deeply nested collections (e.g.
    `departments.employees.name`), the engine defaults to subquery folding (`reuse = true`), merging the nested
    collection predicate inside the parent's ongoing `EXISTS` context. This translates to a semantically unified
    constraint check (e.g. *"find a company that has an IT department containing an employee named John"*)
    without requiring any manual mapping annotations.
*   [NEW] **`@FilterTraversal`** for fine-tuning index paths or segregating complex nested relationship contexts,
    applied directly at the entity root. For most use cases, filtering behaves exactly as intended out of the
    box with zero extra annotations.

    ```java
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @Repeatable(FilterTraversal.List.class)
    public @interface FilterTraversal {
        String path();
        JoinType joinType() default JoinType.LEFT;
        boolean reuse() default true;
    }
    ```

    *   Performance tuning (join customization): path evaluation occurs step-by-step, so for a deep path like
        `"address.state.city.street"` you can force a strict `INNER JOIN` on one specific hop to optimize
        database index alignment, while preceding and trailing hops safely inherit default `LEFT JOIN` rules.

        ```java
        @Entity
        // Overriding the exact graph hop we want to index optimize
        @FilterTraversal(path = "address.state.city", joinType = JoinType.INNER)
        @TextCompare(name = "byStreet", path = "address.state.city.street")
        public class User {
            // ...
        }
        ```

    *   Disabling context folding (isolating subqueries): if you filter across multiple constraints on a
        collection and want them evaluated independently rather than unified together, flip `reuse = false` on
        that path. This splits the relational context, assigning a random `UUID` identifier under the hood to
        force the query adapter to compile a completely standalone, isolated `EXISTS` block.

        ```java
        @Entity
        // Forces each filter on 'leaves' to execute in a standalone, isolated EXISTS clause
        @FilterTraversal(path = "leaves", reuse = false)
        @BooleanCompare(name = "flag1", path = "leaves.flag1")
        @BooleanCompare(name = "flag2", path = "leaves.flag2")
        public class RootEntityWithSubselectFilters {
            // ...
        }
        ```

        * When `reuse = true` (default): generates `WHERE EXISTS (SELECT 1 ... WHERE flag1 = true AND flag2 = true)`.
          This finds root records where a single relation matches both conditions.
        * When `reuse = false`: generates `WHERE EXISTS (SELECT 1 ... WHERE flag1 = true) AND EXISTS (SELECT 1 ... WHERE flag2 = true)`.
          This finds root records where any arbitrary collection items satisfy the filters separately.

# version 26.0

## `email`

*   [BREAKING] **`EmailcheckServerIdentity`** now has a `checkServerIdentity` (defaulting to true).

## `downstream-maven-plugin`

*   [NEW] **Per-class `outputStyle` override:** can now be overridden by configuring `outputStyleOverrides`.

## `upstream-alerts-email`

*   [NEW] **New alert email template:** used email templates can be simplified.

## `data-jpa`

*   [ENH] **Subquery planner:** the filtering engine now acts as a query planner. Multiple filters assigned to a
    reusable subselect context are automatically collected and collapsed into a single optimized
    `EXISTS (SELECT ...)` SQL expression rather than spawning individual independent subqueries. Path navigation
    now maps against entity-declared `@FilterGroup` parameters using a "longest match wins" logic.
*   [BREAKING] **Removed/simplified `QueryMode` and `TraversalType`:** removed legacy internal structures;
    relational strategies are now fully declared via `@FilterGroup` configuration mappings and managed by the
    adapter planner. `TraversalFilter` has been completely stripped of query execution orchestration logic,
    leaving implementations to focus 100% on compiling criteria predicates.
*   [BREAKING] **Annotation configuration:** the `mode()` element has been deleted across all built-in
    whitelist filtering annotations. Classes explicitly specifying a query routing mode on the filter itself
    must remove it and replace it with `@FilterGroup`s:

    ```java
    // old (will not compile)
    @BooleanCompare(name = "flag", path = "leaves.flag", mode = QueryMode.SUBSELECT)
    ```

    ```java
    // new (relational layout is declared once via FilterGroups)
    @FilterGroup.Subselect(prefix = "leaves", reuse = true)
    @BooleanCompare(name = "flag", path = "leaves.flag")
    ```

*   [BREAKING] **`LowercaseUnderscoreSeparatedPhysicalNamingStrategy` removed:** use Hibernate's
    `CamelCaseToUnderscoreNamingStrategy`.
