package br.com.caseintelbras;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@OpenAPIDefinition(info = @Info(
    title = "Casa Inteligente — API de integração",
    version = "0.1.0",
    description = """
        Consulta paginada de dispositivos Intelbras. Respostas de sucesso são repassadas
        sem transformação. O token do provedor é obtido do AWS Parameter Store, sem armazenamento em arquivo.
        O Compose local usa o profile mock com WireMock. A API não exige autenticação do consumidor.
        """))
@SpringBootApplication
public class Application {
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
