package net.optionfactory.spring.upstream;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.optionfactory.spring.upstream.contexts.InvocationContext;
import net.optionfactory.spring.upstream.contexts.RequestContext;
import net.optionfactory.spring.upstream.contexts.ResponseContext;
import net.optionfactory.spring.upstream.errors.RestClientUpstreamException;
import net.optionfactory.spring.upstream.mocks.MockClientHttpResponse;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.client.RestClientException;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.PostExchange;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

public class UpstreamBuilderTest {

    public interface QueryVarClient {

        @GetExchange("/")
        @Upstream.QueryParam(key = "v", value = "#v")
        Map<String, String> get();
    }

    @Upstream("annotated-name")
    public interface NamedClient {

        @GetExchange("/named/{id}")
        @Upstream.Endpoint("named-endpoint")
        @Upstream.Header(key = "X-Token", value = "#token")
        Map<String, String> call(@PathVariable String id, @Upstream.Principal String principal, @Upstream.Context String context);

        @GetExchange("/unnamed")
        Map<String, String> unnamed();
    }

    @Upstream.Principal
    public record User(String name) {

    }

    public interface TwoPrincipalsClient {

        @GetExchange("/")
        Map<String, String> call(@Upstream.Principal String principal, User user);
    }

    @Upstream
    public interface BlankNameClient {

        @GetExchange("/")
        Map<String, String> call();
    }

    public record Payload(String fooBar) {

    }

    public interface FormsClient {

        @PostExchange(url = "/form", contentType = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
        Map<String, String> form(@RequestParam String fooBar);

        @PostExchange(url = "/multipart", contentType = MediaType.MULTIPART_FORM_DATA_VALUE)
        Map<String, String> multipart(@RequestPart Payload payload);

        @PostExchange("/multipart")
        Map<String, String> multipartWithoutContentType(@RequestPart Payload payload);

        @GetExchange("/payload")
        Payload payload();
    }

    private record Seen(InvocationContext invocation, URI uri, HttpHeaders headers) {

    }

    private static FormsClient sending(List<MockClientHttpRequest> sent, MediaType responseType, String responseBody) {
        return UpstreamBuilder.create(FormsClient.class)
                .requestFactory((uri, method) -> {
                    final var request = new MockClientHttpRequest(method, uri);
                    final var h = new HttpHeaders();
                    h.setContentType(responseType);
                    request.setResponse(new MockClientHttpResponse(HttpStatus.OK, "OK", h, new ByteArrayResource(responseBody.getBytes(StandardCharsets.UTF_8))));
                    sent.add(request);
                    return request;
                })
                .json(JsonMapper.builder().propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).build())
                .baseUri("http://example.com")
                .build();
    }

    private static <T> UpstreamBuilder<T> recording(Class<T> k, List<Seen> seen, HttpStatus status) {
        return UpstreamBuilder.create(k)
                .requestFactoryMock(c -> c.responseFactory((invocation, uri, method, headers) -> {
                    seen.add(new Seen(invocation, uri, HttpHeaders.copyOf(headers)));
                    final var h = new HttpHeaders();
                    h.setContentType(MediaType.APPLICATION_JSON);
                    return new MockClientHttpResponse(status, status.getReasonPhrase(), h, new ByteArrayResource("{}".getBytes(StandardCharsets.UTF_8)));
                }))
                .json(new JsonMapper())
                .var("token", "secret")
                .baseUri("http://example.com");
    }

    @Test
    public void typeIsRequired() {
        final var builder = UpstreamBuilder.create().requestFactory(new MockClientHttpRequestFactory());
        Assertions.assertThrows(IllegalArgumentException.class, builder::build, "building without an interface must fail");
    }

    @Test
    public void moreThanOnePrincipalParameterFailsTheBuild() {
        final var builder = recording(TwoPrincipalsClient.class, new ArrayList<>(), HttpStatus.OK);
        final var ex = Assertions.assertThrows(IllegalArgumentException.class, builder::build, "an endpoint with more than one principal parameter must fail the build");
        Assertions.assertTrue(ex.getMessage().contains("TwoPrincipalsClient.call"), "the failure must name the endpoint");
    }

    @Test
    public void requestFactoryIsRequired() {
        final var builder = UpstreamBuilder.create(NamedClient.class);
        Assertions.assertThrows(IllegalArgumentException.class, builder::build, "building without a request factory must fail");
    }

    @Test
    public void requestFactoryCanBeConfiguredOnlyOnce() {
        final var builder = UpstreamBuilder.create(NamedClient.class).requestFactoryMock(c -> {
        });
        Assertions.assertThrows(IllegalArgumentException.class, () -> builder.requestFactoryHttpComponents(c -> {
        }), "a second request factory must be rejected");
    }

    @Test
    public void conditionalRequestFactoriesAreSkippedWhenTheConditionIsFalse() {
        final var client = UpstreamBuilder.create(BlankNameClient.class)
                .requestFactoryHttpComponentsIf(false, c -> {
                })
                .requestFactoryMockIf(true, c -> c.response(MediaType.APPLICATION_JSON, "{\"k\":\"v\"}"))
                .json(new JsonMapper())
                .baseUri("http://example.com")
                .build();
        Assertions.assertEquals(Map.of("k", "v"), client.call(), "a skipped factory must leave room for the one whose condition holds");
    }

    @Test
    public void upstreamAndEndpointNamesComeFromTheAnnotations() {
        final var seen = new ArrayList<Seen>();
        recording(NamedClient.class, seen, HttpStatus.OK).build().call("1", null, null);
        Assertions.assertEquals("annotated-name", seen.get(0).invocation().endpoint().upstream(), "the @Upstream value must name the upstream");
        Assertions.assertEquals("named-endpoint", seen.get(0).invocation().endpoint().name(), "the @Upstream.Endpoint value must name the endpoint");
    }

    @Test
    public void explicitNameWinsOverTheAnnotation() {
        final var seen = new ArrayList<Seen>();
        recording(NamedClient.class, seen, HttpStatus.OK).name("explicit").build().unnamed();
        Assertions.assertEquals("explicit", seen.get(0).invocation().endpoint().upstream(), "the builder name must win over @Upstream");
        Assertions.assertEquals("unnamed", seen.get(0).invocation().endpoint().name(), "an endpoint without @Upstream.Endpoint must be named after its method");
    }

    @Test
    public void blankNameFallsBackToTheInterfaceName() {
        final var seen = new ArrayList<Seen>();
        recording(BlankNameClient.class, seen, HttpStatus.OK).build().call();
        Assertions.assertEquals("BlankNameClient", seen.get(0).invocation().endpoint().upstream(), "a blank @Upstream value must fall back to the interface simple name");
    }

    @Test
    public void principalParameterWinsOverTheSupplier() {
        final var seen = new ArrayList<Seen>();
        recording(NamedClient.class, seen, HttpStatus.OK).principal(() -> "supplied").build().call("1", "argument", null);
        Assertions.assertEquals("argument", seen.get(0).invocation().principal(), "the @Upstream.Principal argument must be the principal");
    }

    @Test
    public void nullPrincipalParameterFallsBackToTheSupplier() {
        final var seen = new ArrayList<Seen>();
        recording(NamedClient.class, seen, HttpStatus.OK).principal(() -> "supplied").build().call("1", null, null);
        Assertions.assertEquals("supplied", seen.get(0).invocation().principal(), "a null principal argument must fall back to the supplier");
    }

    @Test
    public void principalAndContextParametersAreNotSent() {
        final var seen = new ArrayList<Seen>();
        recording(NamedClient.class, seen, HttpStatus.OK).build().call("1", "principal", "context");
        Assertions.assertEquals(URI.create("http://example.com/named/1"), seen.get(0).uri(), "principal and context arguments must not reach the request");
        Assertions.assertArrayEquals(new Object[]{"1", "principal", "context"}, seen.get(0).invocation().arguments(), "every argument must still be available to the invocation");
    }

    @Test
    public void variablesAreAvailableToAnnotationExpressions() {
        final var seen = new ArrayList<Seen>();
        recording(NamedClient.class, seen, HttpStatus.OK).build().call("1", null, null);
        Assertions.assertEquals("secret", seen.get(0).headers().getFirst("X-Token"), "a builder variable must be usable in annotation expressions");
    }

    @Test
    public void copiesFromThePrototypeAreIndependent() {
        final var seen = new ArrayList<Seen>();
        final var prototype = recording(BlankNameClient.class, seen, HttpStatus.OK);
        prototype.builder().initializer((invocation, request) -> request.getHeaders().set("X-Copy", "yes")).build().call();
        prototype.build().call();
        Assertions.assertEquals("yes", seen.get(0).headers().getFirst("X-Copy"), "the copy must apply its own initializer");
        Assertions.assertNull(seen.get(1).headers().getFirst("X-Copy"), "customizing a copy must not alter the prototype");
    }

    @Test
    public void customInterceptorsRunAfterTheAnnotatedValuesAreApplied() {
        final var seen = new ArrayList<Seen>();
        final var headersSeenByInterceptor = new ArrayList<HttpHeaders>();
        recording(NamedClient.class, seen, HttpStatus.OK)
                .interceptor(new UpstreamHttpInterceptor() {
                    @Override
                    public ResponseContext intercept(InvocationContext invocation, RequestContext request, UpstreamHttpRequestExecution execution) throws IOException {
                        headersSeenByInterceptor.add(HttpHeaders.copyOf(request.headers()));
                        return execution.execute(invocation, request);
                    }
                })
                .build()
                .call("1", null, null);
        Assertions.assertEquals("secret", headersSeenByInterceptor.get(0).getFirst("X-Token"), "a custom interceptor must see the request with the annotated headers already added");
        Assertions.assertEquals("secret", seen.get(0).headers().getFirst("X-Token"), "the annotated headers must still be sent");
    }

    @Test
    public void customResponseErrorHandlersRunBeforeTheBuiltInOnes() {
        final var client = recording(BlankNameClient.class, new ArrayList<>(), HttpStatus.NOT_FOUND)
                .responseErrorHandler(new UpstreamResponseErrorHandler() {
                    @Override
                    public boolean hasError(InvocationContext invocation, RequestContext request, ResponseContext response) {
                        return response.status().value() == 404;
                    }

                    @Override
                    public void handleError(InvocationContext invocation, RequestContext request, ResponseContext response) {
                        throw new IllegalStateException("custom");
                    }
                })
                .build();
        final var ex = Assertions.assertThrows(IllegalStateException.class, client::call, "the custom handler must handle the error before the built-in status handler");
        Assertions.assertEquals("custom", ex.getMessage(), "the custom handler exception must reach the caller");
    }

    @Test
    public void customResponseErrorHandlerCanSwallowAnErrorStatus() {
        final var client = recording(BlankNameClient.class, new ArrayList<>(), HttpStatus.NOT_FOUND)
                .responseErrorHandler(new UpstreamResponseErrorHandler() {
                    @Override
                    public boolean hasError(InvocationContext invocation, RequestContext request, ResponseContext response) {
                        return true;
                    }

                    @Override
                    public void handleError(InvocationContext invocation, RequestContext request, ResponseContext response) {
                    }
                })
                .build();
        Assertions.assertEquals(Map.of(), client.call(), "a handler that claims the response and does not throw must stop the built-in handlers");
    }

    @Test
    public void multipartJsonPartsAreWrittenWithTheClientMapper() {
        final var sent = new ArrayList<MockClientHttpRequest>();
        sending(sent, MediaType.APPLICATION_JSON, "{}").multipart(new Payload("v"));
        Assertions.assertTrue(sent.get(0).getBodyAsString().contains("{\"foo_bar\":\"v\"}"), "a json part must be written with the mapper given to json()");
    }

    @Test
    public void partsWithoutADeclaredContentTypeAreSentAsMultipart() {
        final var sent = new ArrayList<MockClientHttpRequest>();
        sending(sent, MediaType.APPLICATION_JSON, "{}").multipartWithoutContentType(new Payload("v"));
        Assertions.assertTrue(MediaType.MULTIPART_FORM_DATA.isCompatibleWith(sent.get(0).getHeaders().getContentType()), "request parts must be sent as multipart even when the endpoint declares no content type");
    }

    @Test
    public void urlEncodedFormsAreWritten() {
        final var sent = new ArrayList<MockClientHttpRequest>();
        sending(sent, MediaType.APPLICATION_JSON, "{}").form("a b");
        Assertions.assertEquals("fooBar=a+b", sent.get(0).getBodyAsString(), "the request params of a url encoded endpoint must be sent as the form body");
    }

    @Test
    public void responsesWithoutAConfiguredConverterAreRejected() {
        final var client = sending(new ArrayList<>(), MediaType.TEXT_XML, "<Payload><fooBar>v</fooBar></Payload>");
        Assertions.assertThrows(RestClientException.class, client::payload, "a json client must not fall back to spring's default converters for an xml response");
    }

    @Test
    public void errorStatusWithoutCustomHandlersFails() {
        final var client = recording(BlankNameClient.class, new ArrayList<>(), HttpStatus.NOT_FOUND).build();
        Assertions.assertThrows(RestClientUpstreamException.class, client::call, "an error status must fail the call by default");
    }

    private static class MockClientHttpRequestFactory implements org.springframework.http.client.ClientHttpRequestFactory {

        @Override
        public org.springframework.http.client.ClientHttpRequest createRequest(URI uri, org.springframework.http.HttpMethod httpMethod) {
            return new MockClientHttpRequest(httpMethod, uri);
        }
    }

    @Test
    public void variablesSetAfterBuildDoNotChangeBuiltClients() {
        final var seen = new ArrayList<Seen>();
        final var builder = recording(QueryVarClient.class, seen, HttpStatus.OK).var("v", "before");
        final var client = builder.build();
        builder.var("v", "after");
        client.get();
        Assertions.assertEquals(URI.create("http://example.com/?v=before"), seen.get(0).uri(), "a variable changed on the builder after build() must not change the clients already built");
    }
}
