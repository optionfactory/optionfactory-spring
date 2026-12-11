package net.optionfactory.spring.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.security.config.annotation.SecurityConfigurerAdapter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.DefaultSecurityFilterChain;
import org.springframework.security.web.session.DisableEncodeUrlFilter;
import org.springframework.web.filter.ServerHttpObservationFilter;

/// Records observations as meters, and observes the http requests.
///
/// ```java
/// @Bean
/// public ObservationRegistry observations(MeterRegistry meters) {
///     return ObservationMetrics.registry(meters);
/// }
///
/// @Bean
/// public SecurityFilterChain security(HttpSecurity http, ObservationRegistry observations) {
///     http.with(ObservationMetrics.configurer(observations));
///     // ...
///     return http.build();
/// }
/// ```
///
/// The registry is the one to give to the other observed components, e.g.
/// `UpstreamBuilder.observations(...)` or the `ScheduledTaskRegistrar` of a
/// `SchedulingConfigurer`. Spring security finds the bean by type on its own, and records its
/// authentication and authorization observations in it.
public class ObservationMetrics {

    /// Creates a registry recording each observation as a timer of the same name, except the
    /// `spring.security.filterchains` observations spring security records for each filter of the
    /// chain, which would multiply the meters of every request.
    ///
    /// @param meters the registry of the timers
    /// @return the observation registry
    public static ObservationRegistry registry(MeterRegistry meters) {
        final var observations = ObservationRegistry.create();
        observations.observationConfig()
                .observationHandler(DefaultMeterObservationHandler.builder(meters).build())
                .observationPredicate((name, context) -> !name.startsWith("spring.security.filterchains"));
        return observations;
    }

    /// @param observations the registry recording the requests
    /// @return a configurer observing the requests that go through the security filter chain
    public static Configurer configurer(ObservationRegistry observations) {
        return new Configurer(observations);
    }

    /// Adds a `ServerHttpObservationFilter` to the security filter chain, before the filters of
    /// the chain itself, so each request is recorded as `http.server.requests`, the ones the chain
    /// rejects (`401`, `403`) included. Filters the application adds before
    /// `DisableEncodeUrlFilter` run before it, and what they reject is not recorded.
    ///
    /// Requests that do not go through the chain are not recorded either: those rejected by the
    /// `HttpFirewall` before it (`400`), and those excluded with
    /// `WebSecurityCustomizer.ignoring()`.
    ///
    /// Do not register another `ServerHttpObservationFilter`, neither as a bean (spring boot adds
    /// `Filter` beans to the servlet container) nor in the chain: both filters would stop the same
    /// observation, and each request would be recorded twice, with no error.
    public static class Configurer extends SecurityConfigurerAdapter<DefaultSecurityFilterChain, HttpSecurity> {

        private final ObservationRegistry observations;

        private Configurer(ObservationRegistry observations) {
            this.observations = observations;
        }

        /// @param http the security builder the filter is added to
        @Override
        public void configure(HttpSecurity http) {
            http.addFilterBefore(new ServerHttpObservationFilter(observations), DisableEncodeUrlFilter.class);
        }
    }
}
