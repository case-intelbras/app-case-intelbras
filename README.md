# Casa Inteligente

API reativa em Java 21 e Spring Boot para consultar dispositivos associados a uma conta Intelbras. A API valida a paginação, consulta o serviço Intelbras e devolve o JSON de sucesso sem transformá-lo ou persistí-lo. Não usa banco de dados.

## Arquitetura

```text
Consumidor HTTP
      │ GET /dispositivos
      ▼
Spring WebFlux ──► cliente Intelbras ──► POST /produtos/listar-dispositivos/v1
                         │                         │
                         └── token ◄── AWS SSM Parameter Store (SecureString)
```

- O token é lido do SSM com descriptografia em cada tentativa; não fica em arquivo nem em cache.
- O cliente aplica timeout, retries e sanitização dos erros do provedor.
- O profile `mock` usa WireMock para desenvolvimento e testes sem credenciais ou chamadas reais à Intelbras.
- A imagem usa Dockerfile multi-stage, runtime Java 21 Alpine e usuário sem root (`UID 10001`).

## Executar localmente

Requer Docker e Docker Compose v2. O Compose local inicia a API com o profile mock:

```sh
make up
```

- API: http://localhost:8080/dispositivos
- Saúde: http://localhost:8080/health
- Swagger: http://localhost:8080/swagger
- OpenAPI: http://localhost:8080/v3/api-docs

Para encerrar, execute `make down`. Para configurar execução fora do mock, consulte [Autenticação](docs/content/token.md) e [Uso na AWS](docs/content/uso-aws.md).

## Testes e cobertura

```sh
make test
```

Os testes unitários e de integração cobrem endpoints, cliente HTTP, token e configuração AWS. As integrações externas são substituídas por WireMock ou Mockito; nenhum teste automatizado chama o provedor Intelbras real. O gate JaCoCo exige cobertura mínima de **90% das linhas** (com exclusão apenas da inicialização Spring).

Relatórios locais ficam em `target/surefire-reports/` e `target/site/jacoco/`.

## CI e publicação

GitHub Actions executa a CI em pushes para branches e em pull requests para `main`:

- **Segredos:** rejeita arquivos locais/privados e verifica o histórico Git com Gitleaks.
- **Testes:** valida regras da pipeline, executa testes e gate de cobertura JaCoCo.
- **SAST:** Semgrep com regras Java; achados `ERROR` bloqueiam.
- **SCA:** Trivy analisa dependências Java; vulnerabilidades altas/críticas bloqueiam.
- **Na `main`:** constrói a imagem validada, verifica vulnerabilidades do container e executa DAST com ZAP contra a API em ambiente isolado com WireMock.
- **Pull request:** após os checks obrigatórios passarem, a CI abre um PR para `main` ou reutiliza o que já estiver aberto para a branch.
- **ECR:** após os checks da `main`, o job final aguarda aprovação no environment `ecr`, autentica via OIDC e publica a imagem com tag do SHA do commit.

O envio ao ECR não atualiza um Deployment no EKS. O rollout da aplicação pertence à pipeline de infraestrutura.

## Documentação

Para servir o site localmente:

```sh
make docs-serve
```

Consulte [Uso na AWS](docs/content/uso-aws.md), [Referência HTTP](docs/content/api.md), [Arquitetura](docs/content/arquitetura.md), [Autenticação](docs/content/token.md) e [Erros e disponibilidade](docs/content/runbook.md). O build estrito usa `make docs-build`; a publicação no GitHub Pages é feita pelo workflow **Documentation**.

## Manutenção

- [Contexto para agentes](AGENTS.md)
- [Configuração GitHub e ECR](docs/maintainers/github.md)
- [Manutenção do site](docs/README.md)
