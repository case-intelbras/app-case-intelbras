package br.com.caseintelbras.api;

import br.com.caseintelbras.integration.intelbras.DeviceClient;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import reactor.core.publisher.Mono;

@RestController
public class DeviceController {
    private static final Logger LOG = LoggerFactory.getLogger(DeviceController.class);
    private final DeviceClient client;

    public DeviceController(DeviceClient client) {
        this.client = client;
    }

    @Operation(summary = "Lista uma página de dispositivos", tags = {"Dispositivos"},
        description = """
            Consulta uma página na Intelbras por POST e retorna o JSON sem transformação.
            O token Bearer é obtido do AWS Parameter Store a cada tentativa. Os parâmetros são enviados no corpo JSON.
            Timeout: 15 segundos por tentativa e 30 segundos no total.
            Até 3 retries com backoff para 5xx, falha de transporte ou timeout; 4xx não têm retry.
            """)
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "JSON do provedor, sem alteração.",
            content = @Content(mediaType = "application/json", schema = @Schema(type = "object",
                additionalProperties = Schema.AdditionalPropertiesValue.TRUE))),
        @ApiResponse(responseCode = "400", description = "Parâmetros inválidos. Erros de conversão usam a resposta padrão do Spring.",
            content = @Content(mediaType = "application/json", schema = @Schema(type = "object"), examples = @ExampleObject(value = "{\"error\":\"invalid_pagination\"}"))),
        @ApiResponse(responseCode = "502", description = "Falha no Parameter Store ou na Intelbras. Detalhes externos e credenciais não são repassados.",
            content = @Content(mediaType = "application/json", schema = @Schema(type = "object"), examples = @ExampleObject(value = "{\"error\":\"upstream_unavailable\"}"))),
        @ApiResponse(responseCode = "504", description = "Timeout por tentativa ou limite total atingido.",
            content = @Content(mediaType = "application/json", schema = @Schema(type = "object"), examples = @ExampleObject(value = "{\"error\":\"upstream_timeout\"}")))
    })
    @GetMapping(value = "/dispositivos", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<String>> devices(
            @Parameter(description = "Itens por página. Maior que zero.", schema = @Schema(minimum = "1"))
            @RequestParam(defaultValue = "20") int tamanhoPagina,
            @Parameter(description = "Página consultada, a partir de 1.", schema = @Schema(minimum = "1"))
            @RequestParam(defaultValue = "1") int pagina,
            @Parameter(description = "Origem da consulta; encaminhada ao provedor.")
            @RequestParam(defaultValue = "todos") String origem) {
        if (tamanhoPagina < 1 || pagina < 1 || origem.isBlank()) {
            return Mono.just(ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"invalid_pagination\"}"));
        }
        return client.devices(tamanhoPagina, pagina, origem)
            .map(body -> ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body))
            .onErrorResume(error -> {
                boolean timeout = error instanceof TimeoutException;
                LOG.warn("event=intelbras_request_failed reason={}", timeout ? "timeout" : "upstream_failure");
                return Mono.just(ResponseEntity.status(timeout ? 504 : 502).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"" + (timeout ? "upstream_timeout" : "upstream_unavailable") + "\"}"));
            });
    }

    @Operation(summary = "Verifica a saúde do processo", tags = {"Saúde"},
        description = "Retorna UP enquanto o processo responde. Não lê o token nem consulta a Intelbras.")
    @ApiResponse(responseCode = "200", description = "Aplicação respondendo.",
        content = @Content(mediaType = "application/json", schema = @Schema(type = "object"), examples = @ExampleObject(value = "{\"status\":\"UP\"}")))
    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
