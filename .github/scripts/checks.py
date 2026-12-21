"""CI gates. Report identifiers only: never print source lines, payloads or secrets."""
import argparse
import json
import os
import re
import subprocess
import sys
from pathlib import Path


def notice(level, message):
    safe = str(message).replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
    print(f"::{level}::{safe}")


def audit_paths(root=Path('.')):
    raw = subprocess.check_output(['git', 'ls-files', '--cached', '--others', '--exclude-standard', '-z'], cwd=root)
    files = sorted(set(p for p in raw.decode().split('\0') if p))
    blocked = []
    for filename in files:
        p = Path(filename)
        if (root / p).is_symlink():
            raise ValueError('Link simbólico não permitido no inventário de publicação: ' + filename)
        if (p.parts[0] in {'.secrets', '.aws'} or filename.startswith(('docs/local-only/', 'target/', 'docs/site/', '.security-reports/'))
                or p.suffix.lower() in {'.docx', '.pem', '.key'}
                or (p.name.startswith('.env') and p.name != '.env.example')):
            blocked.append(filename)
    if blocked:
        for name in blocked:
            notice('error', 'Arquivo local/credencial não permitido no Git: ' + name)
        raise ValueError('Remova os arquivos proibidos do índice antes de publicar.')
    print(f'Inventário aprovado: {len(files)} arquivos elegíveis; arquivos ignorados não são lidos.')
    return files


def deployment(path):
    import yaml
    try:
        config = yaml.safe_load(Path(path).read_text())
    except yaml.YAMLError:
        raise ValueError('deployment.yaml inválido; revise a sintaxe YAML.') from None
    if not isinstance(config, dict) or not isinstance(config.get('enabled'), bool):
        raise ValueError('deployment.yaml exige enabled booleano.')
    aws = config.get('aws') or {}
    ecr = config.get('ecr') or {}
    if not isinstance(aws, dict) or not isinstance(ecr, dict):
        raise ValueError('aws e ecr devem ser mapas YAML.')
    if set(config) - {'enabled', 'aws', 'ecr'} or set(aws) - {'account_id', 'region', 'role_arn'} or set(ecr) - {'repository'}:
        raise ValueError('deployment.yaml contém campos não suportados; use somente os identificadores previstos.')
    if not config['enabled']:
        return {'enabled': 'false'}
    account = str(aws.get('account_id', ''))
    region = str(aws.get('region', ''))
    role = str(aws.get('role_arn', ''))
    repository = str(ecr.get('repository', ''))
    if not re.fullmatch(r'\d{12}', account):
        raise ValueError('Preencha aws.account_id com 12 dígitos entre aspas.')
    if not re.fullmatch(r'[a-z]{2}(?:-[a-z]+)+-\d+', region):
        raise ValueError('Preencha aws.region com uma região AWS válida.')
    if not re.fullmatch(r'arn:aws:iam::' + account + r':role/[A-Za-z0-9+=,.@_/-]+', role):
        raise ValueError('Preencha aws.role_arn com role da mesma conta (partição aws).')
    if not re.fullmatch(r'[a-z0-9]+(?:[._/-][a-z0-9]+)*', repository):
        raise ValueError('Preencha ecr.repository com um nome ECR válido.')
    return {'enabled': 'true', 'account': account, 'region': region, 'role': role, 'repository': repository}


def approval(config):
    rules = [r for r in config.get('protection_rules', []) if r.get('type') == 'required_reviewers']
    if not any(r.get('reviewers') for r in rules):
        raise ValueError('Environment ecr sem Required reviewers. Publicação bloqueada; configure o aprovador no GitHub.')
    print('Environment ecr possui aprovação obrigatória configurada.')


def report(kind, data, require_java=False, require_os=False):
    blocked = 0
    count = 0
    if kind == 'semgrep':
        if 'results' not in data or data.get('errors'):
            raise ValueError('SAST incompleto ou com erro operacional; consulte o diagnóstico do scanner.')
        for result in data['results']:
            severity = result['extra'].get('severity', 'UNKNOWN').upper()
            if severity not in {'ERROR', 'WARNING', 'INFO'}:
                raise ValueError('SAST com severidade desconhecida.')
            high = severity == 'ERROR'
            notice('error' if high else 'warning', f'SAST {severity}: {result.get("check_id")} em {result.get("path")}:{result.get("start", {}).get("line", "?")}')
            blocked += int(high)
            count += 1
    elif kind == 'trivy':
        if 'SchemaVersion' not in data or 'ArtifactName' not in data:
            raise ValueError('Relatório Trivy inválido/incompleto.')
        if require_java and not any(r.get('Type') == 'jar' and r.get('Packages') for r in data.get('Results') or []):
            raise ValueError('Scan não comprovou análise das dependências Java do JAR.')
        if require_os and not any(r.get('Class') == 'os-pkgs' and r.get('Packages') for r in data.get('Results') or []):
            raise ValueError('Scan não comprovou inventário dos pacotes do sistema operacional.')
        for result in data.get('Results') or []:
            for finding in result.get('Vulnerabilities') or []:
                severity = finding.get('Severity', 'UNKNOWN').upper()
                high = severity in {'HIGH', 'CRITICAL'}
                notice('error' if high else 'warning', f'{severity}: {finding.get("VulnerabilityID")} em {finding.get("PkgName")} ({finding.get("InstalledVersion")}); correção: {finding.get("FixedVersion") or "não informada"}')
                blocked += int(high)
                count += 1
    elif kind == 'zap':
        if not data.get('site'):
            raise ValueError('DAST não produziu relatório de um alvo; scan não comprovado.')
        for site in data['site']:
            for finding in site.get('alerts') or []:
                risk = int(finding.get('riskcode', -1))
                if risk < 0:
                    raise ValueError('DAST com risco não reconhecido.')
                high = risk >= 3
                notice('error' if high else 'warning', f'DAST risco {risk}: regra {finding.get("pluginid")} — {finding.get("name", "alerta")}')
                blocked += int(high)
                count += 1
    else:
        raise ValueError('Tipo de relatório desconhecido.')
    print(f'{kind}: {count} achados; {blocked} bloqueantes. Nenhum payload ou trecho de código foi impresso.')
    return blocked == 0


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mode', choices=['paths', 'deployment', 'approval', 'semgrep', 'trivy', 'zap'])
    parser.add_argument('file', nargs='?')
    parser.add_argument('--require-java', action='store_true')
    parser.add_argument('--require-os', action='store_true')
    args = parser.parse_args()
    if args.mode == 'paths':
        audit_paths()
    elif args.mode == 'deployment':
        values = deployment(args.file or 'deployment.yaml')
        if os.environ.get('GITHUB_OUTPUT'):
            with open(os.environ['GITHUB_OUTPUT'], 'a') as output:
                for key, value in values.items():
                    output.write(f'{key}={value}\n')
        print('Publicação ECR: ' + ('habilitada' if values['enabled'] == 'true' else 'desativada; AWS não será acessada.'))
    elif args.mode == 'approval':
        approval(json.loads(Path(args.file).read_text()))
    else:
        path = Path(args.file)
        data = json.loads(path.read_text())
        if args.mode == 'semgrep':
            data = {
                'results': [dict(check_id=r.get('check_id'), path=r.get('path'), start=r.get('start') or {},
                                 extra={'severity': r.get('extra', {}).get('severity', 'UNKNOWN')})
                            for r in data.get('results', [])],
                'errors': ([{'type': e.get('type', 'scanner_error')} for e in data.get('errors', [])]
                           + ([] if 'results' in data else [{'type': 'invalid_report'}]))
            }
            path.write_text(json.dumps(data, indent=2) + '\n')
        elif args.mode == 'zap':
            data = {'site': [{'alerts': [{k: a.get(k) for k in ['riskcode', 'pluginid', 'name']}
                                        for a in site.get('alerts', [])]}
                             for site in data.get('site', [])]}
            Path('.security-reports/zap-sanitized.json').write_text(json.dumps(data, indent=2) + '\n')
        if not report(args.mode, data, args.require_java, args.require_os):
            return 1
    return 0


if __name__ == '__main__':
    try:
        sys.exit(main())
    except (ValueError, OSError, KeyError, TypeError) as error:
        notice('error', str(error))
        sys.exit(1)
