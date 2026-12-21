package br.com.caseintelbras.integration.intelbras;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.util.retry.Retry;

@Service
public class DeviceClient {
    private final WebClient client;
    private final TokenProvider tokenProvider;
    private final boolean local;
    private final Duration attemptTimeout;
    private final Duration totalTimeout;
    private final Duration backoff;
    private final long retries;

    public DeviceClient(@Value("${intelbras.base-url}") String baseUrl,
                        @Value("${intelbras.attempt-timeout:15s}") Duration attemptTimeout,
                        @Value("${intelbras.total-timeout:30s}") Duration totalTimeout,
                        @Value("${intelbras.retry-backoff:250ms}") Duration backoff,
                        @Value("${intelbras.retries:3}") long retries,
                        TokenProvider tokenProvider) {
        URI uri = URI.create(baseUrl);
        this.local = Set.of("wiremock", "localhost", "127.0.0.1", "[::1]").contains(uri.getHost());
        if (!local && !"https".equals(uri.getScheme())) {
            throw new IllegalArgumentException("O provedor externo exige HTTPS");
        }
        this.tokenProvider = tokenProvider;
        this.client = WebClient.builder().baseUrl(baseUrl)
            .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(2 * 1024 * 1024)).build();
        this.attemptTimeout = attemptTimeout;
        this.totalTimeout = totalTimeout;
        this.backoff = backoff;
        this.retries = retries;
    }

    public Mono<String> devices(int tamanhoPagina, int pagina, String origem) {
        return Mono.fromCallable(tokenProvider::read)
            .subscribeOn(Schedulers.boundedElastic())
            .flatMap(token -> {
                if (token.isEmpty() && !local) {
                    return Mono.error(new IllegalStateException("Token indisponível no Parameter Store"));
                }
                return client.post().uri("/produtos/listar-dispositivos/v1")
                    .headers(headers -> {
                        if (!token.isEmpty()) {
                            headers.setBearerAuth(token);
                        }
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of("tamanhoPagina", tamanhoPagina, "pagina", pagina, "origem", origem))
                    .exchangeToMono(response -> {
                        int status = response.statusCode().value();
                        if (status == 200) {
                            return response.bodyToMono(String.class)
                                .switchIfEmpty(Mono.error(new UpstreamFailure(false)));
                        }
                        return response.releaseBody()
                            .then(Mono.error(new UpstreamFailure(status >= 500)));
                    })
                    .timeout(attemptTimeout);
            })
            .retryWhen(Retry.backoff(retries, backoff)
                .filter(this::retryable)
                .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
            .timeout(totalTimeout);
    }

    private boolean retryable(Throwable error) {
        return error instanceof TimeoutException || error instanceof WebClientRequestException
            || (error instanceof UpstreamFailure failure && failure.transientFailure);
    }

    static final class UpstreamFailure extends RuntimeException {
        private final boolean transientFailure;

        UpstreamFailure(boolean transientFailure) {
            super("Falha na integração com o provedor");
            this.transientFailure = transientFailure;
        }
    }
}
