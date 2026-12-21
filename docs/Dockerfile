FROM python:3.12-slim
WORKDIR /workspace
COPY requirements.txt /tmp/docs-requirements.txt
RUN pip install --no-cache-dir -r /tmp/docs-requirements.txt
EXPOSE 8000
CMD ["mkdocs", "serve", "--config-file", "docs/mkdocs.yml", "--dev-addr", "0.0.0.0:8000"]
