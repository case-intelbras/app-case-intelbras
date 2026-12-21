package br.com.caseintelbras.integration.intelbras;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;

class AwsSsmConfigurationTest {
    @Test void buildsAndClosesClientWithoutAccessingAws() {
        var configuration = new AwsSsmConfiguration();
        try (var credentials = configuration.awsCredentialsProvider();
             var client = configuration.ssmClient("us-east-1", credentials)) {
            assertThat(client.serviceClientConfiguration().region().id()).isEqualTo("us-east-1");
        }
    }
    @Test void mockProfileDoesNotCreateAwsClient() {
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("mock");
            context.register(AwsSsmConfiguration.class, ParameterStoreTokenProvider.class, MockTokenProvider.class);
            context.refresh();
            assertThat(context.getBeansOfType(software.amazon.awssdk.services.ssm.SsmClient.class)).isEmpty();
            assertThat(context.getBean(TokenProvider.class)).isInstanceOf(MockTokenProvider.class);
        }
    }
    @Test void defaultProfileUsesParameterStore() {
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource(
                "test", java.util.Map.of("aws.region", "us-east-1", "intelbras.ssm-parameter-name", "/service/token")));
            context.register(AwsSsmConfiguration.class, ParameterStoreTokenProvider.class, MockTokenProvider.class);
            context.refresh();
            assertThat(context.getBean(TokenProvider.class)).isInstanceOf(ParameterStoreTokenProvider.class);
            assertThat(context.getBeansOfType(software.amazon.awssdk.services.ssm.SsmClient.class)).hasSize(1);
        }
    }
    @Test void requiresRegion() {
        var configuration = new AwsSsmConfiguration();
        try (var credentials = configuration.awsCredentialsProvider()) {
            assertThatThrownBy(() -> configuration.ssmClient("", credentials))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
