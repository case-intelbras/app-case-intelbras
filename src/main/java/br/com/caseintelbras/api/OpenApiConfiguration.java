package br.com.caseintelbras.api;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {
    @Bean
    OpenApiCustomizer healthProbeDocumentation() {
        return api -> {
            Map<String, String> probes = Map.of(
                "/actuator/health", "Verifica os indicadores de saúde da aplicação",
                "/actuator/health/liveness", "Verifica se o processo está vivo",
                "/actuator/health/readiness", "Verifica se a aplicação está pronta para receber tráfego");
            probes.forEach((path, summary) -> api.path(path, new PathItem().get(new Operation()
                .operationId(path.replace('/', '_'))
                .addTagsItem("Saúde")
                .summary(summary)
                .description("Indicador do Spring Actuator. Não consulta a Intelbras. "
                    + "Retorna o estado de saúde, sem detalhes internos.")
                .responses(new ApiResponses()
                    .addApiResponse("200", new ApiResponse().description("Indicador saudável.")
                        .content(new Content().addMediaType("application/json", new MediaType()
                            .schema(new ObjectSchema().additionalProperties(true))
                            .example(Map.of("status", "UP")))))
                    .addApiResponse("503", new ApiResponse().description("Indicador indisponível ou não pronto."))))));
        };
    }
}
