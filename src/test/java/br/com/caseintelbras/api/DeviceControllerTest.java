package br.com.caseintelbras.api;

import br.com.caseintelbras.integration.intelbras.DeviceClient;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import reactor.core.publisher.Mono;

class DeviceControllerTest {
    DeviceClient client = mock(DeviceClient.class);
    DeviceController controller = new DeviceController(client);
    @Test void healthDoesNotCallPartner() {
        assertThat(controller.health()).containsEntry("status", "UP");
        verifyNoInteractions(client);
    }
    @Test void rejectsInvalidPagination() {
        assertThat(controller.devices(0, 1, "todos").block().getStatusCode().value()).isEqualTo(400);
        assertThat(controller.devices(20, 0, "todos").block().getStatusCode().value()).isEqualTo(400);
        assertThat(controller.devices(20, 1, " ").block().getStatusCode().value()).isEqualTo(400);
        verifyNoInteractions(client);
    }
    @Test void returnsUnchangedJson() {
        when(client.devices(20, 1, "todos")).thenReturn(Mono.just("{\"data\":[]}"));
        var response = controller.devices(20, 1, "todos").block();
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo("{\"data\":[]}");
    }
    @Test void sanitizesErrors() {
        when(client.devices(20, 1, "todos")).thenReturn(Mono.error(new IllegalStateException("secret-provider-body")));
        var response = controller.devices(20, 1, "todos").block();
        assertThat(response.getStatusCode().value()).isEqualTo(502);
        assertThat(response.getBody()).isEqualTo("{\"error\":\"upstream_unavailable\"}");
    }
    @Test void returnsGatewayTimeout() {
        when(client.devices(20, 1, "todos")).thenReturn(Mono.error(new TimeoutException("secret-provider-body")));
        var response = controller.devices(20, 1, "todos").block();
        assertThat(response.getStatusCode().value()).isEqualTo(504);
        assertThat(response.getBody()).isEqualTo("{\"error\":\"upstream_timeout\"}");
    }
}
