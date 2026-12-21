# Configuração do GitHub e publicação ECR

Configuração local preparada; nenhuma alteração de permissões, push ou publicação foi aplicada remotamente. O único mantenedor/aprovador previsto é `z1l60`.

## 1. Permissões e plano

No GitHub, configure o repositório `case-intelbras/app-case-intelbras` com acesso administrativo para `z1l60` e GitHub Actions habilitado.

Os recursos dependem do plano:

| Recurso | Público | Privado em organização |
| --- | --- | --- |
| Proteção da main/rulesets | Disponível no Free | Exige plano compatível, como Team |
| Pages | Disponível no Free | Exige plano compatível, como Team |
| Required reviewers no environment | Disponível nos planos atuais | Free/Pro/Team não disponibilizam essa regra em privados; verificar Enterprise |
| Secret scanning/push protection do repositório | Disponível para públicos | Depende de GitHub Secret Protection/plano compatível |

Não altere a visibilidade só por existir este guia. Se a aprovação por environment não estiver disponível, não habilite publicação ECR: o workflow exige reviewers e falhará antes de autenticar na AWS. Executar um workflow manualmente não substitui essa proteção.

Fontes: [branches protegidas](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches), [aprovação de deployments](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/review-deployments), [secret scanning](https://docs.github.com/en/code-security/concepts/secret-security/secret-scanning) e [Pages](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site).

## 2. Verificação antes do primeiro push

Os arquivos locais de credenciais, `docs/local-only/`, relatórios e o site gerado são ignorados. Eles não devem ser incluídos com `git add -f`. O workflow também rejeita arquivos locais proibidos que sejam adicionados ao índice.

```sh
python3 .github/scripts/checks.py paths
make preflight
```

`make preflight` cria uma cópia temporária dos arquivos elegíveis ao Git (incluindo arquivos novos), verifica segredos com Gitleaks e remove a cópia ao terminar. Não lê os arquivos ignorados. Os valores dos segredos são mascarados nos logs.

Para ativar o hook local:

```sh
git config core.hooksPath .githooks
```

O hook exige Docker em execução e varre o histórico antes do push. Hooks locais podem ser desativados pelo usuário; por isso, não substituem push protection e CI.

Envie a alteração em uma branch e abra PR para main. Não é necessário nem recomendado fazer o primeiro envio da aplicação diretamente na main. Revise `git diff --cached --stat` antes do commit. Nenhum token Intelbras ou credencial AWS precisa ser cadastrado no GitHub.

## 3. Main bloqueada

Em **Settings → Rules → Rulesets**, importe `.github/rulesets/main.json` ou crie um branch ruleset equivalente:

- Nome: `main-protection`; enforcement **Active**.
- Branch: `main`; sem bypass list.
- Restringir exclusão e force push.
- Exigir pull request para merge.
- **Required approvals: 0**, temporariamente, para um único mantenedor.
- Não habilitar aprovação do último push nem revisão obrigatória de CODEOWNERS enquanto não houver outro revisor.
- Exigir resolução das conversas de revisão.
- Exigir status checks **`Required checks`** (CI) e **`Documentation build`** (Documentation).
- Exigir branch atualizada antes do merge.
- Permitir squash merge.

Execute o primeiro PR/CI para o check aparecer na seleção. O job `Required checks` sempre agrega o resultado da CI. `Documentation build` executa em todos os PRs para main, sem filtro por caminho, evitando checks obrigatórios permanentemente pendentes.

Assim, o autor pode fazer merge do próprio PR depois dos checks; não pode fazer push direto na main. Quando houver outro revisor, altere approvals para 1, habilite descarte de aprovações antigas e, se desejado, revisão de CODEOWNERS/último push. O GitHub não permite aprovar o próprio PR.

`.github/CODEOWNERS` define `z1l60` como responsável, mas não impõe revisão obrigatória nesta configuração.

## 4. Secret scanning e bloqueio de push

Em **Settings → Security / Code security** (o nome pode aparecer como Code security and analysis):

1. Habilite **Secret scanning**.
2. Habilite **Push protection** no repositório.
3. Habilite alertas Dependabot e o dependency graph, se disponíveis.
4. Confira a aba **Security → Secret scanning** e as notificações de alertas.
5. Onde o plano permitir, restrinja bypass/delegue sua revisão; não use bypass para publicar um segredo real.

Push protection detecta padrões suportados de credenciais, não toda informação sensível. Não presuma que reconhece o token Intelbras. `.gitleaks.toml` complementa com padrão `Ot_...`, além das regras padrão. O hook bloqueia antes do envio; a CI bloqueia merge após detecção. Um segredo detectado deve ser revogado e removido do histórico conforme o caso, não apenas apagado do último arquivo.

Gitleaks é executado pela CLI livre, sem a action que pode exigir licença para organizações. Não adicione `GITLEAKS_LICENSE` ou credenciais de scanners para esse fluxo.

Fonte: [ativar push protection](https://docs.github.com/en/code-security/how-tos/secure-your-secrets/prevent-future-leaks/enable-push-protection).

## 5. CI e scanners

Em **Settings → Actions → General**:

- Habilite Actions e permita as actions referenciadas em `.github/workflows/`.
- Mantenha a permissão padrão do workflow como leitura. Os jobs concedem permissões adicionais pontualmente.
- Não habilite criação/aprovação automática de PRs pelo GITHUB_TOKEN.

As actions estão fixadas por commit (`.github/action-pins.json`) e os scanners por digest da imagem (`.github/tool-images.json`).

| Execução | Verificações |
| --- | --- |
| PR para main | Arquivos proibidos, segredos no histórico, testes + cobertura, SAST e SCA |
| Push na main / execução manual na main | As anteriores, mais imagem e DAST com WireMock |
| Publicação habilitada | Verifica configuração, verifica reviewers e aguarda aprovação no job final |

A CI executa testes com Maven/Java 21 uma vez e empacota o JAR aprovado com `deploy/ci/Dockerfile`. O build local completo continua em `Dockerfile`. Ao atualizar a imagem base ou opções de runtime, mantenha ambos consistentes.

- **SAST:** Semgrep, pack `p/java`, código Java da aplicação. Nível ERROR bloqueia; WARNING/INFO geram avisos. Esses níveis não são uma escala CVSS.
- **SCA:** Trivy rootfs sobre o JAR aprovado, incluindo dependências transitivas; o gate exige inventário Java no relatório. Recursos JS vendorizados não são cobertos como um lockfile npm; suas versões precisam ser mantidas separadamente.
- **Container:** Trivy sobre a imagem final. HIGH/CRITICAL bloqueiam, inclusive sem correção disponível; demais severidades são avisos.
- **DAST:** ZAP API Scan ativo, somente no ambiente descartável `deploy/ci`, com WireMock e sem token real. Risco alto bloqueia; demais achados geram avisos.
- Erro operacional, relatório ausente/inválido ou scan incompleto bloqueia; não é tratado como ausência de vulnerabilidade.

Os relatórios ficam nos artifacts por prazo curto. Diagnósticos dos gates apresentam regra/CVE, dependência, severidade e localização, sem corpo externo ou linhas de código contendo dados. Semgrep e ZAP têm relatórios reduzidos antes do upload. A CI não executa DAST na Intelbras nem carrega arquivos de `.secrets/`.

**Executar os workflows no GitHub ainda é necessário para comprovar o comportamento no runner e eventuais achados dos bancos de vulnerabilidades. Configurar um scanner não significa que o código/imagem passou no scan.**

## 6. Pages

1. **Settings → Pages → Build and deployment → Source: GitHub Actions**.
2. O build usa exclusivamente `docs/content/` e publica `docs/site/`.
3. Após merge na main, em **Actions → Documentation → Run workflow**, selecione main e marque `publish`.
4. O job usa o environment `github-pages`. Não é o environment de publicação ECR.
5. A URL esperada é `https://case-intelbras.github.io/app-case-intelbras/`.

Não acrescente informações administrativas a `docs/content/`. Este guia fica em `docs/maintainers`, fora do site da API. Abrir a documentação ou exportar OpenAPI não consulta dispositivos.

## 7. Configuração da publicação

`deployment.yaml`, na raiz, contém apenas identificadores não secretos:

```yaml
enabled: false
aws:
  account_id: ""
  region: ""
  role_arn: ""
ecr:
  repository: ""
```

Mantenha `enabled: false` nesta etapa. Nenhuma autenticação AWS, solicitação de aprovação ou publicação é executada com essa opção. Antes de habilitar, crie os recursos no repositório de infraestrutura, configure o environment e preencha os quatro identificadores.

A conta deve ser texto com 12 dígitos, a role deve pertencer à mesma conta e o repositório ECR deve existir na região informada. Este fluxo usa a partição AWS comercial (`arn:aws`).

## 8. Aprovação antes do ECR

Em **Settings → Environments → New environment**, crie **`ecr`**:

- **Required reviewers:** usuário `z1l60`.
- **Prevent self-review:** desmarcado, para permitir sua aprovação como único mantenedor.
- **Allow administrators to bypass configured protection rules:** desmarcado, se a opção estiver disponível.
- **Deployment branches and tags:** selected branches; permitir somente branch `main`, sem tags.
- Nenhuma chave AWS estática nos environment secrets.

A pausa ocorre antes do início do último job, **Publish ECR (manual approval)**. Jobs anteriores executam testes e scans, mas não possuem permissão OIDC. Na página da execução, use **Review deployments → ecr → Approve and deploy**.

O job só obtém credenciais AWS depois da aprovação. A imagem fica retida por 2 dias; se o artifact expirar antes da aprovação, execute a CI novamente. Ele baixa a imagem já validada, verifica o checksum e a publica com tag igual ao SHA completo do commit. Não reconstrói a imagem depois da aprovação e não publica `latest`.

A simples declaração `environment: ecr` não exige aprovação: Required reviewers precisa estar configurado no GitHub. Um job anterior consulta a configuração e bloqueia publicação se essa regra estiver ausente. Desabilitar publicação no YAML mantém todos esses jobs ignorados.

## 9. OIDC e IAM na AWS

Os recursos AWS ficam no repositório de infraestrutura. Não são provisionados por este projeto.

Provider:

- URL: `https://token.actions.githubusercontent.com`
- Audience: `sts.amazonaws.com`

A role deve confiar somente no environment deste repositório:

```json
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Principal": {"Federated": "arn:aws:iam::<ACCOUNT_ID>:oidc-provider/token.actions.githubusercontent.com"},
    "Action": "sts:AssumeRoleWithWebIdentity",
    "Condition": {"StringEquals": {
      "token.actions.githubusercontent.com:aud": "sts.amazonaws.com",
      "token.actions.githubusercontent.com:sub": "repo:case-intelbras/app-case-intelbras:environment:ecr"
    }}
  }]
}
```

Com environment, o subject usa `environment:ecr`, não `ref:refs/heads/main`. Por isso, a restrição a main precisa também estar configurada nas deployment branches do environment.

Permissões de push, restritas ao repositório ECR:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {"Effect": "Allow", "Action": "ecr:GetAuthorizationToken", "Resource": "*"},
    {
      "Effect": "Allow",
      "Action": ["ecr:BatchCheckLayerAvailability", "ecr:InitiateLayerUpload", "ecr:UploadLayerPart", "ecr:CompleteLayerUpload", "ecr:PutImage", "ecr:BatchGetImage"],
      "Resource": "arn:aws:ecr:<REGION>:<ACCOUNT_ID>:repository/<REPOSITORY>"
    }
  ]
}
```

Não conceda `ecr:*`, criação/exclusão de repositórios ou acesso a outros repositórios. Configure tags imutáveis no ECR; uma tentativa de sobrescrever o mesmo SHA pode falhar e não deve ser contornada com `latest` ou overwrite.

Fonte: [OIDC com AWS](https://docs.github.com/en/actions/how-tos/secure-your-work/security-harden-deployments/oidc-in-aws).

## 10. O que continua fora desta configuração

- Provisionamento ECR, IAM/OIDC e ambiente EKS.
- Rollout do EKS: push no ECR não atualiza o Deployment sozinho.
- Criação do parâmetro SSM e permissões IAM/KMS do workload. A aplicação já lê o SecureString diretamente; veja [Autenticação](../content/token.md).
- Renovação automática do token e webhook Slack.
- Alteração remota da visibilidade, rulesets, secrets/settings ou ativação do Pages.

Essas etapas não foram executadas pelo preparo local.

## Validação local do preparo inicial

Registro anterior à integração com o SDK AWS; alterações de dependências e imagem exigem nova validação na pipeline.

- Workflows: actionlint 1.7.12, sem erros.
- Gates de configuração/segurança: 11 testes aprovados.
- Pré-push: 66 arquivos elegíveis e histórico Git existente verificados; nenhum segredo detectado.
- SAST Java: nenhum achado reportado.
- SCA: 62 pacotes Java identificados; nenhuma vulnerabilidade reportada.
- Container: após atualização dos pacotes Alpine, 73 pacotes de sistema e 62 pacotes Java identificados; nenhuma vulnerabilidade reportada no novo scan.
- DAST com WireMock: seis avisos (médio/baixo/informativo), sem achados bloqueantes.
- Imagem corrigida: usuário 10001, saúde e consulta ao mock verificadas.

Esses resultados são locais. Workflows no runner GitHub, importação do ruleset, proteção efetiva do environment e OIDC/ECR dependem da configuração externa e ainda não foram executados. A publicação permanece desativada. Nenhuma consulta ao provedor real foi feita neste preparo.
