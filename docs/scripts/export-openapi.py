"""Fetch only API metadata; never invokes business endpoints or reads a token."""
import argparse
import json
from pathlib import Path
from urllib.request import urlopen

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--url", default="http://127.0.0.1:8080/v3/api-docs")
args = parser.parse_args()
with urlopen(args.url, timeout=15) as response:
    spec = json.load(response)
if "openapi" not in spec or "/dispositivos" not in spec.get("paths", {}):
    raise SystemExit("Resposta OpenAPI inesperada; arquivo não alterado.")
spec["servers"] = [{"url": "http://localhost:8080", "description": "Aplicação local — Compose com profile mock"}]
target = Path(__file__).resolve().parents[1] / "content/assets/openapi.json"
target.write_text(json.dumps(spec, ensure_ascii=False, indent=2) + "\n")
print("Contrato atualizado; somente /v3/api-docs foi consultado.")
