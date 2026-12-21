# Autenticação e token

A aplicação consulta a Intelbras com `Authorization: Bearer <token>`. O consumidor de `/dispositivos` não fornece esse token: a API o obtém diretamente do **AWS Systems Manager Parameter Store**.

## Configuração na AWS

Antes de iniciar a aplicação, a infraestrutura deve disponibilizar:

1. Um parâmetro do tipo **SecureString** com um token Intelbras válido, sem o prefixo `Bearer` e sem espaços ou quebras de linha.
2. Uma identidade IAM para o workload, usando EKS Pod Identity ou IRSA.
3. Permissão `ssm:GetParameter` restrita ao ARN desse parâmetro. Se o parâmetro usar chave KMS própria, conceda também `kms:Decrypt` na chave e ajuste sua key policy.
4. Acesso de rede ao SSM e ao endpoint HTTPS da Intelbras. IRSA também precisa acessar STS; a solução de rede pertence à infraestrutura.

Exemplo de permissão de leitura, substituindo região, conta e caminho pelos valores do ambiente:

```json
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Action": "ssm:GetParameter",
    "Resource": "arn:aws:ssm:us-east-1:123456789012:parameter/casa-inteligente/intelbras/token"
  }]
}
```

O exemplo não inclui `kms:Decrypt`; acrescente essa permissão quando utilizar chave KMS própria. O token deve ser cadastrado por um mecanismo seguro de gestão de segredos, sem passar seu valor em comandos versionados.

Configure no Deployment somente os identificadores:

| Variável | Valor |
| --- | --- |
| `AWS_REGION` | Região do parâmetro, por exemplo `us-east-1` |
| `INTELBRAS_SSM_PARAMETER` | Nome completo do parâmetro, por exemplo `/casa-inteligente/intelbras/token` |
| `INTELBRAS_BASE_URL` | Opcional; padrão `https://api-casainteligente.intelbras.com.br` |
| `AWS_EC2_METADATA_DISABLED` | Recomendado `true` no EKS para impedir uso acidental da role do nó |

O profile `mock` deve permanecer desativado no ambiente AWS. A aplicação falha ao iniciar se região ou nome do parâmetro não estiverem configurados.

Não é necessário montar segredo em volume, criar arquivo de token ou colocar o valor em variável de ambiente. A identidade do workload é diferente da role OIDC usada pelo GitHub para publicar imagens no ECR.

## Leitura e substituição

A cada tentativa de consulta de dispositivos, a aplicação chama `GetParameter` com `WithDecryption=true`. O token fica em memória durante a requisição, é enviado somente ao provedor e não é persistido pela aplicação.

Não há cache de token. Ao atualizar o SecureString no Parameter Store, a próxima leitura usa o valor atualizado, sem reiniciar os pods. Cada tentativa faz uma leitura SSM, o que deve ser considerado no volume e nos custos de requisições.

Falha de acesso, parâmetro ausente, tipo diferente de SecureString ou valor inválido impedem a consulta à Intelbras e resultam em `502`. A mensagem pública não inclui o token nem detalhes da AWS.

## Expiração

A aplicação **não renova o token automaticamente**. Atualizar o Parameter Store e renovar a credencial na Intelbras são operações diferentes. Um processo externo deve obter um token válido e atualizar o mesmo parâmetro antes da expiração.

Respostas 4xx da Intelbras, incluindo rejeição de credencial, não têm retry. Um token expirado resulta em `502`; repetir a consulta não o renova.

## Ambiente local

O Compose usa o profile `mock`, sem cliente SSM e sem token. Os testes automatizados simulam o Parameter Store e a Intelbras; não usam credenciais reais.
