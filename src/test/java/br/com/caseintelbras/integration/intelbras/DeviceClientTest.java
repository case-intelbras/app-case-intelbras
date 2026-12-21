package br.com.caseintelbras.integration.intelbras;

import com.github.tomakehurst.wiremock.WireMockServer;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import java.time.Duration;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;

class DeviceClientTest {
    WireMockServer server;
    @BeforeEach void start() { server = new WireMockServer(options().dynamicPort()); server.start(); }
    @AfterEach void stop() { server.stop(); }
    DeviceClient client(Duration attempt, Duration total) {
        return new DeviceClient(server.baseUrl(), attempt, total, Duration.ofMillis(1), 3, new MockTokenProvider());
    }
    DeviceClient client() { return client(Duration.ofSeconds(10), Duration.ofSeconds(30)); }
    @Test void sendsBearerToken() {
        server.stubFor(post(anyUrl()).withHeader("Authorization", equalTo("Bearer fictional-test-token")).willReturn(okJson("[]")));
        TokenProvider token = org.mockito.Mockito.mock(TokenProvider.class);
        org.mockito.Mockito.when(token.read()).thenReturn("fictional-test-token");
        DeviceClient authenticated = new DeviceClient(server.baseUrl(), Duration.ofSeconds(10), Duration.ofSeconds(30), Duration.ofMillis(1), 3, token);
        assertThat(authenticated.devices(20, 1, "todos").block()).isEqualTo("[]");
    }
    @Test void rejectsPlainHttpToExternalProvider() {
        assertThatThrownBy(() -> new DeviceClient("http://example.com", Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofMillis(1), 0, new MockTokenProvider()))
            .isInstanceOf(IllegalArgumentException.class);
    }
    @Test void externalProviderRequiresToken() {
        DeviceClient external = new DeviceClient("https://example.com", Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofMillis(1), 0, new MockTokenProvider());
        assertThatThrownBy(() -> external.devices(20, 1, "todos").block()).isInstanceOf(IllegalStateException.class);
    }
    @Test void preservesJson() {
        String json = "{\"dispositivos\":[],\"pagina\":1}";
        server.stubFor(post(anyUrl()).willReturn(okJson(json)));
        assertThat(client().devices(20, 1, "todos").block()).isEqualTo(json);
        server.verify(1, postRequestedFor(urlEqualTo("/produtos/listar-dispositivos/v1"))
            .withRequestBody(equalToJson("{\"tamanhoPagina\":20,\"pagina\":1,\"origem\":\"todos\"}")));
    }
    @Test void retriesServerErrorsAtMostThreeTimes() {
        server.stubFor(post(anyUrl()).willReturn(serverError().withBody("sensitive-data")));
        assertThatThrownBy(() -> client().devices(20, 1, "todos").block()).isInstanceOf(DeviceClient.UpstreamFailure.class)
            .hasMessage("Falha na integração com o provedor");
        server.verify(4, postRequestedFor(anyUrl()));
    }
    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 429})
    void doesNotRetryAuthenticationOrOtherClientErrors(int status) {
            server.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(status)));
            assertThatThrownBy(() -> client().devices(20, 1, "todos").block()).isInstanceOf(DeviceClient.UpstreamFailure.class);
            server.verify(1, postRequestedFor(anyUrl()));
    }
    @Test void rejectsEmptyResponse() {
        server.stubFor(post(anyUrl()).willReturn(ok()));
        assertThatThrownBy(() -> client().devices(20, 1, "todos").block()).isInstanceOf(DeviceClient.UpstreamFailure.class);
        server.verify(1, postRequestedFor(anyUrl()));
    }
    @Test void enforcesTotalDeadline() {
        server.stubFor(post(anyUrl()).willReturn(okJson("{}").withFixedDelay(500)));
        assertThatThrownBy(() -> client(Duration.ofMillis(50), Duration.ofMillis(120)).devices(20, 1, "todos").block())
            .hasCauseInstanceOf(TimeoutException.class);
    }
}
