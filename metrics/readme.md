# optionfactory-spring/metrics

Prometheus metrics: JVM, system, HikariCP and hibernate meters, http requests and other
observations recorded as timers, and the scrape endpoint.

## Maven

```xml
<dependency>
    <groupId>net.optionfactory.spring</groupId>
    <artifactId>metrics</artifactId>
</dependency>
```

HikariCP and hibernate-micrometer are optional: they are on the classpath of an application
that uses them anyway, and `hikari(...)` and `hibernate(...)` need them only when called.

## Usage

Nothing is registered by the module: the application builds each piece in its own `@Bean`
methods.

```java
@Bean(destroyMethod = "close")
public PrometheusMeterRegistry meters(HikariDataSource dataSource, EntityManagerFactory entityManagerFactory) {
    return PrometheusMetrics.builder()
            .hikari(dataSource)
            .hibernate(entityManagerFactory)
            .build();
}

@Bean
public ObservationRegistry observations(MeterRegistry meters) {
    return ObservationMetrics.registry(meters);
}

@Bean
public RouterFunction<ServerResponse> metricsScrape(PrometheusMeterRegistry meters) {
    return PrometheusMetrics.scrape("/actuator/prometheus", meters);
}

@Bean
public SecurityFilterChain security(HttpSecurity http, ObservationRegistry observations) {
    http.with(ObservationMetrics.configurer(observations));
    // who may scrape is decided here, e.g.
    // http.authorizeHttpRequests(a -> a.requestMatchers("/actuator/prometheus").access(...));
    return http.build();
}
```

- `PrometheusMetrics.builder()` always binds the JVM metrics (garbage collection, heap pressure,
  memory, threads, class loading, info, compilation) and the system ones (uptime, processor,
  file descriptors). `hikari(...)` binds the pool metrics of a data source. `hibernate(...)`
  binds the statistics of hibernate: it takes the `EntityManagerFactory`, because a
  `LocalContainerEntityManagerFactoryBean` registers no `SessionFactory` bean, and fails when
  the statistics are disabled (`hibernate.generate_statistics=true` is needed, otherwise no
  hibernate metric is exposed).
- `ObservationMetrics.registry(meters)` records each observation as a timer, except the
  per-filter `spring.security.filterchains` observations of spring security. Spring security
  finds the registry bean by type on its own and records its authentication and authorization
  observations. Give the registry to the other observed components:
  `UpstreamBuilder.observations(...)`, and the scheduled tasks:

  ```java
  @Override
  public void configureTasks(ScheduledTaskRegistrar registrar) {
      registrar.setObservationRegistry(observations);
  }
  ```

- `ObservationMetrics.configurer(observations)` adds a `ServerHttpObservationFilter` to the
  security filter chain, before the chain's own filters, so the requests that go through the
  chain are recorded as `http.server.requests`, the `401`s and `403`s of the chain included.
  Not recorded:
  - requests rejected by spring security's firewall (`400`, e.g. `;jsessionid=` or encoded
    `..` in the path), which happens before the chain;
  - requests excluded with `WebSecurityCustomizer.ignoring()`;
  - requests rejected by a filter the application adds before `DisableEncodeUrlFilter`.

  Do not register another `ServerHttpObservationFilter`: when replacing a hand-written
  configuration, remove its filter bean and any `addFilterBefore(...)` adding it to the chain.
  Both filters would stop the same observation, and every request would be recorded twice, with
  no error.
- `PrometheusMetrics.scrape(path, meters)` answers `GET` and `HEAD` in the exposition format the
  scraper asks for in its `Accept` header, with the matching content type. The route is served
  by the `RouterFunctionMapping` of `@EnableWebMvc` / `@EnableCustomWebMvc`, ahead of the
  `@Controller` mappings.
