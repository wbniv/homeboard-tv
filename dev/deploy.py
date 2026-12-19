#!/usr/bin/env python3
"""Freeze a numbered build and run one complete coordinator-owned deployment."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tarfile


# The coordinator's default per-APK upload limit (apk_policy.MAX_APK). Above it, LARGE_APK must be named.
DEFAULT_APK_LIMIT = 64 * 1024 * 1024
# What a public release's source archive holds besides top-level files: everything the app is built from.
SOURCE_ROOTS = ('launcher/', 'docs/upstream/', 'vendor/pythaidate/', 'vendor/libadb-android/', 'vendor/spake2-java/', 'vendor/patches/',
                'cleanup/profiles/')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--device', required=True, help='Comma-separated coordinator devices; one frozen APK for all')
    parser.add_argument('--recipe', required=True)
    parser.add_argument('--variant', choices=['debug', 'release', 'tester'], default='debug')
    args = parser.parse_args()
    devices = list(dict.fromkeys(device.strip() for device in args.device.split(',') if device.strip()))
    if not devices:
        parser.error('At least one device is required')
    root = Path(__file__).resolve().parent.parent
    recipe = (root / args.recipe).resolve()
    if not recipe.is_file():
        parser.error(f'Missing recipe: {recipe}')
    properties = dict(line.split('=', 1) for line in (root / 'version.properties').read_text().splitlines() if line)
    code = int(properties['version_code'])
    name = f"{properties['major']}.{properties['minor']}.{code}"
    tester = args.variant == 'tester'
    output = root / ('launcher/tester/build/outputs/apk/debug' if tester
                     else f'launcher/app/build/outputs/apk/{args.variant}')
    metadata = json.loads((output / 'output-metadata.json').read_text())
    artifact, = metadata['elements']
    if artifact['versionCode'] != code or artifact['versionName'] != name:
        parser.error('APK metadata does not match version.properties; rebuild before deploying')
    app = ('homeboard-4k-tester' if tester else
           'homeboard-tv-public' if args.variant == 'release' else 'homeboard-tv')
    activity = 'com.gathin.tvhome.Native4kViewProbeActivity' if tester else 'com.gathin.tvhome.MainActivity'
    verification = None
    if args.variant == 'release':
        verification = json.loads((root / 'artifacts/release-verification.json').read_text())
        if verification['sha256'] != hashlib.sha256((output / artifact['outputFile']).read_bytes()).hexdigest():
            parser.error('Release verification does not match APK bytes')
        if verification['packageId'] != 'net.biohack.homeboard' or verification['versionCode'] != code:
            parser.error('Unexpected public package or version')
    destination = root / 'artifacts/deployments' / name
    if destination.exists():
        parser.error(f'{name} already has a deployment artifact; use task deploy to bump again')

    def task(command, *variables, capture=False):
        # Task includes export WF_CC_* values. A nested Task otherwise inherits empty
        # APP/APK/JOB values ahead of the child adapter's explicitly supplied arguments.
        env = os.environ.copy()
        for parameter in ('REPLACE RECIPE DEVICE POOL POOL_MODE SELECTOR JOB BATCH OUT '
                          'APP APK ACTIVITY WORKFLOW VALIDATOR DURATION DRY_RUN TEXT '
                          'RETRY SCENE REINSTALL APK_ARGS LARGE_APK').split():
            env.pop('WF_CC_' + parameter, None)
        return subprocess.run(['task', f'chromecast:{command}', *variables], cwd=root,
                              env=env, check=True, text=True,
                              stdout=subprocess.PIPE if capture else None)

    task('devices')
    task('queue')
    destination.mkdir(parents=True)
    apk = destination / 'homeboard.apk'
    shutil.copyfile(output / artifact['outputFile'], apk)
    recipe_data = json.loads(recipe.read_text())
    recipe_data['app'] = app
    (destination / 'recipe.json').write_text(json.dumps(recipe_data, indent=2) + '\n')
    record = {'versionName': name, 'versionCode': code, 'devices': devices, 'targets': {},
              'apk': str(apk), 'variant': args.variant, 'app': app,
              'verification': verification, 'sha256': hashlib.sha256(apk.read_bytes()).hexdigest(),
              'base_commit': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=root, text=True).strip(),
              'local_changes': subprocess.check_output(['git', 'status', '--short'], cwd=root, text=True).splitlines()}
    source_files = [path for path in (root / 'launcher').rglob('*') if path.is_file()
                    and 'build' not in path.relative_to(root).parts and '.gradle' not in path.relative_to(root).parts]
    (destination / 'source-sha256.json').write_text(json.dumps({str(path.relative_to(root)): hashlib.sha256(path.read_bytes()).hexdigest()
                                                             for path in sorted(source_files)}, indent=2) + '\n')
    if args.variant == 'release':
        # Archive current tracked bytes, including the deployment's version bump.
        # The base commit alone cannot describe a build with working-tree changes.
        tracked = subprocess.check_output(['git', 'ls-files', '-z'], cwd=root).decode().split('\0')
        with tarfile.open(destination / 'source.tar.gz', 'w:gz') as archive:
            for relative in tracked:
                # Publish app build inputs and license/provenance records, not
                # household/device evidence or unrelated companion development.
                if '/' in relative and not relative.startswith(SOURCE_ROOTS) and relative != 'dev/container.sh':
                    continue
                if relative and (root / relative).is_file():
                    archive.add(root / relative, arcname=relative, recursive=False)

    def save_record():
        (destination / 'deployment.json').write_text(json.dumps(record, indent=2) + '\n')

    save_record()
    # The coordinator refuses an APK above its default limit unless the submitter names the size (LARGE_APK; no maximum,
    # uploaded in chunks). Name it only when needed, so a normal deploy sends exactly what it always did.
    large = [f'LARGE_APK={apk.stat().st_size}'] if apk.stat().st_size > DEFAULT_APK_LIMIT else []
    task('app-register', f'APP={app}', f'APK={apk}',
         f'ACTIVITY={activity}', 'REPLACE=true', *large)
    # Submit all targets before following any job: a held device must not prevent
    # the other device receiving its requested installation.
    for device in devices:
        result = task('submit', f'DEVICE={device}', f'APP={app}', f'APK={apk}',
                      f'RECIPE={destination / "recipe.json"}', *large, capture=True)
        print(result.stdout, end='', flush=True)
        match = re.search(r'Accepted (J-[0-9a-f]+):', result.stdout)
        if not match:
            raise RuntimeError('Coordinator did not return a job ID; inspect submission before retrying')
        record['targets'][device] = {'job': match.group(1)}
        save_record()
    failed = []
    for device, target in record['targets'].items():
        job = target['job']
        evidence = destination / device / 'evidence'
        try:
            task('watch', f'JOB={job}')
        except subprocess.CalledProcessError:
            # A failed job makes watch exit nonzero. Its receipt still needs to
            # be downloaded, and the other target still needs to be followed.
            pass
        task('evidence', f'JOB={job}', f'OUT={evidence}')
        receipt_path = evidence / 'receipt.json'
        # Jobs cancelled before admission have no device effects or receipt.
        # Missing evidence is unconfirmed, never success; still follow other TVs.
        receipt = (json.loads(receipt_path.read_text()) if receipt_path.is_file()
                   else {'status': 'unconfirmed', 'health': 'unknown', 'error': 'no-device-receipt'})
        target.update(status=receipt.get('status'), health=receipt.get('health'), evidence=str(evidence))
        if receipt.get('error'):
            target['error'] = receipt['error']
        save_record()
        if target['status'] != 'succeeded':
            failed.append(device)
        print(f'Deployment {name} on {device}: {target["status"]}; {job}\nEvidence: {evidence}', flush=True)
    if failed:
        raise RuntimeError(f'Installation unconfirmed on {", ".join(failed)}; inspect exported evidence')


if __name__ == '__main__':
    main()
