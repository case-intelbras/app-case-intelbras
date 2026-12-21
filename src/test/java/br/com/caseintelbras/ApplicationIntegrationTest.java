package br.com.caseintelbras;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import br.com.caseintelbras.integration.intelbras.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Validates HTTP -> real Spring configuration -> client -> isolated WireMock. */
@ActiveProfiles("mock")
@Import(ApplicationIntegrationTest.Credentials.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApplicationIntegrationTest {
    private static final WireMockServer PARTNER = new WireMockServer(options().dynamicPort());
    @MockitoBean SsmClient ssm;
    @TestConfiguration
    static class Credentials {
        @Bean @Primary TokenProvider testTokenProvider(SsmClient ssm) {
            return new ParameterStoreTokenProvider(ssm, "/service/token");
        }
    }
    private static GetParameterResponse token(String value) {
        return GetParameterResponse.builder().parameter(Parameter.builder()
            .type(ParameterType.SECURE_STRING).value(value).build()).build();
    }
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PARTNER.start();
        registry.add("intelbras.base-url", PARTNER::baseUrl);
        registry.add("intelbras.attempt-timeout", () -> "2s");
        registry.add("intelbras.total-timeout", () -> "5s");
        registry.add("intelbras.retry-backoff", () -> "10ms");
    }

    @BeforeEach
    void reset() {
        PARTNER.resetAll();
        org.mockito.Mockito.reset(ssm);
        when(ssm.getParameter(any(GetParameterRequest.class))).thenReturn(token("fictional-integration-token"));
    }

    @AfterAll
    static void stop() {
        PARTNER.stop();
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .timeout(java.time.Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void documentsEndpointsParametersAndErrorsWithoutReadingPartnerData() throws Exception {
        var response = get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).doesNotContain("fictional-integration-token");
        var spec = new tools.jackson.databind.ObjectMapper().readTree(response.body());
        assertThat(spec.path("info").path("title").asText()).contains("Casa Inteligente");
        var devices = spec.path("paths").path("/dispositivos").path("get");
        assertThat(devices.path("description").asText()).contains("sem transformação", "30 segundos", "Bearer");
        assertThat(devices.path("parameters").size()).isEqualTo(3);
        for (String code : new String[]{"200", "400", "502", "504"}) {
            assertThat(devices.path("responses").has(code)).isTrue();
        }
        assertThat(spec.path("paths").path("/health").path("get").path("description").asText())
            .contains("Não lê o token");
        for (String path : new String[]{"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            assertThat(spec.path("paths").path(path).path("get").path("responses").has("503")).isTrue();
        }
        PARTNER.verify(0, anyRequestedFor(anyUrl()));
        verifyNoInteractions(ssm);
    }

    @Test
    void servesSwaggerUiAndConfigurationWithoutCallingPartner() throws Exception {
        var redirect = get("/swagger");
        assertThat(redirect.statusCode()).isBetween(300, 399);
        String location = redirect.headers().firstValue("location").orElseThrow();
        String localPath = URI.create(location).getRawPath();
        var html = get(localPath);
        assertThat(html.statusCode()).isEqualTo(200);
        assertThat(html.body()).contains("Swagger UI");
        var configuration = get("/v3/api-docs/swagger-config");
        assertThat(configuration.statusCode()).isEqualTo(200);
        assertThat(configuration.body()).contains("/v3/api-docs").doesNotContain("petstore");
        PARTNER.verify(0, anyRequestedFor(anyUrl()));
        verifyNoInteractions(ssm);
    }

    @Test
    void healthAndProbesDoNotDependOnPartner() throws Exception {
        for (String path : new String[]{"/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            var response = get(path);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("UP");
        }
        PARTNER.verify(0, anyRequestedFor(anyUrl()));
        verifyNoInteractions(ssm);
    }

    @Test
    void forwardsPostBodyBearerAndUnchangedJson() throws Exception {
        String json = "{ \"pagina\": 3, \"unknownField\": {\"devices\": []} }";
        PARTNER.stubFor(post(anyUrl()).willReturn(okJson(json)));
        var response = get("/dispositivos?tamanhoPagina=7&pagina=3&origem=todos");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(json);
        PARTNER.verify(1, postRequestedFor(urlEqualTo("/produtos/listar-dispositivos/v1"))
            .withHeader("Authorization", equalTo("Bearer fictional-integration-token"))
            .withHeader("Content-Type", containing("application/json"))
            .withRequestBody(equalToJson("{\"tamanhoPagina\":7,\"pagina\":3,\"origem\":\"todos\"}")));
    }

    @Test
    void rotatesTokenWithoutRestart() throws Exception {
        PARTNER.stubFor(post(anyUrl()).willReturn(okJson("[]")));
        assertThat(get("/dispositivos").statusCode()).isEqualTo(200);
        when(ssm.getParameter(any(GetParameterRequest.class))).thenReturn(token("fictional-rotated-token"));
        assertThat(get("/dispositivos").statusCode()).isEqualTo(200);
        PARTNER.verify(1, postRequestedFor(anyUrl()).withHeader("Authorization", equalTo("Bearer fictional-rotated-token")));
    }

    @Test
    void parameterStoreFailureDoesNotCallPartnerOrLeakDetails() throws Exception {
        when(ssm.getParameter(any(GetParameterRequest.class)))
            .thenThrow(SsmException.builder().message("private-credential-detail").build());
        var response = get("/dispositivos");
        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).isEqualTo("{\"error\":\"upstream_unavailable\"}");
        PARTNER.verify(0, anyRequestedFor(anyUrl()));
        verify(ssm, times(1)).getParameter(any(GetParameterRequest.class));
    }

    @Test
    void expiredTokenIsNotRetriedOrExposedInResponsesOrLogs() throws Exception {
        PARTNER.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(401)
            .withBody("sensitive-provider-body fictional-integration-token")));
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        root.addAppender(logs);
        try {
            var response = get("/dispositivos");
            assertThat(response.statusCode()).isEqualTo(502);
            assertThat(response.body()).isEqualTo("{\"error\":\"upstream_unavailable\"}");
            PARTNER.verify(1, postRequestedFor(anyUrl()));
            assertThat(logs.list).isNotEmpty().allSatisfy(event ->
                assertThat(event.getFormattedMessage()).doesNotContain("fictional-integration-token", "sensitive-provider-body"));
        } finally {
            root.detachAppender(logs);
            logs.stop();
        }
    }

    @Test
    void retriesTransientFailureAndReturnsSanitizedError() throws Exception {
        PARTNER.stubFor(post(anyUrl()).willReturn(aResponse().withStatus(503).withBody("private-detail")));
        var response = get("/dispositivos");
        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).isEqualTo("{\"error\":\"upstream_unavailable\"}");
        PARTNER.verify(4, postRequestedFor(anyUrl()));
    }

    @Test
    void timeoutBecomesGatewayTimeout() throws Exception {
        PARTNER.stubFor(post(anyUrl()).willReturn(okJson("[]").withFixedDelay(6000)));
        var response = get("/dispositivos");
        assertThat(response.statusCode()).isEqualTo(504);
        assertThat(response.body()).isEqualTo("{\"error\":\"upstream_timeout\"}");
    }

    @Test
    void rejectsInvalidPaginationWithoutContactingPartner() throws Exception {
        for (String query : new String[]{"pagina=0", "tamanhoPagina=-1", "pagina=abc", "origem=%20"}) {
            assertThat(get("/dispositivos?" + query).statusCode()).isEqualTo(400);
        }
        PARTNER.verify(0, anyRequestedFor(anyUrl()));
        verifyNoInteractions(ssm);
    }
}
