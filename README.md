# Casa Inteligente

API Java 21 / Spring Boot para consultar dispositivos da Intelbras, sem persistência.

## Executar

Requer Docker em execução e Docker Compose v2.

```sh
docker build -t case-intelbras:local .
docker compose -f deploy/local/compose.yaml up -d --no-build --wait
```

- API: http://localhost:8080/dispositivos
- Saúde: http://localhost:8080/health
- Swagger: http://localhost:8080/swagger

O Compose usa WireMock e não precisa de credenciais. Na AWS, o token é lido diretamente do Parameter Store, sem arquivo local. Configuração: [Autenticação](docs/content/token.md).

## Testes

`make test` executa testes unitários e de integração com cobertura mínima de 90%. Relatórios em `target/surefire-reports/` e `target/site/jacoco/`. Nenhum teste consulta o provedor real.

## Documentação

```sh
make docs-serve
```

Prévia: http://localhost:8000/app-case-intelbras/.

O rollout no EKS é gerenciado pelo repositório de infraestrutura com Argo CD. Os manifests de Deployment, Service e Ingress ficam em `kubernetes/` e usam uma tag SHA imutável da imagem publicada no ECR.

- [Uso na AWS](docs/content/uso-aws.md)
- [Referência HTTP](docs/content/api.md)
- [Início rápido](docs/content/operacao-local.md)
- [Erros e disponibilidade](docs/content/runbook.md)
- [Integração](docs/content/arquitetura.md)
- [Manutenção do site](docs/README.md)

Para encerrar: `make down` e `make docs-stop`.

## Manutenção do repositório

- [Contexto para agentes de IA](AGENTS.md).
- [Configuração GitHub, Pages e aprovação ECR](docs/maintainers/github.md).
- Publicação AWS desativada em `deployment.yaml`.
