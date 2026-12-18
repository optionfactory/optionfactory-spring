package net.optionfactory.spring.upstream.hc5;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.optionfactory.spring.upstream.buffering.Buffering;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

public class HcRequestFactoriesUserAgentTest {

    private static List<String> userAgentsSentBy(ClientHttpRequestFactory factory, String userAgent) throws Exception {
        final var received = Collections.synchronizedList(new ArrayList<String>());
        final var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            received.addAll(exchange.getRequestHeaders().getOrDefault("User-Agent", List.of()));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        try {
            final var request = RestClient.builder()
                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                    .requestFactory(factory)
                    .build()
                    .get();
            if (userAgent != null) {
                request.header("User-Agent", userAgent);
            }
            request.retrieve().toBodilessEntity();
            return received;
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void theDefaultUserAgentIsSentUnlessDisabled() throws Exception {
        final var sent = userAgentsSentBy(HcRequestFactories.builder().build(Buffering.UNBUFFERED), null);
        Assertions.assertTrue(sent.size() == 1 && sent.getFirst().startsWith("Apache-HttpClient/"), "without the option httpclient sends its own user agent, got " + sent);
    }

    @Test
    public void aDisabledDefaultUserAgentIsNotSent() throws Exception {
        final var sent = userAgentsSentBy(HcRequestFactories.builder().disableDefaultUserAgent().build(Buffering.UNBUFFERED), null);
        Assertions.assertEquals(List.of(), sent, "no user agent is sent when the default is disabled");
    }

    @Test
    public void aUserAgentSetByTheRequestIsKeptWhenTheDefaultIsDisabled() throws Exception {
        final var sent = userAgentsSentBy(HcRequestFactories.builder().disableDefaultUserAgent().build(Buffering.UNBUFFERED), "payments/1.0");
        Assertions.assertEquals(List.of("payments/1.0"), sent, "the request's own user agent is kept");
    }
}
