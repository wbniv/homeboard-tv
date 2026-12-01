#!/usr/bin/env python3
"""Prepare reviewable static assets; never publish or read a Trello user token."""
import argparse
import json
import os
from pathlib import Path
import re
import shutil

parser = argparse.ArgumentParser()
parser.add_argument('--output', required=True, type=Path, help='New staging directory')
parser.add_argument('--key-file', type=Path, help='File containing only the public application key')
args = parser.parse_args()
key = args.key_file.read_text(encoding='utf-8').strip() if args.key_file else os.environ.get('HOMEBOARD_TRELLO_PUBLIC_KEY', '')
if not re.fullmatch(r'[A-Za-z0-9_-]{8,256}', key) or key == 'REPLACE_WITH_REGISTERED_APPLICATION_KEY':
    parser.error('Provide the registered public application key using --key-file or HOMEBOARD_TRELLO_PUBLIC_KEY')
if args.output.exists():
    parser.error('Output already exists; choose a new staging directory')
source = Path(__file__).resolve().parent
site = args.output / 'homeboard' / 'trello-connect'
site.mkdir(parents=True)
for filename in ('index.html', 'setup.js', 'setup.css'):
    shutil.copyfile(source / filename, site / filename)
(site / 'config.js').write_text('window.HOMEBOARD_TRELLO_API_KEY = ' + json.dumps(key) + ';\n', encoding='utf-8')
shutil.copyfile(source / 'headers.fragment', args.output / 'headers.fragment')
print('Prepared static setup assets and header fragment in', args.output)
