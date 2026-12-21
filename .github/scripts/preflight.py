"""Scan an isolated copy of Git-eligible files, including untracked project files."""
import json
import shutil
import subprocess
import tempfile
from pathlib import Path
from checks import audit_paths

root = Path(__file__).resolve().parents[2]
files = audit_paths(root)
scratch = root / '.security-reports'
scratch.mkdir(exist_ok=True)
with tempfile.TemporaryDirectory(prefix='preflight-', dir=scratch) as folder:
    snapshot = Path(folder)
    for filename in files:
        source = root / filename
        if source.is_file():
            target = snapshot / filename
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(source, target)
    result = subprocess.run([
        'docker', 'run', '--rm', '-v', f'{snapshot}:/repo:ro',
        json.loads((root / '.github/tool-images.json').read_text())['gitleaks'], 'dir', '/repo',
        '--config', '/repo/.gitleaks.toml', '--redact=100', '--no-banner'
    ])
    raise SystemExit(result.returncode)
