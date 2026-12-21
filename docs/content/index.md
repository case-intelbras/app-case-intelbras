<div class="service-hero" markdown>

<span class="service-eyebrow">CASA INTELIGENTE · API</span>

# API de dispositivos

Consulta paginada dos dispositivos vinculados ou compartilhados com uma conta Intelbras.

[Referência HTTP](api.md){ .md-button .md-button--primary }
[Início rápido](operacao-local.md){ .md-button }

</div>

## Endpoints

| Método | Rota | Resposta |
| --- | --- | --- |
| GET | `/dispositivos` | JSON da página consultada na Intelbras |
| GET | `/health` | Estado do processo |

## Consulta

```sh
curl 'http://localhost:8080/dispositivos?tamanhoPagina=20&pagina=1&origem=todos'
```

A resposta de sucesso é repassada sem transformação. Cada chamada retorna uma página; a API não agrega as páginas nem armazena os dispositivos.

Na AWS, a API lê o token Intelbras diretamente do Parameter Store. O cliente não precisa enviá-lo na consulta.

Consulte [Uso na AWS](uso-aws.md) para acessar a instância implantada.

## Acesso local

- Base URL: `http://localhost:8080`
- [Swagger UI](http://localhost:8080/swagger)
- [OpenAPI JSON](assets/openapi.json)

O Compose local usa o profile `mock` com WireMock e retorna dados fictícios.
