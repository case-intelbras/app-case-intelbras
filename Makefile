DOCKER ?= docker
TEST_IMAGE ?= maven:3.9.11-eclipse-temurin-21
COMPOSE = $(DOCKER) compose -f deploy/local/compose.yaml
.PHONY: build up down test smoke wrapper reports
build:
	$(DOCKER) build -t case-intelbras:local .
up: build
	$(COMPOSE) up -d --no-build --wait --wait-timeout 60
down:
	$(COMPOSE) down
test:
	$(DOCKER) run --rm -v "$(CURDIR):/workspace" -w /workspace $(TEST_IMAGE) mvn --batch-mode --no-transfer-progress clean verify
smoke:
	curl --fail --silent --show-error http://localhost:8080/health
	curl --fail --silent --show-error http://localhost:8080/dispositivos
wrapper:
	$(DOCKER) run --rm -v "$(CURDIR):/workspace" -w /workspace maven:3.9.11-eclipse-temurin-21 mvn --batch-mode --no-transfer-progress org.apache.maven.plugins:maven-wrapper-plugin:3.3.4:wrapper -Dmaven=3.9.11 -Dtype=only-script
reports:
	$(DOCKER) build --target build -t case-intelbras:build .
	@mkdir -p target
	$(DOCKER) run --rm -v "$(CURDIR)/target:/reports" --entrypoint sh case-intelbras:build -c 'rm -rf /reports/site /reports/surefire-reports && cp -R /workspace/target/site /workspace/target/surefire-reports /reports/'

.PHONY: docs-image docs-build docs-serve docs-stop docs-sync-api
docs-image:
	$(DOCKER) build -f docs/Dockerfile -t case-intelbras-docs:local docs
docs-build: docs-image
	$(DOCKER) run --rm -v "$(CURDIR)/docs:/workspace/docs" case-intelbras-docs:local mkdocs build --strict --config-file docs/mkdocs.yml
docs-serve: docs-image
	$(DOCKER) run --rm -d --name case-intelbras-docs -p 127.0.0.1:8000:8000 -v "$(CURDIR)/docs:/workspace/docs" case-intelbras-docs:local
docs-stop:
	$(DOCKER) stop case-intelbras-docs
docs-sync-api:
	python3 docs/scripts/export-openapi.py

.PHONY: preflight
preflight:
	python3 .github/scripts/preflight.py
