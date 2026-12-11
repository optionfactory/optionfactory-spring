package net.optionfactory.spring.metrics;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.metrics.micrometer.MicrometerMetricsTrackerFactory;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.binder.jvm.ClassLoaderMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmCompilationMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmHeapPressureMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmInfoMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics;
import io.micrometer.core.instrument.binder.system.FileDescriptorMetrics;
import io.micrometer.core.instrument.binder.system.ProcessorMetrics;
import io.micrometer.core.instrument.binder.system.UptimeMetrics;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import io.prometheus.metrics.expositionformats.ExpositionFormats;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.hibernate.SessionFactory;
import org.hibernate.orm.micrometer.HibernateMetrics;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.function.RequestPredicates;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

/// Builds the Prometheus registry of an application and serves its scrape.
///
/// ```java
/// @Bean(destroyMethod = "close")
/// public PrometheusMeterRegistry meters(HikariDataSource dataSource, EntityManagerFactory entityManagerFactory) {
///     return PrometheusMetrics.builder()
///             .hikari(dataSource)
///             .hibernate(entityManagerFactory)
///             .build();
/// }
///
/// @Bean
/// public RouterFunction<ServerResponse> metricsScrape(PrometheusMeterRegistry meters) {
///     return PrometheusMetrics.scrape("/actuator/prometheus", meters);
/// }
/// ```
///
/// HikariCP and hibernate-micrometer are optional dependencies: declare the ones whose
/// metrics are bound.
public class PrometheusMetrics {

    /// @return a builder of a registry with the JVM and system metrics bound
    public static Builder builder() {
        return new Builder();
    }

    /// Serves the scrape of the registry at `GET path` (and `HEAD path`), in the exposition
    /// format negotiated with the `Accept` header (the Prometheus text format when there is
    /// none), with that format's content type.
    ///
    /// The route is served by spring mvc's `RouterFunctionMapping`, which `@EnableWebMvc` and
    /// `@EnableCustomWebMvc` register. Who may scrape is up to the security filter chain.
    ///
    /// @param path the path of the scrape, e.g. `/actuator/prometheus`
    /// @param meters the registry scraped
    /// @return the route, to be declared as a bean
    public static RouterFunction<ServerResponse> scrape(String path, PrometheusMeterRegistry meters) {
        final var formats = ExpositionFormats.init();
        return RouterFunctions.route(RequestPredicates.GET(path).or(RequestPredicates.HEAD(path)), request -> {
            final var accept = request.headers().firstHeader(HttpHeaders.ACCEPT);
            return ServerResponse.ok()
                    .header(HttpHeaders.CONTENT_TYPE, formats.findWriter(accept).getContentType())
                    .build((req, res) -> {
                        meters.scrape(res.getOutputStream(), accept);
                        return null;
                    });
        });
    }

    /// Builds a [PrometheusMeterRegistry] with the JVM (garbage collection, heap pressure,
    /// memory, threads, class loading, info, compilation) and system (uptime, processor, file
    /// descriptors) metrics bound. Closing the registry also unregisters the garbage collection
    /// listeners of the JVM metrics.
    public static class Builder {

        private final List<Consumer<MeterRegistry>> bindings = new ArrayList<>();

        private Builder() {
        }

        /// Binds the pool metrics of a HikariCP data source (`hikaricp_*`).
        ///
        /// @param dataSource the data source
        /// @return this builder
        public Builder hikari(HikariDataSource dataSource) {
            bindings.add(HikariBinding.of(dataSource));
            return this;
        }

        /// Binds the statistics of hibernate (`hibernate_*`), tagged
        /// `entityManagerFactory="hibernate"`.
        ///
        /// A `LocalContainerEntityManagerFactoryBean` registers no `SessionFactory` bean: pass
        /// the `EntityManagerFactory`, which is unwrapped. A `SessionFactory` is an
        /// `EntityManagerFactory` too.
        ///
        /// @param entityManagerFactory the hibernate entity manager factory
        /// @return this builder
        /// @throws IllegalArgumentException when the statistics are disabled, so no hibernate
        /// metric would be exposed: enable them with `hibernate.generate_statistics=true`
        public Builder hibernate(EntityManagerFactory entityManagerFactory) {
            bindings.add(HibernateBinding.of(entityManagerFactory));
            return this;
        }

        /// @return the registry, to be closed by the application context (`destroyMethod =
        /// "close"`)
        public PrometheusMeterRegistry build() {
            final var gc = new JvmGcMetrics();
            final var heapPressure = new JvmHeapPressureMetrics();
            final var registry = new ClosingPrometheusMeterRegistry(gc, heapPressure);
            gc.bindTo(registry);
            heapPressure.bindTo(registry);
            new JvmMemoryMetrics().bindTo(registry);
            new JvmThreadMetrics().bindTo(registry);
            new ClassLoaderMetrics().bindTo(registry);
            new JvmInfoMetrics().bindTo(registry);
            new JvmCompilationMetrics().bindTo(registry);
            new UptimeMetrics().bindTo(registry);
            new ProcessorMetrics().bindTo(registry);
            new FileDescriptorMetrics().bindTo(registry);
            bindings.forEach(binding -> binding.accept(registry));
            return registry;
        }
    }

    // HikariCP and hibernate are optional: their code lives in classes of its own, loaded only when
    // the builder method is called. In the Builder, the verifier would load them with the Builder.
    private static class HikariBinding {

        private static Consumer<MeterRegistry> of(HikariDataSource dataSource) {
            return registry -> dataSource.setMetricsTrackerFactory(new MicrometerMetricsTrackerFactory(registry));
        }
    }

    private static class HibernateBinding {

        private static Consumer<MeterRegistry> of(EntityManagerFactory entityManagerFactory) {
            final var sessionFactory = entityManagerFactory.unwrap(SessionFactory.class);
            if (!sessionFactory.getStatistics().isStatisticsEnabled()) {
                throw new IllegalArgumentException("hibernate statistics are disabled, no hibernate metric would be exposed: set hibernate.generate_statistics=true");
            }
            return registry -> new HibernateMetrics(sessionFactory, "hibernate", Tags.empty()).bindTo(registry);
        }
    }

    private static class ClosingPrometheusMeterRegistry extends PrometheusMeterRegistry {

        private final JvmGcMetrics gc;
        private final JvmHeapPressureMetrics heapPressure;

        private ClosingPrometheusMeterRegistry(JvmGcMetrics gc, JvmHeapPressureMetrics heapPressure) {
            super(PrometheusConfig.DEFAULT);
            this.gc = gc;
            this.heapPressure = heapPressure;
        }

        @Override
        public void close() {
            gc.close();
            heapPressure.close();
            super.close();
        }
    }
}
