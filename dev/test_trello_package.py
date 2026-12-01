import subprocess
import tempfile
from pathlib import Path

script = Path('/workspace/enrollment/trello/package.py')
with tempfile.TemporaryDirectory() as temporary:
    root = Path(temporary)
    key_file = root / 'public-key'
    key_file.write_text('fixturepublickey123\n', encoding='utf-8')
    target = root / 'site'
    command = ['python3', str(script), '--key-file', str(key_file), '--output', str(target)]
    subprocess.run(command, check=True, stdout=subprocess.DEVNULL)
    config = (target / 'homeboard/trello-connect/config.js').read_text(encoding='utf-8')
    assert 'fixturepublickey123' in config
    assert 'token' not in config.lower()
    assert (target / 'headers.fragment').is_file()
    assert subprocess.run(command, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode != 0
    key_file.write_text('invalid key with spaces', encoding='utf-8')
    assert subprocess.run(['python3', str(script), '--key-file', str(key_file), '--output', str(root / 'bad')], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode != 0
print('PASS safe Trello site staging and validation')
