# 0020. Metrics are wired by factories the application calls

Status: accepted

## Context

Applications exposing Prometheus metrics copied the same configuration from
spring boot's actuator auto-configurations: a registry with the JVM and system
binders, HikariCP and hibernate binders, an observation registry recording
timers, the http server observation filter, a scrape controller. The copies
drifted: versions pinned by hand, the scrape content type set in one copy only,
the filter registered twice.

Importing boot's metrics auto-configurations, as `@EmbeddedTomcatWebMvcApplication`
imports the tomcat ones, would bring their way of working: binders, handlers
and customizers declared as beans and collected by type, which an application
cannot read from its configuration (0001).

## Decision

The `metrics` module offers factories and no configuration:
`PrometheusMetrics.builder()` and `PrometheusMetrics.scrape(...)`,
`ObservationMetrics.registry(...)` and `ObservationMetrics.configurer(...)`.
The application calls them in its own `@Bean` methods; the only beans are the
ones it declares, each with a visible consumer. Each optional integration is
an explicit builder method (`hikari(...)`, `hibernate(...)`), not a collected
`MeterBinder` bean.

The http server observation filter is added to the security filter chain by a
configurer, not declared as a `Filter` bean that spring boot would add to the
servlet container.

The `RestClient` of upstream clients gets no observation registry: the
`upstream` observation of `UpstreamBuilder.observations(...)` already times
each invocation by upstream, endpoint and alert, and `http.client.requests`
would duplicate it and send trace headers to third parties.

## Consequences

- An application's metrics are read from its configuration classes.
- Binding a new kind of meters needs a builder method, or the application binds
  it itself on the registry.
- Requests that do not go through the security filter chain (firewall
  rejections, `ignoring()`) are not recorded.
