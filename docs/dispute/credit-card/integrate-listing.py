"""Combine the previously archived listing research with the chat evidence.

Run after prepare.py, or independently to revise the cover/letter without
regenerating the screenshot crops. Listing HTML is printed in Chromium first.
"""
from pathlib import Path
import json,hashlib,zipfile,html

root=Path('/case')
source=(root/'prepare.py').read_text()
ns={}
exec(compile(source[:source.index('manifest=[]')],'prepare.py [document helpers]','exec'),ns)
out=ns['OUT'];fitz=ns['fitz'];para=ns['para'];canvas=ns['canvas'];A4=ns['A4'];ImageReader=ns['ImageReader']
# Re-render the completeness record and future letter using current copy only.
start=source.index('review=[')
end=source.index('packet=fitz.open()',start)
exec(compile(source[start:end],'prepare.py [review and revised letter]','exec'),ns)

listing=out/'listing-source'
assets=listing/'2026-11-26-lazada-meijiasi-tv-evidence'
research=out/'listing-research-and-translations.pdf'
assert research.exists(), 'Print the archived listing research first.'
with fitz.open(research) as d:
    research_pages=len(d)
    assert sum(len(p.get_image_info()) for p in d)==35
    text='\n'.join(p.get_text() for p in d)
    assert 'Native 4K 90' in text and 'ดั้งเดิม' in text
    assert '25220364622' in text and 'Resolution : 4K' in text
with fitz.open(out/'seller-chat-translated.pdf') as d:chat_pages=len(d)
with fitz.open(out/'completeness-review.pdf') as d:review_pages=len(d)
with fitz.open(out/'seller-chat-transcript-compact.pdf') as d:compact_pages=len(d)

W,H=A4
cover=out/'listing-claim-overview.pdf'
c=canvas.Canvas(str(cover),pagesize=A4,pageCompression=1)
c.setTitle('Native-4K advertisement and seller-resolution comparison')
c.setAuthor('Prepared for William Norris')

def block(t,y,style='CaseBody',x=32,width=W-64):
    p=para(t,style);_,h=p.wrap(width,1000);p.drawOn(c,x,y-h);return y-h-10
def foot(n):
    c.setFont('CaseSans',7);c.setFillColorRGB(.3,.35,.4)
    c.drawString(32,22,'Prepared 3 December 2026 • local evidence preparation • translations not certified')
    c.drawRightString(W-32,22,str(n))

y=H-36
y=block('Advertised native 4K display',y,'CaseTitle')
y=block('Order 1137973141860323 | MEIJIASI / Lazada | two televisions',y)
y=block('The central comparison is the seller’s explicit native-4K advertisement against the seller’s later statement that the unit’s native screen resolution is 1366x768.',y)
y=block('A1 — The explicit advertisement',y,'Heading2')
y=block('The archived listing’s description image 23, preserved as 32.jpg, has the heading translated as Native 4K 90 Hz. Its text says the 4K 90 Hz solution applies throughout the entire chain: screen, chip, algorithms and interface. The complete original image and its English translation appear on the next page.',y)
y=block('A2 — The full listing research and translations',y,'Heading2')
y=block('The earlier 26 November report is included in full, with all 35 original ad images and its Thai/English translation tables. It identifies item 5688001187 and the selected Smart TV (WiFi), 32-inch SKU 25220364622. The written specifications also state Resolution : 4K.',y)
y=block('B / C — The seller’s response and attempted resolution',y,'Heading2')
y=block('On 26 November at 10:41, the seller states in English that the actual native screen resolution is 1366x768 and distinguishes that from receiving 4K-level HDMI video (S10; corroborating capture S11). The following Thai reply repeats that native-resolution distinction. Later messages request native-4K replacements or a refund and show the seller asking for a change-of-mind return reason.',y)
y=block('Reading order in this combined PDF',y,'Heading2')
sections=[
 ('Overview and key advertisement (A1)',1,2),
 ('Complete earlier listing research / translations (A2)',3,2+research_pages),
 ('Chat completeness review (B)',3+research_pages,2+research_pages+review_pages),
 ('Seller chat with full English transcript (C)',3+research_pages+review_pages,2+research_pages+review_pages+chat_pages),
 ('Compact English-only transcript (D)',3+research_pages+review_pages+chat_pages,2+research_pages+review_pages+chat_pages+compact_pages),
]
for label,a,b in sections:y=block(f'{label}: PDF pages {a}–{b}.',y,'CaseSmall')
y=block('Provenance and scope',y,'Heading2')
y=block('The listing was archived on 26 November, after the 17 November order date; this is not described as a purchase-time capture. The earlier report’s native-resolution-unverified assessment is preserved as a historical assessment of the listing, not rewritten as a measurement of the delivered TVs. The chat adds the seller’s statements; physical panel measurements remain separate. The 90 Hz wording is retained in its original context, while this draft claim centres on native display resolution.',y,'CaseSmall')
assert y>35, f'Overview overflow: {y}'
foot(1);c.showPage()

y=block('A1 | Explicit native-4K advertisement',H-36,'CaseTitle')
y=block('Listing description image 23 • preserved source 32.jpg • archived 26 November 2026',y,'CaseSmall')
im=ns['Image'].open(assets/'32.jpg').convert('RGB')
iw=288;ih=iw*im.height/im.width
c.drawImage(ImageReader(im),32,y-ih,width=iw,height=ih)
ty=y
for t,sty in [
 ('English translation','Heading2'),
 ('Native 4K 90 Hz.','Heading2'),
 ('Smooth and trouble-free operation. Very fast, very stable and very smooth.','CaseBody'),
 ('The 4K 90 Hz solution is used throughout the entire chain: screen, chip, algorithms and interface.','CaseBody'),
 ('It also supports 4K, 2K, 1080p, 90 Hz and 60 Hz, and supports 240 Hz. Watching films and other activities is smoother, and gaming is smoother.','CaseBody'),
 ('The four feature labels below read: a genuinely high-refresh-rate screen; special chip; signal-transmission interface; variable refresh rate (VRR). Each is labelled 4K 90 Hz.','CaseBody'),
 ('These are the seller’s advertising claims. The image does not explain the resolution or method of the 240 Hz claim.','CaseSmall'),
 ]:ty=block(t,ty,sty,x=338,width=W-370)
bottom=min(y-ih,ty)-20
bottom=block('Selected listing: item 5688001187 / SKU 25220364622 / Smart TV (WiFi), 32 inches. The archived product data, title, specifications, image-source URLs and complete research are retained with the evidence files.',bottom,'CaseSmall')
u=json.loads((assets/'image-sources.json').read_text())[31]
bottom=block('Original image URL: '+u,bottom,'CaseSmall')
bottom=block('SHA-256 of untouched 32.jpg: '+hashlib.sha256((assets/'32.jpg').read_bytes()).hexdigest(),bottom,'CaseSmall')
assert bottom>35, f'Key-advertisement page overflow: {bottom}'
foot(2);c.showPage();c.save()

# Chat-only packet remains available; the combined packet places listing first.
chat_only=fitz.open()
for path in (out/'completeness-review.pdf',out/'seller-chat-translated.pdf',out/'seller-chat-transcript-compact.pdf'):
    with fitz.open(path) as d:chat_only.insert_pdf(d)
chat_only.set_metadata({'title':'Lazada seller chat — completeness review and English translations'})
chat_only.save(out/'chat-evidence-packet.pdf',garbage=4,deflate=True)
chat_only.close()
parts=[cover,research,out/'completeness-review.pdf',out/'seller-chat-translated.pdf',out/'seller-chat-transcript-compact.pdf']
merged=fitz.open();toc=[];position=1
titles=['A1 — Claim overview and original native-4K advertisement','A2 — Earlier listing research and Thai/English translations','B — Chat completeness review','C — Seller chat and full English transcript','D — Compact English-only transcript']
for title,path in zip(titles,parts):
    with fitz.open(path) as d:
        toc.append([1,title,position]);merged.insert_pdf(d);position+=len(d)
merged.set_toc(toc)
merged.set_metadata({'title':'Lazada dispute evidence — advertised native-4K display, listing research and seller chat','author':'Prepared for William Norris; AI-assisted translations'})
merged.save(out/'dispute-evidence-packet.pdf',garbage=4,deflate=True);merged.close()

# Update copied-source manifest after preparing portable print HTML.
files=[]
for p in sorted(listing.rglob('*')):
    if p.is_file() and p.name!='manifest.json':
        files.append({'file':str(p.relative_to(listing)),'bytes':p.stat().st_size,'sha256':hashlib.sha256(p.read_bytes()).hexdigest()})
manifest={'source_record':'/home/will/docs/investigations/2026-11-26-lazada-meijiasi-tv-resolution-and-translation.md',
          'archived_on':'2026-11-26','copied_on':'2026-12-03','files':files}
(listing/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
with zipfile.ZipFile(out/'listing-source.zip','w',zipfile.ZIP_DEFLATED) as z:
    for p in sorted(listing.rglob('*')):
        if p.is_file():z.write(p,'listing-source/'+str(p.relative_to(listing)))

index=(out/'index.html').read_text()
if 'seller-chat-transcript-compact.pdf' not in index:
    link='<article><h2><a href="seller-chat-transcript-compact.pdf">Compact English-only transcript</a></h2><p>199 buyer/seller messages, without screenshots or columns; promotional welcome M017 omitted. Original English and Thai-to-English translations, with date transitions. Also included as section D of the combined packet. <a href="seller-chat-transcript-compact.txt">Plain text</a>.</p></article>'
    index=index.replace('<article>',link+'<article>',1)
if 'dispute-evidence-packet.pdf' not in index:
    insert='''<article><h2><a href="dispute-evidence-packet.pdf">Combined listing + chat evidence packet</a></h2><p>The explicit Native 4K 90 Hz advertisement and its translation lead the packet, followed by the complete earlier listing research, all 35 ad images, the chat completeness review and full buyer/seller English transcript.</p></article>
<article><h2><a href="listing-research-and-translations.pdf">Earlier listing research and translations</a></h2><p>The full 26 November report, preserved as a historical assessment. <a href="listing-claim-overview.pdf">Key claim comparison</a> · <a href="listing-source.zip">Archived listing sources</a>.</p></article>'''
    index=index.replace('<article>',insert+'<article>',1)
index=index.replace('All 200 buyer/seller messages, without screenshots or columns.', '199 buyer/seller messages, without screenshots or columns; promotional welcome M017 omitted.')
index=index.replace('Completeness review followed by buyer/seller chat and the full English transcript.','Chat-only packet. The combined listing + chat packet above includes the advertising evidence.')
index=index.replace('Lazada seller chat evidence','Lazada native-4K listing and chat evidence')
(out/'index.html').write_text(index)

checks=json.loads((out/'validation.json').read_text())
for p in [cover,research,out/'completeness-review.pdf',out/'card-response-draft.pdf',out/'chat-evidence-packet.pdf',out/'dispute-evidence-packet.pdf']:
    with fitz.open(p) as d:
        checks[p.name]={'pages':len(d),'bytes':p.stat().st_size}
        assert all(abs(page.rect.width-A4[0])<1 and abs(page.rect.height-A4[1])<1 for page in d)
        if p==cover:
            for n in range(len(d)):
                d[n].get_pixmap(matrix=fitz.Matrix(1.4,1.4)).save(root/f'listing-claim-preview-{n+1}.png')
        if p.name=='card-response-draft.pdf':
            t=''.join(page.get_text() for page in d)
            assert 'Native 4K 90 Hz' in t and '1366x768' in t and '32.jpg' in t
            d[0].get_pixmap(matrix=fitz.Matrix(1.4,1.4)).save(root/'revised-letter-preview.png')
checks['listing_original_ad_images']=35
checks['combined_sections']=sections
checks['native_claim_source']={'file':'32.jpg','description_image':23,'sha256':hashlib.sha256((assets/'32.jpg').read_bytes()).hexdigest(),'url':u}
(out/'validation.json').write_text(json.dumps(checks,indent=2)+'\n')
readme=out/'README.txt';text=readme.read_text()
if 'ADDED LISTING EVIDENCE' not in text:
    text+='''\nADDED LISTING EVIDENCE — 3 December 2026\nThe combined dispute-evidence-packet.pdf leads with the seller's explicit Native 4K 90 Hz artwork (32.jpg), then includes the full earlier listing research/translations, all 35 ad images, completeness review and translated chat. The future letter now cites that advertising claim directly against the seller's later 1366x768 native-resolution statement.\nThe listing-source folder and listing-source.zip preserve the original research Markdown, product/share HTML captures, embedded product data, image-source URLs and all 35 original image files. A SHA-256 manifest accompanies them. The archive date is 26 November, not the 17 November purchase date. No original research conclusion was silently rewritten.\n'''
    readme.write_text(text)
print(json.dumps({k:checks[k] for k in ['listing-research-and-translations.pdf','listing-claim-overview.pdf','card-response-draft.pdf','dispute-evidence-packet.pdf','listing_original_ad_images']},indent=2))
