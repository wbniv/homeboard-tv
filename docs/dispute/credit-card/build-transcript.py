"""Build buyer/seller-only facsimile + complete English transcript.

Original screenshots remain untouched. Only selected message/attachment crops
enter the derivative PDFs. No platform prompts are transcribed or pictured.
"""
from pathlib import Path
import json,runpy,html,re,shutil

ROOT=Path('/case')
runpy.run_path(str(ROOT/'bind-transcript.py'))
source=(ROOT/'prepare.py').read_text()
ns={}
exec(compile(source[:source.index('manifest=[]')],'prepare.py [document helpers]','exec'),ns)
OUT=ns['OUT'];Image=ns['Image'];ImageDraw=ns['ImageDraw'];ImageFont=ns['ImageFont']
canvas=ns['canvas'];A4=ns['A4'];ImageReader=ns['ImageReader'];Paragraph=ns['Paragraph'];fitz=ns['fitz'];styles=ns['styles']
styles.add(ns['ParagraphStyle'](name='Transcript',fontName='CaseSans',fontSize=8.6,leading=11.4))
styles.add(ns['ParagraphStyle'](name='TranscriptLabel',fontName='CaseBold',fontSize=8.3,leading=11))
styles.add(ns['ParagraphStyle'](name='TranscriptDate',fontName='CaseBold',fontSize=10.5,leading=14,textColor='#153d59',spaceAfter=5,keepWithNext=True))
messages=json.loads((ROOT/'transcript-bound.json').read_text())
files=ns['FILES'];W,H=A4
font=ImageFont.truetype('/fonts/DejaVuSans.ttf',15)
caption_font=ImageFont.truetype('/fonts/DejaVuSans.ttf',13)

def display(m):
    # Preserve wording; consecutive blank lines in a specifications list are
    # typographic spacing rather than additional chat turns.
    return re.sub(r'\n\n+', '\n', m['text'])
def label(m):
    t=f"{m['id']}  {m['speaker']}"
    if m['language']=='Thai → English':t+=' · Thai → English'
    elif m['language']=='English + Thai → English':t+=' · mixed → English'
    return t
def paragraphs(m):
    result=[]
    if 'date_transition' in m:
        result.extend([Paragraph(html.escape(m['date_transition']['heading']),styles['TranscriptDate']),
                       Paragraph(html.escape(m['date_transition']['basis']),styles['CaseSmall'])])
    result.append(Paragraph(html.escape(label(m)),styles['TranscriptLabel']))
    if m['timestamp']:
        result.append(Paragraph(html.escape(m['timestamp']),styles['CaseSmall']))
    result.append(Paragraph(html.escape(display(m)).replace('\n','<br/>'),styles['Transcript']))
    return result
def text_height(ms,width):
    return sum(sum(p.wrap(width,1000)[1]+2 for p in paragraphs(m))+5 for m in ms)

crops={};strips={}
for m in messages:
    sid=int(m['source'][1:]);x0,y0,x1,y1=m['crop']
    im=Image.open(files[sid]).convert('RGB');assert 0<=y0<y1<=im.height
    crops[m['id']]=im.crop((x0,y0,x1,y1))
    date_height=80 if 'date_transition' in m else 0
    strip=Image.new('RGB',(752,date_height+28+y1-y0),'white');d=ImageDraw.Draw(strip)
    if date_height:
        d.rectangle((0,0,752,79),fill='#153d59')
        d.text((12,8),m['date_transition']['heading'],font=ImageFont.truetype('/fonts/DejaVuSans-Bold.ttf',26),fill='white')
        d.text((12,47),m['date_transition']['basis'],font=caption_font,fill='white')
    d.rectangle((0,date_height,752,date_height+27),fill='#e5edf3')
    d.text((7,date_height+5),f"{m['id']} {m['speaker']} / {m['source']} / y={y0}:{y1}",font=font,fill='#183449')
    strip.paste(crops[m['id']],(0,date_height+28));strips[m['id']]=strip

# Greedy groups must fit both the original image and the complete transcript.
# Two matched pairs fit one portrait page. Individual messages are never split.
groups=[];pending=[]
def fits(ms):
    return sum(strips[m['id']].height for m in ms)*255/752<=337 and text_height(ms,W-326)<=337
for m in messages:
    if pending and ('date_transition' in m or pending[0]['source']!=m['source'] or not fits(pending+[m])):
        groups.append(pending);pending=[]
    if not fits([m]):
        # Allow modest image reduction for the one long specification bubble.
        assert text_height([m],W-326)<=337,('Single-message transcript overflow',m['id'])
        m['reduced_image']=True
    pending.append(m)
if pending:groups.append(pending)

def combined(ms):
    out=Image.new('RGB',(752,sum(strips[m['id']].height for m in ms)),'white');y=0
    for m in ms:out.paste(strips[m['id']],(0,y));y+=strips[m['id']].height
    return out
def footer(c,page,text='Buyer/seller only • English transcribed; Thai translated • source map retained'):
    c.setFont('CaseSans',7);c.setFillColorRGB(.28,.34,.4)
    c.drawString(28,19,text);c.drawRightString(W-28,19,str(page))

c=canvas.Canvas(str(OUT/'seller-chat-translated.pdf'),pagesize=A4,pageCompression=1)
c.setTitle('Seller chat — original messages and full English transcript')
group_map=[];placements=[]
for index,ms in enumerate(groups):
    page=index//2+1;row=index%2;top=H-57-row*373
    if row==0:
        c.setFont('CaseBold',12);c.setFillColorRGB(.07,.16,.22)
        c.drawString(28,H-27,'Seller chat | original + full English transcript')
        c.setFont('CaseSans',7.2)
        c.drawString(28,H-40,'Read top pair, then bottom pair. Brackets describe attachments/emoji; platform UI omitted.')
    c.setFillColorRGB(.88,.92,.95);c.rect(28,top-20,W-56,20,fill=1,stroke=0)
    c.setFillColorRGB(.08,.17,.24);c.setFont('CaseBold',8)
    c.drawString(34,top-13,f"{ms[0]['id']}–{ms[-1]['id']}  |  {ms[0]['source']}")
    im=combined(ms);scale=min(255/im.width,337/im.height)
    c.drawImage(ImageReader(im),28,top-26-im.height*scale,width=im.width*scale,height=im.height*scale)
    y=top-27
    for m in ms:
        for p in paragraphs(m):
            _,ph=p.wrap(W-326,1000);p.drawOn(c,298,y-ph);y-=ph+2
        y-=5
        m['pdf_page']=page;m['pdf_row']=row+1
        placements.append(m)
    assert y>=top-367,('Paired row overflow',page,row,y)
    group_map.append(dict(id=f'G{index+1:02}',source=ms[0]['source'],messages=[m['id'] for m in ms],pdf_page=page,pdf_row=row+1))
    if row==1 or index==len(groups)-1:footer(c,page);c.showPage()
c.save()
shutil.copyfile(OUT/'seller-chat-translated.pdf',OUT/'seller-chat-transcript.pdf')
(OUT/'transcript-map.json').write_text(json.dumps(dict(messages=placements,groups=group_map),indent=2,ensure_ascii=False)+'\n')
shutil.copyfile(OUT/'transcript-map.json',OUT/'translation-map.json')

# Compact screenshots, free of platform UI, with the same message identifiers.
c=canvas.Canvas(str(OUT/'seller-chat-columns.pdf'),pagesize=A4,pageCompression=1)
for i in range(0,len(groups),4):
    page=i//4+1;c.setFont('CaseBold',12);c.drawString(28,H-27,'Seller chat | buyer/seller message columns')
    c.setFont('CaseSans',7);c.drawString(28,H-40,'Read down left column, then down right. Message IDs match the full English transcript.')
    for k,ms in enumerate(groups[i:i+4]):
        x=28+(k//2)*277;top=H-58-(k%2)*373
        c.setFont('CaseBold',7);c.drawString(x,top,f"{ms[0]['id']}–{ms[-1]['id']} / {ms[0]['source']}")
        im=combined(ms);sc=min(255/im.width,337/im.height)
        c.drawImage(ImageReader(im),x,top-8-im.height*sc,width=im.width*sc,height=im.height*sc)
    footer(c,page);c.showPage()
c.save()

# Source-labelled long image contains exactly the selected chat turns.
height=sum(s.height for s in strips.values())
long=Image.new('RGB',(752,height),'white');offset=0;assembly=[]
for m in messages:
    im=strips[m['id']];long.paste(im,(0,offset))
    assembly.append(dict(id=m['id'],source=m['source'],crop=m['crop'],long_image_y0=offset,long_image_y1=offset+im.height))
    offset+=im.height
long.save(OUT/'seller-chat-long.png')
(OUT/'message-assembly-map.json').write_text(json.dumps(assembly,indent=2)+'\n')
shutil.copyfile(OUT/'message-assembly-map.json',OUT/'assembly-map.json')

# A real searchable transcript is also available without the source-image column.
intro='Buyer/seller chat — full English transcript. English wording is preserved, including errors; Thai is translated. Date headings mark each transition; inferred dates are identified and the opening remains undated. Line wrapping is normalised. Brackets describe emoji or attachments. Platform notices, help menus, rating prompts and read receipts are omitted. The completeness review identifies the unverified start and two joins. Canned plain-text messages in seller bubbles are retained; automation is not inferred.'
lines=[intro,'']
story=[ns['para']('Buyer/seller chat — full English transcript','CaseTitle'),ns['para'](intro)]
transcript_html='<!doctype html><html lang="en"><meta charset="utf-8"><title>Buyer/seller English transcript</title><style>body{font:16px/1.6 system-ui,sans-serif;max-width:850px;margin:40px auto;padding:0 20px;color:#173044}section{border-top:1px solid #dce3e9;padding:12px 0}h2{font-size:15px;margin:0}p{white-space:pre-wrap;margin:6px 0}.date{font-size:20px;background:#153d59;color:white;padding:10px;margin:28px 0 4px}small{color:#52616d}@media print{section{break-inside:avoid}}</style><h1>Buyer/seller chat — full English transcript</h1><p>'+html.escape(intro)+'</p>'
for m in messages:
    if 'date_transition' in m:
        date=m['date_transition']
        lines.extend([date['heading'],date['basis'],''])
        story.append(Paragraph(html.escape(date['heading']),styles['TranscriptDate']))
        story.append(ns['para'](date['basis'],'CaseSmall'))
        transcript_html+='<h2 class="date">'+html.escape(date['heading'])+'</h2><small>'+html.escape(date['basis'])+'</small>'
    heading=label(m)+' / '+m['source']
    if m['timestamp']:heading+=' / '+m['timestamp']
    lines.extend([heading,m['text'],''])
    story.append(ns['para'](heading,'CaseSmall'))
    story.append(ns['para'](display(m)))
    transcript_html+='<section><h2>'+html.escape(heading)+'</h2><p>'+html.escape(m['text'])+'</p></section>'
(OUT/'seller-chat-transcript.txt').write_text('\n'.join(lines))
(OUT/'seller-chat-transcript.html').write_text(transcript_html+'</html>')
ns['SimpleDocTemplate'](str(OUT/'seller-chat-transcript-text.pdf'),pagesize=A4,leftMargin=36,rightMargin=36,topMargin=36,bottomMargin=36).build(story)

# Validate every turn's placement and distinguish excluded UI from actual chat.
ui_phrases=['Got your order? Let us know if you need assistance!','Please do not share personal data in this chat','Please tell us how you think of agent','LazMall Service','will serve you','Common Orders Logistics']
text='\n'.join(m['text'] for m in messages)
assert not any(s in text for s in ui_phrases)
assert len(messages)==200
with fitz.open(OUT/'seller-chat-translated.pdf') as d:
    assert len(d)==(len(groups)+1)//2
    for m in messages:assert m['id'] in d[m['pdf_page']-1].get_text()
    for m in messages:
        if 'date_transition' in m:
            assert m['date_transition']['heading'] in d[m['pdf_page']-1].get_text()
    for p in d:assert all(s not in p.get_text() for s in ui_phrases)
    key=next(m for m in messages if m['source']=='S10' and 'actual native screen resolution' in m['text'])
    for n in sorted(set([0,key['pdf_page']-1,len(d)-1]+[m['pdf_page']-1 for m in messages if 'date_transition' in m])):
        d[n].get_pixmap(matrix=fitz.Matrix(1.4,1.4)).save(ROOT/f'transcript-preview-{n+1:02}.png')
    chat_pages=len(d)
checks=json.loads((OUT/'validation.json').read_text())
for name in ['seller-chat-translated.pdf','seller-chat-transcript.pdf','seller-chat-columns.pdf','seller-chat-transcript-text.pdf']:
    with fitz.open(OUT/name) as d:checks[name]={'pages':len(d),'bytes':(OUT/name).stat().st_size}
checks['transcript_messages']=len(messages);checks['transcript_groups']=len(groups)
checks['crop_sections']=len(groups)
checks['long_image_pixels']=[752,height]
checks['native_statement_chat_page']=key['pdf_page']
checks['date_transitions']=[dict(message=m['id'],pdf_page=m['pdf_page'],**m['date_transition']) for m in messages if 'date_transition' in m]
(OUT/'validation.json').write_text(json.dumps(checks,indent=2)+'\n')

# The central letter reference follows the reflowed transcript automatically.
with fitz.open(OUT/'listing-research-and-translations.pdf') as d:listing_pages=len(d)
with fitz.open(OUT/'completeness-review.pdf') as d:review_pages=len(d)
native_page=2+listing_pages+review_pages+key['pdf_page']
thai_key=next(m for m in messages if m['source']=='S11' and 'native screen resolution' in m['text'])
thai_native_page=2+listing_pages+review_pages+thai_key['pdf_page']
letter=ROOT/'letter-draft.txt';s=letter.read_text()
reference=f'chat source S10, combined PDF page {native_page}; corroborating capture S11, page {thai_native_page}'
s=re.sub(r'chat sources S10/S11, combined PDF page \d+',reference,s)
s=re.sub(r'chat source S10, combined PDF page \d+; corroborating capture S11, page \d+',reference,s)
s=s.replace('seller-chat images with translations','seller-chat images with the full English transcript')
letter.write_text(s)
runpy.run_path(str(ROOT/'build-compact-transcript.py'))
runpy.run_path(str(ROOT/'integrate-listing.py'))
index=(OUT/'index.html').read_text()
if 'seller-chat-transcript-text.pdf' not in index:
    link='<article><h2><a href="seller-chat-transcript.pdf">Original chat + full English transcript</a></h2><p>All 200 buyer/seller messages and attachments. English chat is repeated; Thai is translated. Platform notices, menus and rating prompts are omitted.</p><p>Transcript only: <a href="seller-chat-transcript-text.pdf">PDF</a> · <a href="seller-chat-transcript.html">HTML</a> · <a href="seller-chat-transcript.txt">Text</a>.</p></article>'
    index=index.replace('<article>',link+'<article>',1)
index=index.replace('English translations of Thai accompany the original images.','A complete English transcript accompanies selected buyer/seller message crops. Original English is repeated and Thai is translated.')
(OUT/'index.html').write_text(index)
print('Verified every message ID and excluded platform-UI phrases in the full transcript.')
print(json.dumps({'messages':len(messages),'groups':len(groups),'paired_pdf_pages':chat_pages,'native_statement_combined_page':native_page,'long_image_pixels':[752,height]},indent=2))
