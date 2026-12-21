package br.com.caseintelbras.integration.intelbras;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.*;

class ParameterStoreTokenProviderTest {
    private final SsmClient ssm = mock(SsmClient.class);
    private final TokenProvider provider = new ParameterStoreTokenProvider(ssm, "/service/token");
    private GetParameterResponse response(String token, ParameterType type) {
        return GetParameterResponse.builder().parameter(Parameter.builder().type(type).value(token).build()).build();
    }
    @Test void readsDecryptedCurrentValueOnEveryCall() {
        var request = GetParameterRequest.builder().name("/service/token").withDecryption(true).build();
        when(ssm.getParameter(request)).thenReturn(response("fictional-first", ParameterType.SECURE_STRING),
            response("fictional-next", ParameterType.SECURE_STRING));
        assertThat(provider.read()).isEqualTo("fictional-first");
        assertThat(provider.read()).isEqualTo("fictional-next");
        verify(ssm, times(2)).getParameter(request);
    }
    @Test void rejectsInvalidValuesWithoutLeakingThem() {
        for (String value : new String[]{"", " ", "secret\n", "secret\u0000", "x".repeat(8193)}) {
            when(ssm.getParameter(any(GetParameterRequest.class))).thenReturn(response(value, ParameterType.SECURE_STRING));
            assertThatThrownBy(provider::read).hasMessage("Token indisponível no Parameter Store").hasNoCause();
        }
        when(ssm.getParameter(any(GetParameterRequest.class))).thenReturn(response(null, ParameterType.SECURE_STRING),
            response("fictional", ParameterType.STRING), GetParameterResponse.builder().build());
        for (int i=0; i<3; i++) assertThatThrownBy(provider::read).hasNoCause();
    }
    @Test void sanitizesSdkErrors() {
        when(ssm.getParameter(any(GetParameterRequest.class)))
            .thenThrow(SsmException.builder().message("private-provider-detail").build());
        assertThatThrownBy(provider::read).hasMessage("Token indisponível no Parameter Store").hasNoCause();
    }
    @Test void requiresParameterName() {
        assertThatThrownBy(() -> new ParameterStoreTokenProvider(ssm, " ")).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void mockUsesNoCredential() {
        assertThat(new MockTokenProvider().read()).isEmpty();
        verifyNoInteractions(ssm);
    }
}
