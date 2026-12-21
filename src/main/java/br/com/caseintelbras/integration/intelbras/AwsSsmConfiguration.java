package br.com.caseintelbras.integration.intelbras;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.ssm.SsmClient;

@Configuration(proxyBeanMethods = false)
@Profile("!mock")
public class AwsSsmConfiguration {
    @Bean(destroyMethod = "close")
    DefaultCredentialsProvider awsCredentialsProvider() {
        return DefaultCredentialsProvider.builder().build();
    }

    @Bean(destroyMethod = "close")
    SsmClient ssmClient(@Value("${aws.region:}") String region, DefaultCredentialsProvider credentials) {
        if (region.isBlank()) {
            throw new IllegalArgumentException("Configure AWS_REGION");
        }
        return SsmClient.builder().region(Region.of(region)).credentialsProvider(credentials)
            .httpClientBuilder(UrlConnectionHttpClient.builder()
                .connectionTimeout(Duration.ofSeconds(2)).socketTimeout(Duration.ofSeconds(3)))
            .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(5))
                .apiCallAttemptTimeout(Duration.ofSeconds(3))
                .retryStrategy(retry -> retry.maxAttempts(1)))
            .build();
    }
}
