package net.optionfactory.spring.metrics;

import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import net.optionfactory.spring.metrics.PrometheusMetricsTest.WebConfig;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

@SpringJUnitWebConfig(WebConfig.class)
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
public class PrometheusMetricsTest {

    @org.springframework.context.annotation.Configuration
    @EnableWebMvc
    public static class WebConfig {

        @Bean(destroyMethod = "close")
        public PrometheusMeterRegistry meters() {
            return PrometheusMetrics.builder().build();
        }

        @Bean
        public RouterFunction<ServerResponse> metricsScrape(PrometheusMeterRegistry meters) {
            return PrometheusMetrics.scrape("/actuator/prometheus", meters);
        }
    }

    private final MockMvc mvc;

    public PrometheusMetricsTest(WebApplicationContext context) {
        this.mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    public void scrapeAnswersInThePrometheusTextFormatByDefault() throws Exception {
        final var response = mvc.perform(MockMvcRequestBuilders.get("/actuator/prometheus")).andReturn().getResponse();
        Assertions.assertEquals(200, response.getStatus());
        Assertions.assertTrue(response.getContentType().startsWith("text/plain; version=0.0.4"), response.getContentType());
        Assertions.assertTrue(response.getContentAsString().contains("jvm_memory_used_bytes"), "the JVM metrics are bound");
    }

    @Test
    public void scrapeAnswersInTheNegotiatedFormat() throws Exception {
        final var response = mvc.perform(MockMvcRequestBuilders.get("/actuator/prometheus").header(HttpHeaders.ACCEPT, "application/openmetrics-text; version=1.0.0")).andReturn().getResponse();
        Assertions.assertTrue(response.getContentType().startsWith("application/openmetrics-text"), response.getContentType());
        Assertions.assertTrue(response.getContentAsString().endsWith("# EOF\n"), "the body is in the openmetrics format");
    }

    @Test
    public void scrapeAnswersHead() throws Exception {
        final var response = mvc.perform(MockMvcRequestBuilders.head("/actuator/prometheus")).andReturn().getResponse();
        Assertions.assertEquals(200, response.getStatus());
    }

    @Test
    public void hibernateStatisticsAreBound() {
        try (final var sessionFactory = sessionFactory(true)) {
            final var meters = PrometheusMetrics.builder().hibernate(sessionFactory).build();
            try {
                Assertions.assertTrue(meters.scrape().contains("hibernate_sessions_open_total{entityManagerFactory=\"hibernate\"}"));
            } finally {
                meters.close();
            }
        }
    }

    @Test
    public void hibernateWithStatisticsDisabledIsRejected() {
        try (final var sessionFactory = sessionFactory(false)) {
            final var builder = PrometheusMetrics.builder();
            Assertions.assertThrows(IllegalArgumentException.class, () -> builder.hibernate(sessionFactory));
        }
    }

    private static SessionFactory sessionFactory(boolean statistics) {
        return new Configuration()
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:metrics")
                .setProperty("hibernate.generate_statistics", Boolean.toString(statistics))
                .buildSessionFactory();
    }
}
