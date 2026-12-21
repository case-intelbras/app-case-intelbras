# Erros e disponibilidade

## Respostas de erro

| HTTP | Condição | Corpo |
| --- | --- | --- |
| `400` | Página ou tamanho não positivos; origem em branco | `{"error":"invalid_pagination"}` |
| `400` | Tipo inválido, como `pagina=abc` | Resposta padrão do Spring |
| `502` | Falha na integração, resposta vazia ou erro de credencial | `{"error":"upstream_unavailable"}` |
| `504` | Timeout da consulta | `{"error":"upstream_timeout"}` |

O corpo de erro recebido da Intelbras não é repassado ao consumidor nem registrado nos logs da aplicação.

## Timeouts e retries

- Timeout por tentativa: **15 segundos**.
- Limite total, incluindo retries e backoff: **30 segundos**.
- Até **3 retries** para 5xx, falha de transporte ou timeout.
- Respostas 4xx do provedor não têm retry.

A leitura do SSM tem limite de 5 segundos e uma única tentativa, sem retry do SDK. Falhas dessa leitura retornam `502`. O orçamento total inclui a leitura do token.

O limite total pode interromper a consulta antes de completar todas as tentativas.

## Saúde

| Endpoint | Verifica |
| --- | --- |
| `/health` | Processo respondendo |
| `/actuator/health` | Indicadores do Spring Actuator |
| `/actuator/health/liveness` | Processo vivo |
| `/actuator/health/readiness` | Aplicação pronta para receber tráfego |

As verificações não consultam a Intelbras nem o Parameter Store. A aplicação pode permanecer saudável durante uma falha do provedor.

## Diagnóstico local

```sh
docker compose -f deploy/local/compose.yaml ps
docker compose -f deploy/local/compose.yaml logs --tail 50 app
```

Os logs usam JSON. O evento `intelbras_request_failed` informa `upstream_failure` ou `timeout`.

Em caso de `502`, verifique a configuração do provedor e o permissão IAM, o nome e o tipo SecureString do parâmetro no Parameter Store. Em caso de `504`, verifique conectividade e disponibilidade do provedor antes de repetir a consulta.

## Diagnóstico na AWS

Verifique os logs do container pelo mecanismo de observabilidade do cluster. Para `502`, confirme região, nome do parâmetro, identidade do pod, permissões SSM/KMS e conectividade. Um `401` ou `403` da Intelbras também é convertido em `502`; valide a credencial no Parameter Store. Não inclua o token em comandos, logs ou chamados de suporte.
