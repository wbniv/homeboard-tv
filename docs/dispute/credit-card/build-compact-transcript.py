"""Build the English-only reading copy inside the document container."""
from pathlib import Path
import html
import json
import re

import fitz
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import SimpleDocTemplate, Paragraph, KeepTogether

ROOT = Path('/case')
OUT = ROOT / 'output'
messages = json.loads((OUT / 'transcript-map.json').read_text())['messages']
assert [m['id'] for m in messages] == [f'M{i:03}' for i in range(1, 201)]
messages = [m for m in messages if m['id'] != 'M017']
pdfmetrics.registerFont(TTFont('CompactSans', '/fonts/DejaVuSans.ttf'))
pdfmetrics.registerFont(TTFont('CompactBold', '/fonts/DejaVuSans-Bold.ttf'))
pdfmetrics.registerFontFamily('CompactSans', normal='CompactSans', bold='CompactBold')
body = ParagraphStyle('CompactBody', fontName='CompactSans', fontSize=9,
                      leading=11.5, spaceAfter=4)
title = ParagraphStyle('CompactTitle', parent=body, fontName='CompactBold',
                       fontSize=14, leading=18, spaceAfter=7, keepWithNext=True)
small = ParagraphStyle('CompactNote', parent=body, fontSize=8, leading=10)
date = ParagraphStyle('CompactDate', parent=body, fontName='CompactBold',
                      fontSize=10, leading=13, spaceBefore=9,
                      spaceAfter=2, keepWithNext=True)
intro = ('Buyer/seller conversation: original English preserved; Thai translated. '
         'Promotional welcome M017 omitted from this reading copy. '
         'Brackets describe attachments and emoji. Platform UI is omitted. '
         'The opening and two joins remain unverified; see the completeness review. '
         'Translations are AI-assisted and uncertified. Message/source IDs match the illustrated transcript.')
story = [Paragraph('Seller chat | compact English transcript', title),
         Paragraph(html.escape(intro), small)]
lines = ['Seller chat — compact English transcript', intro, '']
for m in messages:
    if 'date_transition' in m:
        transition = m['date_transition']
        story.extend([Paragraph(html.escape(transition['heading']), date),
                      Paragraph(html.escape(transition['basis']), small)])
        lines.extend([transition['heading'], transition['basis'], ''])
    metadata = f"{m['id']} · {m['source']}"
    if m['timestamp']:
        metadata += ' · ' + m['timestamp']
    text = re.sub(r'\n\n+', '\n', m['text'])
    paragraph = (f'<font size="7" color="#52616d">{html.escape(metadata)}</font> '
                 f'<b>{html.escape(m["speaker"])}:</b> '
                 + html.escape(text).replace('\n', '<br/>'))
    story.append(KeepTogether([Paragraph(paragraph, body)]))
    lines.extend([f"{m['speaker']}: {m['text']} [{metadata}]", ''])

def footer(c, doc):
    c.setFont('CompactSans', 7)
    c.setFillColorRGB(.3, .35, .4)
    c.drawString(30, 18, 'English transcript · buyer/seller only · promotional welcome omitted')
    c.drawRightString(A4[0] - 30, 18, str(doc.page))

path = OUT / 'seller-chat-transcript-compact.pdf'
SimpleDocTemplate(str(path), pagesize=A4, leftMargin=30, rightMargin=30,
                  topMargin=28, bottomMargin=32,
                  title='Seller chat — compact English transcript',
                  author='Prepared for William Norris').build(
                      story, onFirstPage=footer, onLaterPages=footer)
(OUT / 'seller-chat-transcript-compact.txt').write_text('\n'.join(lines))
with fitz.open(path) as doc:
    extracted = '\n'.join(p.get_text() for p in doc)
    assert re.findall(r'\bM\d{3}(?= · S)', extracted) == [m['id'] for m in messages]
    flatten = lambda s: re.sub(r'\s+', '', s)
    for m in messages:
        assert flatten(m['text']) in flatten(extracted), m['id']
        if 'date_transition' in m:
            assert m['date_transition']['heading'] in extracted
    assert all(not p.get_images() for p in doc), 'Reading copy must contain no screenshots.'
    for p in doc:
        assert all(b[0] >= 29 and b[2] <= A4[0] - 29 and b[1] >= 20 and b[3] <= A4[1] - 10
                   for b in p.get_text('blocks')), 'Text outside printable bounds.'
    for n in {0, len(doc) - 1}:
        doc[n].get_pixmap(matrix=fitz.Matrix(1.4, 1.4)).save(ROOT / f'compact-preview-{n+1}.png')
    checks = json.loads((OUT / 'validation.json').read_text())
    checks[path.name] = dict(pages=len(doc), bytes=path.stat().st_size,
                             messages=len(messages), all_message_text_verified=True,
                             omitted_messages=['M017'],
                             screenshots=0)
    (OUT / 'validation.json').write_text(json.dumps(checks, indent=2) + '\n')
    print(json.dumps(checks[path.name], indent=2))
