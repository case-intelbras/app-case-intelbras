import contextlib
import importlib.util
import io
import tempfile
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location('checks', Path(__file__).with_name('checks.py'))
checks = importlib.util.module_from_spec(spec)
spec.loader.exec_module(checks)


class GatesTest(unittest.TestCase):
    def setUp(self):
        self.logs = contextlib.redirect_stdout(io.StringIO())
        self.logs.__enter__()
        self.addCleanup(self.logs.__exit__, None, None, None)

    def config(self, text):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'deployment.yaml'
            path.write_text(text)
            return checks.deployment(path)

    def test_disabled_publication_accepts_empty_identifiers(self):
        self.assertEqual(self.config('enabled: false\naws: {}\necr: {}'), {'enabled': 'false'})

    def test_rejects_malformed_yaml_and_non_boolean_flag(self):
        with self.assertRaisesRegex(ValueError, 'sintaxe YAML'):
            self.config('enabled: [')
        with self.assertRaises(ValueError):
            self.config('enabled: "false"')

    def test_rejects_credentials_in_identifier_configuration(self):
        with self.assertRaisesRegex(ValueError, 'campos não suportados'):
            self.config('enabled: false\naws: {access_key: placeholder}')

    def test_enabled_publication_rejects_empty_identifiers(self):
        with self.assertRaises(ValueError):
            self.config('enabled: true\naws: {}\necr: {}')

    def test_valid_configuration_uses_same_account_in_role(self):
        text = '''enabled: true
aws:
  account_id: "123456789012"
  region: sa-east-1
  role_arn: arn:aws:iam::123456789012:role/github-ecr
ecr:
  repository: case/app
'''
        self.assertEqual(self.config(text)['enabled'], 'true')
        with self.assertRaises(ValueError):
            self.config(text.replace('::123456789012:', '::999999999999:'))

    def test_publication_requires_environment_reviewers(self):
        for data in [{}, {'protection_rules': [{'type': 'required_reviewers', 'reviewers': []}]}]:
            with self.assertRaises(ValueError):
                checks.approval(data)
        checks.approval({'protection_rules': [{'type': 'required_reviewers', 'reviewers': [{'type': 'User'}]}]})

    def test_semgrep_errors_block_but_warnings_do_not(self):
        result = {'results': [{'check_id': 'example', 'path': 'App.java', 'start': {'line': 1}, 'extra': {'severity': 'WARNING'}}], 'errors': []}
        self.assertTrue(checks.report('semgrep', result))
        result['results'][0]['extra']['severity'] = 'ERROR'
        self.assertFalse(checks.report('semgrep', result))
        with self.assertRaises(ValueError):
            checks.report('semgrep', {'errors': []})

    def test_trivy_high_and_critical_block_even_without_fix(self):
        data = {'SchemaVersion': 2, 'ArtifactName': 'app', 'Results': [{'Vulnerabilities': [{'Severity': 'HIGH', 'VulnerabilityID': 'CVE-example'}]}]}
        self.assertFalse(checks.report('trivy', data))
        data['Results'][0]['Vulnerabilities'][0]['Severity'] = 'CRITICAL'
        self.assertFalse(checks.report('trivy', data))
        data['Results'][0]['Vulnerabilities'][0]['Severity'] = 'LOW'
        self.assertTrue(checks.report('trivy', data))
        with self.assertRaises(ValueError):
            checks.report('trivy', {})

    def test_jar_inventory_must_be_proven(self):
        data = {'SchemaVersion': 2, 'ArtifactName': 'app', 'Results': None}
        with self.assertRaisesRegex(ValueError, 'dependências Java'):
            checks.report('trivy', data, require_java=True)
        data['Results'] = [{'Type': 'jar', 'Packages': [{'Name': 'spring-boot'}]}]
        self.assertTrue(checks.report('trivy', data, require_java=True))

    def test_container_scan_requires_os_inventory(self):
        data = {'SchemaVersion': 2, 'ArtifactName': 'app', 'Results': [{'Type': 'jar', 'Packages': [{'Name': 'app'}]}]}
        with self.assertRaisesRegex(ValueError, 'sistema operacional'):
            checks.report('trivy', data, require_java=True, require_os=True)
        data['Results'].append({'Class': 'os-pkgs', 'Packages': [{'Name': 'musl'}]})
        self.assertTrue(checks.report('trivy', data, require_java=True, require_os=True))

    def test_zap_requires_target_and_blocks_high_risk(self):
        with self.assertRaises(ValueError):
            checks.report('zap', {'site': []})
        data = {'site': [{'alerts': [{'riskcode': '2', 'pluginid': 'example'}]}]}
        self.assertTrue(checks.report('zap', data))
        data['site'][0]['alerts'][0]['riskcode'] = '3'
        self.assertFalse(checks.report('zap', data))


if __name__ == '__main__':
    unittest.main()
