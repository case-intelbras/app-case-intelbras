package br.com.caseintelbras.integration.intelbras;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.ParameterType;

@Component
@Profile("!mock")
public class ParameterStoreTokenProvider implements TokenProvider {
    private final SsmClient ssm;
    private final String name;

    public ParameterStoreTokenProvider(SsmClient ssm,
            @Value("${intelbras.ssm-parameter-name:}") String name) {
        if (name.isBlank()) {
            throw new IllegalArgumentException("Configure INTELBRAS_SSM_PARAMETER");
        }
        this.ssm = ssm;
        this.name = name;
    }

    @Override
    public String read() {
        try {
            var parameter = ssm.getParameter(GetParameterRequest.builder()
                .name(name).withDecryption(true).build()).parameter();
            if (parameter == null || parameter.type() != ParameterType.SECURE_STRING) {
                throw new IllegalStateException();
            }
            String token = parameter.value();
            if (token == null || token.isEmpty() || token.length() > 8192
                    || token.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
                throw new IllegalStateException();
            }
            return token;
        } catch (RuntimeException error) {
            // SDK exceptions can contain sensitive service details; do not propagate them.
            throw new IllegalStateException("Token indisponível no Parameter Store");
        }
    }
}
