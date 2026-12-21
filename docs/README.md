# Manutenção da documentação

O conteúdo publicado fica em `docs/content/`; o build gera `docs/site/`. Configuração, recursos e scripts ficam em `docs/`.

## Build e prévia

Na raiz do projeto:

```sh
make docs-build
make docs-serve
# http://localhost:8000/app-case-intelbras/
make docs-stop
```

O build usa MkDocs em container e valida a configuração e os links com `--strict`.

## Atualizar OpenAPI

Com a aplicação local em execução:

```sh
make docs-sync-api
make docs-build
```

O script consulta somente `/v3/api-docs` e atualiza `docs/content/assets/openapi.json`. Não executa consultas de dispositivos.

## Publicar

Em **Settings → Pages**, selecione **GitHub Actions**. Após o merge na main, execute o workflow **Documentation** com `publish` marcado. A publicação usa o environment `github-pages`.

O workflow fica em `.github/workflows/docs.yml`. Todos os PRs para main e alterações em `docs/` na main validam o site; a publicação é manual.
