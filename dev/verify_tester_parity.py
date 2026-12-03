"""Compare the two real module compilations and native-rendered tester fixtures."""
from pathlib import Path
import hashlib
import json
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
modules = {name: root / 'launcher' / name for name in ('tester', 'app')}
result = {'classes': {}, 'fixtures': {}, 'suites': {}, 'manifests': {}}


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


for name, module in modules.items():
    manifest = ET.parse(module / 'build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml').getroot()
    namespace = '{http://schemas.android.com/apk/res/android}'
    activities = [item for item in manifest.findall('application/activity')
                  if item.get(namespace + 'name', '').endswith('.Native4kViewProbeActivity')]
    if len(activities) != 1 or activities[0].get(namespace + 'screenOrientation') != 'landscape' or activities[0].get(namespace + 'exported') != 'true':
        raise SystemExit(f'{name}: tester activity declaration differs from its launch contract')
    result['manifests'][name] = {'package': manifest.get('package'),
                               'activity': activities[0].get(namespace + 'name'),
                               'orientation': 'landscape', 'exported': True}
    report = module / 'build/test-results/testDebugUnitTest/TEST-com.gathin.tvhome.TesterEdgeCasesTest.xml'
    suite = ET.parse(report).getroot()
    if int(suite.get('tests', 0)) < 17 or any(int(suite.get(key, 0)) for key in ('failures', 'errors', 'skipped')):
        raise SystemExit(f'{name}: incomplete or failed edge-case suite')
    result['suites'][name] = {key: suite.get(key) for key in ('tests', 'failures', 'errors', 'skipped')}
    result['suites'][name]['cases'] = sorted(case.get('name') for case in suite.findall('testcase'))
    classes = module / 'build/intermediates/javac/debug/compileDebugJavaWithJavac/classes/com/gathin/tvhome'
    files = set(classes.glob('Native4kViewProbeActivity*.class'))
    files.update(classes.glob('DisplayModeMatrix*.class'))
    files.update(classes.glob('ResolutionModeChooser*.class'))
    if not files:
        raise SystemExit(f'{name}: compiled tester classes missing')
    result['classes'][name] = {path.name: digest(path) for path in sorted(files)}
    pictures = module / 'build/reports/tester-edgecases'
    result['fixtures'][name] = {filename: digest(pictures / filename) for filename in
                               ('long-details-top.png', 'long-exact-output.png', 'overflow-matrix-bottom.png')}

if result['suites']['tester'] != result['suites']['app']:
    raise SystemExit('Standalone and debug did not pass the same edge-case scenarios')
if result['classes']['tester'] != result['classes']['app']:
    raise SystemExit('Standalone and debug compiled tester classes differ')
if result['fixtures']['tester'] != result['fixtures']['app']:
    raise SystemExit('Standalone and debug rendered tester fixtures differ')
output = root / 'artifacts/tester-parity/result.json'
output.parent.mkdir(parents=True, exist_ok=True)
output.write_text(json.dumps(result, indent=2) + '\n')
print(f'Parity passed: {len(result["classes"]["tester"])} identical classes, '
      f'{len(result["fixtures"]["tester"])} identical native-rendered fixtures; '
      f'{result["suites"]["tester"]["tests"]} scenarios per variant. Report: {output}')
