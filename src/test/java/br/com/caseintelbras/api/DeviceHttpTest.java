package br.com.caseintelbras.api;

import br.com.caseintelbras.integration.intelbras.DeviceClient;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

class DeviceHttpTest {
    private final DeviceClient client = mock(DeviceClient.class);
    private final WebTestClient http = WebTestClient.bindToController(new DeviceController(client)).build();

    @Test void exposesHealthWithoutPartnerCall() {
        http.get().uri("/health").exchange().expectStatus().isOk()
            .expectBody().json("{\"status\":\"UP\"}");
        verifyNoInteractions(client);
    }

    @Test void acceptsPaginationAndPreservesResponse() {
        when(client.devices(5, 2, "todos")).thenReturn(Mono.just("{\"pagina\":2,\"dispositivos\":[]}"));
        http.get().uri("/dispositivos?tamanhoPagina=5&pagina=2&origem=todos").exchange()
            .expectStatus().isOk().expectHeader().contentType("application/json")
            .expectBody(String.class).isEqualTo("{\"pagina\":2,\"dispositivos\":[]}");
        verify(client).devices(5, 2, "todos");
    }

    @Test void appliesDefaultPagination() {
        when(client.devices(20, 1, "todos")).thenReturn(Mono.just("[]"));
        http.get().uri("/dispositivos").exchange().expectStatus().isOk().expectBody(String.class).isEqualTo("[]");
        verify(client).devices(20, 1, "todos");
    }

    @Test void rejectsMalformedPageBeforeCallingPartner() {
        http.get().uri("/dispositivos?pagina=abc").exchange().expectStatus().isBadRequest();
        verifyNoInteractions(client);
    }
}
