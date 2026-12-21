# Usar a API na AWS

Com a infraestrutura provisionada, a imagem implantada e o [Parameter Store configurado](token.md), utilize o endereço HTTPS publicado pelo ambiente. O endereço é fornecido pela infraestrutura; não é o endpoint da Intelbras nem a URL do GitHub Pages.

## Verificar o serviço

Substitua o domínio abaixo pelo endereço real:

```sh
API_BASE_URL='https://api.exemplo.com'
curl --fail-with-body "${API_BASE_URL}/health"
```

A resposta esperada é `{"status":"UP"}`. Essa verificação confirma que o processo responde, mas não valida o token nem a conectividade com SSM ou Intelbras.

## Listar dispositivos

```sh
curl --fail-with-body --get "${API_BASE_URL}/dispositivos" \
  --data-urlencode 'tamanhoPagina=20' \
  --data-urlencode 'pagina=1' \
  --data-urlencode 'origem=todos'
```

A API busca o token no Parameter Store e consulta os dispositivos vinculados ou compartilhados com a conta Intelbras desse token. O retorno `200` contém o JSON da página, sem alterações. Não há banco de dados nem armazenamento dos dispositivos.

Para consultar outra página, altere `pagina`. O conteúdo e os metadados de paginação dependem da resposta Intelbras; a API não cria um formato próprio.

Não envie o token Intelbras no comando. A aplicação não implementa autenticação do consumidor neste momento; controles de acesso na entrada devem ser definidos pela infraestrutura antes de disponibilizar o serviço.

## Referência e erros

O Swagger da instância fica em `${API_BASE_URL}/swagger` e o contrato OpenAPI em `${API_BASE_URL}/v3/api-docs`, conforme as rotas liberadas pelo ingress. O Swagger permite executar consultas e, portanto, chamadas reais ao provedor.

| Resposta | Ação |
| --- | --- |
| `400` | Corrigir os parâmetros da consulta |
| `502` | Verificar acesso ao Parameter Store, validade do token e disponibilidade Intelbras |
| `504` | Verificar latência e conectividade; a consulta excedeu seu limite de tempo |

Consulte [Erros e disponibilidade](runbook.md) para limites, retries e diagnóstico.

A criação de EKS, balanceador, WAF, identidade IAM e parâmetro SSM pertence ao repositório de infraestrutura. Publicar uma imagem no ECR, por si só, não atualiza o Deployment: o cluster precisa de um mecanismo de rollout configurado pela infraestrutura.
