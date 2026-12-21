# Integração

A aplicação recebe uma consulta HTTP, obtém a credencial no Parameter Store e consulta uma página de dispositivos na Intelbras.

```mermaid
sequenceDiagram
    participant C as Cliente
    participant A as API no EKS
    participant S as AWS Parameter Store
    participant I as Intelbras
    C->>A: GET /dispositivos + parâmetros
    A->>S: GetParameter (WithDecryption=true)
    S-->>A: Token SecureString descriptografado
    A->>I: POST HTTPS + Bearer + paginação JSON
    I-->>A: JSON da página
    A-->>C: Mesmo JSON
```

## Requisição ao provedor

```http
POST /produtos/listar-dispositivos/v1
Content-Type: application/json
Authorization: Bearer <token>
```

```json
{"tamanhoPagina":20,"pagina":1,"origem":"todos"}
```

Os parâmetros recebidos por query string são enviados no corpo JSON. A resposta de sucesso é repassada como recebida; não há transformação de campos ou persistência dos dispositivos. O limite de resposta em memória é **2 MiB**.

A leitura SSM ocorre em uma thread destinada a operações bloqueantes, sem bloquear o event loop HTTP. O token não é salvo em disco nem mantido em cache. Falhas de SSM são sanitizadas e não acionam uma chamada ao provedor.

## Simulação local

O profile `mock` substitui a fonte de token por uma implementação sem credencial. O WireMock substitui a Intelbras. A consulta HTTP, o POST de paginação, os limites e o tratamento de erros seguem o mesmo fluxo da aplicação.

Os testes de integração também simulam o SSM para verificar leitura com descriptografia, troca de token sem reinício e falhas de acesso, sem chamadas AWS reais.
