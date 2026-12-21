package br.com.caseintelbras.integration.intelbras;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("mock")
public class MockTokenProvider implements TokenProvider {
    public String read() { return ""; }
}
