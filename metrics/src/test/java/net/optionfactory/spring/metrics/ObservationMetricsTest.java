package net.optionfactory.spring.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import java.util.concurrent.Callable;
import net.optionfactory.spring.metrics.ObservationMetricsTest.WebConfig;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@SpringJUnitWebConfig(WebConfig.class)
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
public class ObservationMetricsTest {

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    public static class WebConfig {

        @Bean
        public MeterRegistry meters() {
            return new SimpleMeterRegistry();
        }

        @Bean
        public ObservationRegistry observations(MeterRegistry meters) {
            return ObservationMetrics.registry(meters);
        }

        @Bean
        public SecurityFilterChain security(HttpSecurity http, ObservationRegistry observations) {
            http.with(ObservationMetrics.configurer(observations));
            http.authorizeHttpRequests(a -> a
                    .requestMatchers("/private").authenticated()
                    .anyRequest().permitAll());
            return http.build();
        }

        @Bean
        public ItemsController items() {
            return new ItemsController();
        }
    }

    @RestController
    public static class ItemsController {

        @GetMapping("/items/{id}")
        public String item(@PathVariable String id) {
            return id;
        }

        @GetMapping("/later")
        public Callable<String> later() {
            return () -> "done";
        }

        @GetMapping("/private")
        public String secret() {
            return "secret";
        }
    }

    private final WebApplicationContext context;
    private final ObservationRegistry observations;
    private final MeterRegistry meters;

    public ObservationMetricsTest(WebApplicationContext context, ObservationRegistry observations, MeterRegistry meters) {
        this.context = context;
        this.observations = observations;
        this.meters = meters;
    }

    @Test
    public void requestsAreRecordedWithTheirHandlerPattern() throws Exception {
        final var mvc = mvc();
        final var before = count("uri", "/items/{id}");
        mvc.perform(MockMvcRequestBuilders.get("/items/42"));
        Assertions.assertEquals(before + 1, count("uri", "/items/{id}"));
    }

    @Test
    public void requestsRejectedByTheSecurityChainAreRecorded() throws Exception {
        final var mvc = mvc();
        final var before = count("status", "403");
        mvc.perform(MockMvcRequestBuilders.get("/private"));
        Assertions.assertEquals(before + 1, count("status", "403"));
    }

    @Test
    public void asyncRequestsAreRecordedOnce() throws Exception {
        final var mvc = mvc();
        final var before = count("uri", "/later");
        final var started = mvc.perform(MockMvcRequestBuilders.get("/later")).andReturn();
        mvc.perform(MockMvcRequestBuilders.asyncDispatch(started));
        Assertions.assertEquals(before + 1, count("uri", "/later"));
    }

    @Test
    public void filterChainObservationsAreNotRecorded() throws Exception {
        mvc().perform(MockMvcRequestBuilders.get("/items/42"));
        Assertions.assertTrue(meters.find("spring.security.filterchains").meters().isEmpty(), "the per-filter observations of spring security are not recorded");
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private long count(String tag, String value) {
        return meters.find("http.server.requests").tag(tag, value).timers().stream().mapToLong(t -> t.count()).sum();
    }
}
