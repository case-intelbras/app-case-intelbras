# Contexto do projeto

API Java 21, Spring Boot 4.2, WebFlux e Maven Wrapper. Consulta uma página de dispositivos Intelbras, sem banco de dados. Leia `README.md` e os arquivos relevantes antes de alterar o projeto.

## Contrato e implementação

- `GET /dispositivos`: query `tamanhoPagina=20`, `pagina=1`, `origem=todos`. Página/tamanho positivos; origem sem texto em branco.
- O cliente envia POST `/produtos/listar-dispositivos/v1` com paginação JSON e Bearer obtido diretamente do SSM SecureString em cada tentativa.
- O JSON de sucesso não é transformado nem persistido. Erros externos são sanitizados: 502; timeout: 504.
- Timeout por tentativa: 15 s. Orçamento total: 30 s. Até 3 retries/backoff para 5xx, transporte e timeout; sem retry em 4xx.
- `/health` e probes do Actuator não consultam o provedor.
- Swagger: `/swagger`; OpenAPI: `/v3/api-docs`.
- ParameterStoreTokenProvider usa GetParameter com WithDecryption a cada tentativa, sem cache ou arquivo. AWS_REGION e INTELBRAS_SSM_PARAMETER são obrigatórios fora do profile mock. Não existe renovação automática implementada. Não documente propostas como comportamento existente.

## Estrutura

- `src/main/java/br/com/caseintelbras/api`: endpoints e OpenAPI.
- `src/main/java/br/com/caseintelbras/integration/intelbras`: cliente, TokenProvider, ParameterStoreTokenProvider e configuração AWS.
- `src/test/java`: unitários e integração com WireMock, inclusive aplicação HTTP completa.
- `deploy/local`: Compose e fixtures WireMock.
- `docs/content`: somente documentação pública da API, em linguagem objetiva.
- `docs/maintainers`: instruções de GitHub/CI, fora do site da API.
- `.github/workflows`: validação, publicação ECR e documentação.
- `deployment.yaml`: publicação desativada; identificadores AWS vazios até configuração explícita.

## Comandos

- `make up`, `make down`: aplicação local em Docker, porta 8080, mock por padrão.
- `make test` ou `./mvnw verify` com Java 21: suíte e gate JaCoCo de 90% de linhas. Única exclusão: inicialização Spring.
- `make reports`: relatórios em `target/`.
- `make docs-build`, `make docs-serve`, `make docs-stop`: site, porta 8000.
- `make docs-sync-api`: consulta só o OpenAPI local; atualizar o contrato junto com alterações da API.

## Credenciais e operações externas

- Não ler, imprimir, copiar, versionar ou incluir no build arquivos de `.secrets/`, `.aws/`, `docs/local-only/` ou arquivos locais de credenciais.
- Não usar arquivos locais ignorados como fonte de documentação pública. Não publicar nomes, contatos ou referências desses materiais.
- Todos os testes automatizados usam WireMock. Não executar consultas reais, renovação de token ou carga no provedor sem autorização explícita.
- Não iniciar a aplicação com credenciais AWS reais para verificar alterações. Compose e CI usam SPRING_PROFILES_ACTIVE=mock; testes de SSM usam Mockito.
- Não fazer push, merge, mudar visibilidade ou publicar no ECR sem solicitação correspondente.
- EKS, ALB, WAF e infraestrutura AWS pertencem a outro repositório.

## CI e publicação

PRs: segredos, testes, SAST e SCA. Main: também imagem e DAST isolado com WireMock.
Altas/críticas bloqueiam; demais achados são avisos. Falha operacional de scanner também bloqueia. Nunca imprimir tokens, headers de autenticação ou corpos externos nos diagnósticos.
A publicação ECR usa a imagem validada, tag por SHA e OIDC somente no job final, protegido pelo environment `ecr`. Não colocar credenciais AWS estáticas no GitHub. Com `enabled: false`, nenhuma etapa de publicação é executada.
Configurações externas e limites do plano GitHub: `docs/maintainers/github.md`. Não presumir que uma configuração foi aplicada remotamente por existir um workflow local.

## Estilo e validação

Manter descrições da API curtas, factuais e sem histórico de conversa, backlog, decisões não implementadas ou instruções de gestão do repositório no site público. Preservar o visual Intelbras.
Executar verificações proporcionais à alteração. Reportar claramente o que foi validado localmente e o que depende do GitHub/AWS; nunca declarar deploy ou scanners como aprovados sem evidência.
