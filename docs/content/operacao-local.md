# Executar localmente

Requer Docker em execução e Docker Compose v2. Java 21 e Maven são usados dentro do container; não precisam estar instalados na máquina.

## Iniciar a aplicação

Na raiz do repositório:

```sh
docker build -t case-intelbras:local .
docker compose -f deploy/local/compose.yaml up -d --no-build --wait
```

O build compila a aplicação, executa os testes e valida a cobertura mínima de 90%. O Compose inicia a API na porta **8080** e o WireMock, que simula a Intelbras com dados fictícios. Não é necessário configurar token ou conta AWS.

Se tiver `make` instalado, `make up` executa os mesmos passos.

## Consultar uma página

```sh
curl --get 'http://localhost:8080/dispositivos' \
  --data-urlencode 'tamanhoPagina=20' \
  --data-urlencode 'pagina=1' \
  --data-urlencode 'origem=todos'
```

| Parâmetro | Tipo | Padrão | Regra |
| --- | --- | --- | --- |
| `tamanhoPagina` | inteiro | `20` | Maior que zero |
| `pagina` | inteiro | `1` | Maior que zero |
| `origem` | texto | `todos` | Não pode ser vazio ou conter somente espaços; encaminhado ao provedor |

Sem parâmetros, `GET /dispositivos` utiliza os valores padrão. Para consultar a próxima página na integração real, incremente `pagina`. Cada requisição consulta somente uma página; a API não agrega resultados.

A simulação local devolve um exemplo fixo:

```json
{"dispositivos":[{"id":"dispositivo-ficticio","nome":"Lâmpada de teste"}]}
```

Esse exemplo não define o schema da Intelbras. Na integração real, o JSON recebido é devolvido sem transformação.

## Explorar e verificar

Abra [Swagger UI](http://localhost:8080/swagger) para consultar as descrições e executar requisições no ambiente local. O contrato JSON está em [OpenAPI](http://localhost:8080/v3/api-docs).

```sh
curl http://localhost:8080/health
# {"status":"UP"}
docker compose -f deploy/local/compose.yaml logs --tail 50 app
```

## Encerrar

```sh
docker compose -f deploy/local/compose.yaml down
```

A execução local usa explicitamente o profile Spring `mock`. Sem esse profile, a aplicação exige [configuração AWS e Parameter Store](token.md).
