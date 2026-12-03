#!/usr/bin/env python3
"""Assemble preserved chat evidence; run inside the document container.

No generative image processing, resynthesis, or text removal inside messages.
"""
from pathlib import Path
import hashlib, json, runpy, io, html, zipfile
from PIL import Image, ImageDraw, ImageFont
from reportlab.pdfgen import canvas
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, PageBreak
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.utils import ImageReader
import fitz

ROOT = Path('/case')
OUT = ROOT/'output'
OUT.mkdir(exist_ok=True)
data = runpy.run_path(str(ROOT/'chat-data.py'))
SPANS, NOTES, EXCLUDED = (data[k] for k in ('SPANS', 'NOTES', 'EXCLUDED_REPETITIONS'))
FILES = {i:p for i,p in enumerate(sorted((ROOT/'originals').iterdir()),1)}
FONTPATH = '/fonts/DejaVuSans.ttf'
pdfmetrics.registerFont(TTFont('CaseSans', FONTPATH))
pdfmetrics.registerFont(TTFont('CaseBold', '/fonts/DejaVuSans-Bold.ttf'))
font = ImageFont.truetype(FONTPATH, 21)
smallfont = ImageFont.truetype(FONTPATH, 16)
styles = getSampleStyleSheet()
for s in styles.byName.values():
    s.fontName='CaseSans'
styles.add(ParagraphStyle(name='CaseBody',fontName='CaseSans',fontSize=9,leading=13,spaceAfter=8))
styles.add(ParagraphStyle(name='CaseSmall',fontName='CaseSans',fontSize=7.8,leading=10.5,spaceAfter=6))
styles.add(ParagraphStyle(name='CaseTitle',fontName='CaseBold',fontSize=20,leading=25,spaceAfter=12))

def para(text, style='CaseBody'):
    return Paragraph(html.escape(text).replace('\n','<br/>'),styles[style])

def blank_bands(im):
    """Only split where the complete message area is the chat background.

    White bubbles and photographs block splits, including blank lines inside a
    bubble. Time stamps are kept intact by the full-width row check.
    """
    im=im.convert('RGB')
    p=im.load(); rows=[]
    for y in range(im.height):
        n=sum(all(abs(p[x,y][c]-(239,240,246)[c])<7 for c in range(3))
              for x in range(130, min(im.width,985),5))
        rows.append(n>=169)
    result=[]; start=None
    for y,v in enumerate(rows+[False]):
        if v and start is None: start=y
        elif not v and start is not None:
            if y-start>=12:result.append((start,y))
            start=None
    return result

manifest=[]
for i,p in FILES.items():
    raw=p.read_bytes();im=Image.open(p)
    manifest.append(dict(id=f'S{i:02}',filename=p.name,bytes=len(raw),width=im.width,height=im.height,
                         sha256=hashlib.sha256(raw).hexdigest(),md5=hashlib.md5(raw).hexdigest(),
                         role=('upload-form' if i in (17,18) else 'seller-chat'),
                         excluded_from_assembly=EXCLUDED.get(i)))
(OUT/'source-manifest.json').write_text(json.dumps(manifest,indent=2,ensure_ascii=False)+'\n')

# A source-labelled long image. Source joins are intentionally visible.
strips=[]; assembly=[]; offset=0
for n,(sid,y0,y1,date,join) in enumerate(SPANS,1):
    im=Image.open(FILES[sid]).convert('RGB')
    assert 0<=y0<y1<=im.height
    banner=Image.new('RGB',(1008,125),'#fff1ce' if 'UNVERIFIED' in join or n==1 else '#dce7ef')
    d=ImageDraw.Draw(banner)
    d.text((15,9),f'{n:02} / S{sid:02} / original y={y0}:{y1}',fill='#122b3a',font=font)
    d.text((15,40),date[:105],fill='#122b3a',font=smallfont)
    import textwrap
    for k,line in enumerate(textwrap.wrap(join,width=114)[:3]):
        d.text((15,64+k*18),line,fill='#122b3a',font=smallfont)
    strips.extend([banner,im.crop((0,y0,1008,y1))])
    assembly.append(dict(sequence=n,source=f'S{sid:02}',y0=y0,y1=y1,date_context=date,
                         continuity=join,long_image_y0=offset+125,long_image_y1=offset+125+y1-y0))
    offset+=125+y1-y0
long=Image.new('RGB',(1008,offset),'white'); y=0
for strip in strips:long.paste(strip,(0,y));y+=strip.height
long.save(OUT/'seller-chat-long.png',optimize=True)
(OUT/'assembly-map.json').write_text(json.dumps(assembly,indent=2)+'\n')

# Each row is a source crop; two source/English rows per A4 portrait page.
# Choose boundaries between complete bubbles rather than slicing words.
segments=[]
for a in assembly:
    sid=int(a['source'][1:]); im=Image.open(FILES[sid]).convert('RGB')
    bands=blank_bands(im)
    current=a['y0']
    while current<a['y1']:
        cap=min(current+1330,a['y1'])
        if cap==a['y1']:end=cap
        else:
            choices=[(b+c)//2 for b,c in bands if current+420<(b+c)//2<=cap]
            if choices:end=max(choices)
            else:
                later=[(b+c)//2 for b,c in bands if cap<(b+c)//2<=min(current+1540,a['y1'])]
                if not later:raise RuntimeError(f'No safe message boundary: {sid} {current}')
                end=min(later)
        notes=[dict(y=y,label=label,english=t) for s,y,label,t in NOTES if s==sid and current<=y<end]
        segments.append(dict(id=f'C{len(segments)+1:02}',source=a['source'],y0=current,y1=end,
                             date_context=a['date_context'],notes=notes,
                             join=a['continuity'] if current==a['y0'] else None))
        current=end

def footer(c,title,pageno):
    c.setFillColorRGB(.28,.34,.4);c.setFont('CaseSans',7)
    c.drawString(28,19,title)
    c.drawRightString(A4[0]-28,19,str(pageno))

c=canvas.Canvas(str(OUT/'seller-chat-translated.pdf'),pagesize=A4,pageCompression=1)
c.setTitle('Seller chat — original images with English translations')
c.setAuthor('Prepared for William Norris; AI-assisted translation')
rows=[]
W,H=A4
for index,seg in enumerate(segments):
    page=index//2+1;row=index%2
    if row==0:
        c.setFont('CaseBold',12);c.setFillColorRGB(.07,.16,.22)
        c.drawString(28,H-27,'Seller chat | original + English')
        c.setFont('CaseSans',7.2)
        c.drawString(28,H-40,'Read top pair, then bottom pair. Thai translated; original English remains in the image.')
    top=H-57-row*373
    c.setFillColorRGB(.88,.92,.95);c.rect(28,top-20,W-56,20,fill=1,stroke=0)
    c.setFillColorRGB(.08,.17,.24);c.setFont('CaseBold',8)
    c.drawString(34,top-13,f"{seg['id']}  {seg['source']}  original y={seg['y0']}:{seg['y1']}")
    sid=int(seg['source'][1:]); crop=Image.open(FILES[sid]).convert('RGB').crop((0,seg['y0'],1008,seg['y1']))
    # 255 pt source width: ordinary screenshot text prints approximately 8 pt.
    imagew=255;scale=min(imagew/crop.width,340/crop.height)
    iw,ih=crop.width*scale,crop.height*scale
    c.drawImage(ImageReader(crop),28,top-26-ih,width=iw,height=ih)
    tx=298; tw=W-28-tx; ty=top-29
    bits=[para(seg['date_context'],'CaseSmall')]
    if seg['join'] and ('UNVERIFIED' in seg['join'] or seg['id']=='C01'):
        bits.append(para(seg['join'],'CaseSmall'))
    for note in seg['notes']:
        bits.append(para(note['label']+f" (y≈{note['y']})",'CaseSmall'))
        bits.append(para(note['english'],'CaseSmall'))
    if not seg['notes']:
        bits.append(para('The messages in this section are already English, or contain media/interface elements. Read the original at left. Video thumbnails are not video transcripts.','CaseSmall'))
    total=sum(p.wrap(tw,1000)[1] for p in bits)+max(0,len(bits)-1)*3
    # Fail visibly instead of silently dropping or shrinking translations.
    if total>333:raise RuntimeError(f'Translation too long in {seg["id"]}: {total:.0f}pt')
    for p in bits:
        _,ph=p.wrap(tw,1000);p.drawOn(c,tx,ty-ph);ty-=ph+3
    seg['pdf_page']=page;seg['pdf_row']=row+1
    rows.append(seg)
    if row==1 or index==len(segments)-1:
        footer(c,'Prepared 3 Dec 2026 • AI-assisted, not certified • see completeness review',page);c.showPage()
c.save()
(OUT/'translation-map.json').write_text(json.dumps(rows,indent=2,ensure_ascii=False)+'\n')

# Compact original-only columns; same crops, two columns per portrait page.
c=canvas.Canvas(str(OUT/'seller-chat-columns.pdf'),pagesize=A4,pageCompression=1)
c.setTitle('Seller chat — source-labelled screenshot columns')
for i in range(0,len(segments),4):
    page=i//4+1;c.setFont('CaseBold',12);c.drawString(28,H-27,'Seller chat | screenshot columns')
    c.setFont('CaseSans',7);c.drawString(28,H-40,'Read down left column, then down right column. Original y ranges match the translated PDF.')
    for k,seg in enumerate(segments[i:i+4]):
        # two source segments stacked within each column, maintaining reading order
        col=k//2;row=k%2;x=28+col*277;top=H-58-row*373
        c.setFont('CaseBold',7);c.drawString(x,top,seg['id']+' / '+seg['source']+f" / y={seg['y0']}:{seg['y1']}")
        sid=int(seg['source'][1:]);im=Image.open(FILES[sid]).convert('RGB').crop((0,seg['y0'],1008,seg['y1']))
        scale=min(255/1008,340/im.height)
        c.drawImage(ImageReader(im),x,top-8-im.height*scale,width=1008*scale,height=im.height*scale)
    footer(c,'Crops only; source joins and gaps documented in completeness review',page);c.showPage()
c.save()

# Exact boundaries that need continuity evidence, illustrated for recapture.
c=canvas.Canvas(str(OUT/'capture-gaps.pdf'),pagesize=A4,pageCompression=1)
gap_pages=[
 ('1 | Verify the beginning',
  'S05 is the earliest supplied exchange. Capture above this greeting, including an earlier date divider or a visible start of the thread if available. The supplied image alone does not prove the start.',
  [(5,0,1150,'S05: earliest captured greeting')]),
 ('2 | Bridge the 26 November join',
  'Capture from a few messages before the closing acknowledgement in S12 through the 17:03 technical-team question in S13, with overlapping messages. The current files do not show whether anything is between them.',
  [(12,3700,4355,'S12: end of midday exchange'),(13,0,1120,'S13: next captured exchange, Yesterday 17:03')]),
 ('3 | Bridge 27 November to 1 December',
  'Capture from the closing messages/sticker in S16 through the 01/12 08:40 greeting in S19, including any date dividers and intervening messages. There may have been no intervening conversation; overlap would establish it.',
  [(16,2920,3825,'S16: closing return discussion'),(19,0,1120,'S19: next captured date, 01/12 08:40')]),
]
for n,(title,description,examples) in enumerate(gap_pages,1):
    c.setFont('CaseBold',15);c.drawString(28,H-30,title)
    p=para(description);_,ph=p.wrap(W-56,1000);p.drawOn(c,28,H-48-ph)
    top=H-70-ph
    for sid,y0,y1,label in examples:
        c.setFont('CaseBold',9);c.drawString(28,top,label)
        im=Image.open(FILES[sid]).convert('RGB').crop((0,y0,1008,y1))
        scale=min(300/im.width,(275 if len(examples)>1 else 520)/im.height)
        iw,ih=im.width*scale,im.height*scale
        c.drawImage(ImageReader(im),28,top-9-ih,width=iw,height=ih)
        top-=ih+35
    footer(c,'Continuity not established is not a finding that a message is definitely missing.',n);c.showPage()
c.save()

# Unaltered source images, one screenshot per PDF page for provenance/reference.
c=canvas.Canvas(str(OUT/'original-screenshots.pdf'),pagesize=A4,pageCompression=1)
c.setTitle('Original screenshots — 23 preserved files')
for source in manifest:
    sid=int(source['id'][1:]);p=FILES[sid];im=Image.open(p).convert('RGB')
    c.setFont('CaseBold',11);c.drawString(28,H-28,f'{source["id"]} | '+source['role'])
    c.setFont('CaseSans',7);c.drawString(28,H-42,p.name)
    c.drawString(28,H-53,'SHA-256: '+source['sha256'])
    scale=min((W-56)/im.width,(H-100)/im.height)
    c.drawImage(ImageReader(im),(W-im.width*scale)/2,H-69-im.height*scale,width=im.width*scale,height=im.height*scale)
    footer(c,'Full image scaled to page; original pixel files retained in originals.zip',sid);c.showPage()
c.save()

review=[
('Completeness review', 'CaseTitle'),
('Prepared 3 December 2026. Local preparation only; nothing submitted to Lazada or a card company by this process.','CaseBody'),
('What is present','Heading2'),
('23 PNG screenshots downloaded from the specified Drive folder using Erawan; verified by full content read. 21 show seller chat and 2 show evidence-upload form drafts. Three subfolders were excluded as requested. Original bytes are preserved in originals.zip; hashes are in source-manifest.json.','CaseBody'),
('Completeness is not established','Heading2'),
('The captured messages run from an undated opening exchange through 1 December 2026, including messages following the 15:36 marker. Capture filenames dated 3 December are not message dates. Yesterday in a 26 November capture is interpreted as 25 November, and Yesterday in a 27 November capture as 26 November; this uses the device capture date and is an inference, not independent clock verification.','CaseBody'),
('1. Start: S05 begins with a service greeting but no date or preceding overlap. It is the earliest supplied exchange; it does not prove the top of the complete conversation was captured. Capture above that greeting, including a date divider or visible start of thread if available.','CaseBody'),
('2. Join S12 → S13: S12 ends with Understood, customer after the return/replacement discussion; S13 starts with Yesterday 17:03 and a technical-team question. Their order is plausible, but no repeated message bridges them. Capture from a few messages before the end of S12 through the start of the 17:03 question.','CaseBody'),
('3. Join S16 → S19: S16 ends with the buyer saying the TVs are not 4K and a seller sticker on 27 November; S19 starts at 01/12 08:40. Capture from those closing messages through the 1 December greeting, including date dividers for any intervening conversation. There may simply have been no messages on 28–30 November; the supplied images cannot resolve that.','CaseBody'),
('4. End: S22 and S23 both show the final I understand and S23 shows the composer. This supports the end as displayed when captured on 3 December, but cannot prove there were no omitted/deleted messages, other chats or later replies.','CaseBody'),
('Confirmed overlaps and preserved alternatives','Heading2'),
('S05→S06 order card; S06→S07 photo continuation; S07→S08 12:53 reply; S08→S09 videos; S09→S10 verification request; S10→S11 10:24/10:41 replies; S11→S01 buyer clarification/native-resolution reply; S01→S03 11:43 message; S03→S12 product-check follow-up; S13→S14 native-4K request; S14→S15 details/buyer response; S15→S16 13:10 reply; S19→S20 next seller reply; S20→S21 both-TVs explanation; S21→S22 safety reminder and next seller reply; S22→S23 ending.','CaseBody'),
('S02, S04 and S23 are intermediate/overlapping captures, retained in full in the originals. Their differing read/unread states are capture-time differences, not silently normalised. S17 and S18 are upload-form drafts, not submission confirmations. Cropped banners/composers, repeated ranges and clipped fragments are documented by source ID and original y range in assembly-map.json and translation-map.json.','CaseBody'),
('Translation and media limits','Heading2'),
('The paired PDF places selected buyer/seller message crops at left and a complete English transcript at right. Existing English messages are transcribed with their wording and errors preserved; Thai messages are translated. Line wrapping is normalised, and brackets describe emoji or attachments. Platform notices, help menus, rating prompts and read receipts are omitted from both the selected chat imagery and transcript. Plain text in seller bubbles, including canned replies, is retained without guessing whether a bot wrote it. The translation is AI-assisted and not certified. Untouched originals remain in the original-files archive. A visible video thumbnail is not proof of its full content; a red failed-send icon is not proof the seller received that particular file.','CaseBody'),
('The 1366x768 native-resolution statements are explicit in S10/S11. Later Thai replies in S14 refer to the discrepancy, but also say it remains under investigation. These qualified replies must not be quoted as an unconditional independent technical finding.','CaseBody'),
('Other evidence to retain for the later response','Heading2'),
('The archived listing, selected variant, all 35 ad images and prior research/translations are included in the combined listing/chat packet. Still retain the full order receipt for both units; actual card statement/charge amount; original return/rejection emails and complete return-detail pages; original photos/videos already sent; latest Lazada response/outcome. These are evidence gaps for a complete card packet, not a request to start a card dispute now. The chat download covers only folder-root screenshots. The listing was separately preserved on 26 November and has now been incorporated with its original archive date.','CaseBody'),
('The embedded rejection email is too small for a complete reference/terms transcription. S12 contains two different monetary fields; neither has been assumed to be the card-statement charge. The buyer used the wording Chromecast HD 4K in the chat. Preserve it exactly and separately verify the actual source model: source output limits and Android modes alone do not establish the panel pixel count.','CaseBody'),
('Files and reading order','Heading2'),
('seller-chat-long.png: source-labelled buyer/seller message crops assembled in captured order, with platform UI omitted. Unverified joins remain documented in this review and the capture guide. seller-chat-transcript.pdf / seller-chat-translated.pdf: two matched source-message/full-English-transcript pairs per A4 portrait page, read top then bottom. seller-chat-transcript-text.pdf, .txt and .html: the full searchable transcript without source images. seller-chat-columns.pdf: compact selected buyer/seller message columns, read left column then right. original-screenshots.pdf: all 23 untouched images scaled onto separate reference pages. originals.zip: exact source bytes. The transcript and message-assembly maps connect every selected message/attachment to its original source rectangle; the originals archive preserves all 23 screenshots.','CaseBody'),
]
story=[]
for t,s in review:story.append(para(t,s))
SimpleDocTemplate(str(OUT/'completeness-review.pdf'),pagesize=A4,rightMargin=36,leftMargin=36,topMargin=34,bottomMargin=34).build(story)

draft=(ROOT/'letter-draft.txt').read_text()
(OUT/'card-response-draft.txt').write_text(draft)
SimpleDocTemplate(str(OUT/'card-response-draft.pdf'),pagesize=A4,rightMargin=40,leftMargin=40,topMargin=40,bottomMargin=40).build([para(t) for t in draft.split('\n\n')])

packet=fitz.open()
for name in ('completeness-review.pdf','seller-chat-translated.pdf'):
    with fitz.open(OUT/name) as doc:packet.insert_pdf(doc)
packet.set_metadata({'title':'Lazada seller chat evidence — completeness review and English translations','author':'Prepared for William Norris; AI-assisted translation'})
packet.save(OUT/'chat-evidence-packet.pdf',garbage=4,deflate=True)
packet.close()

# Only evidence and readable outputs go into this archive, never auth/state/tools.
with zipfile.ZipFile(OUT/'originals.zip','w',zipfile.ZIP_DEFLATED) as z:
    for p in FILES.values():z.write(p,'originals/'+p.name)
    z.write(OUT/'source-manifest.json','source-manifest.json')

# Validate actual generated files and keep useful previews for visual review.
checks={}
for p in OUT.glob('*.pdf'):
    d=fitz.open(p);assert all(tuple(round(v,1) for v in q.rect[2:])==(595.3,841.9) for q in d)
    checks[p.name]={'pages':len(d),'bytes':p.stat().st_size}
    if p.name=='seller-chat-translated.pdf':
        assert len(d)==(len(segments)+1)//2
        for s in segments:assert s['id'] in d[s['pdf_page']-1].get_text()
        for n in sorted(set([0,min(3,len(d)-1),min(12,len(d)-1),len(d)-1])):
            d[n].get_pixmap(matrix=fitz.Matrix(1.5,1.5)).save(ROOT/f'preview-translated-{n+1:02}.png')
    d.close()
checks['source_files']=len(manifest)
checks['canonical_sources']=len(SPANS)
checks['crop_sections']=len(segments)
checks['long_image_pixels']=[1008,offset]
(OUT/'validation.json').write_text(json.dumps(checks,indent=2)+'\n')

links=[('chat-evidence-packet.pdf','Chat evidence packet','Completeness review followed by the original chat with English translations.'),
       ('capture-gaps.pdf','Three sections to verify','Illustrated recapture guide: beginning and two joins without overlap.'),
       ('seller-chat-columns.pdf','Compact screenshot columns','A4 portrait, read down the left column and then down the right.'),
       ('seller-chat-long.png','One long chat image','Original pixels assembled with source labels and visible joins.'),
       ('card-response-draft.pdf','Future card-company response draft','Preparation only; amount, statement details and latest outcome remain open.'),
       ('original-screenshots.pdf','All 23 original images','Reference copy, one original screenshot per page.'),
       ('originals.zip','Original files and checksum manifest','Exact downloaded files, including overlapping captures and upload-form drafts.')]
index='''<!doctype html><html lang="en"><meta charset="utf-8"><title>Lazada chat evidence</title>
<style>body{font:17px/1.6 system-ui,sans-serif;max-width:850px;margin:48px auto;padding:0 24px;color:#152c3b;background:#f6f8fa}h1{line-height:1.2}article{background:white;border:1px solid #dce2e7;border-radius:10px;padding:18px 24px;margin:15px 0}h2{font-size:20px;margin:0 0 4px}p{margin:4px 0 14px}a{color:#075a91}small{color:#52616d}</style>
<h1>Lazada seller chat evidence</h1><p>Prepared 3 December 2026. Private local files; nothing submitted.</p>
<article><h2>23 screenshots preserved and content-verified</h2><p>21 seller-chat captures, 2 evidence-upload drafts. English translations of Thai accompany the original images. <strong>Completeness is not established:</strong> the beginning and two joins need verification. See the illustrated guide below.</p><small>AI-assisted translation; not certified. Original English messages remain unchanged. Embedded photos/videos are thumbnails, not independent copies of the media.</small></article>'''
for name,title,description in links:
    index+=f'<article><h2><a href="{name}">{title}</a></h2><p>{description}</p></article>'
index+='<p><small>Source and crop provenance: <a href="source-manifest.json">manifest</a> · <a href="assembly-map.json">assembly map</a> · <a href="translation-map.json">translation map</a> · <a href="validation.json">validation</a></small></p></html>'
(OUT/'index.html').write_text(index)
print(json.dumps(checks,indent=2))

# Incorporate the listing evidence and revised letter after chat regeneration.
runpy.run_path(str(ROOT/'build-transcript.py'))
