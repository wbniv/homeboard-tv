from pathlib import Path
import json,runpy
from PIL import Image
r=Path('/case');data=runpy.run_path(str(r/'chat-data.py'))
files={i:p for i,p in enumerate(sorted((r/'originals').iterdir()),1)}
allboxes={}
for sid,y0,y1,*_ in data['SPANS']:
 im=Image.open(files[sid]).convert('RGB').resize((252,Image.open(files[sid]).height//4),Image.Resampling.NEAREST)
 p=im.load();boxes=[]
 for speaker,color in [('Seller',(255,255,255)),('Buyer',(232,240,255))]:
  ys=[]
  for y in range(im.height):
   n=sum(all(abs(p[x,y][c]-color[c])<=2 for c in range(3)) for x in range(35,220))
   if n>=15:ys.append(y)
  if not ys:continue
  groups=[];start=last=ys[0]
  for y in ys[1:]:
   if y-last<=2:last=y
   else:groups.append((start*4,last*4+4));start=last=y
  groups.append((start*4,last*4+4))
  boxes.extend(dict(speaker=speaker,y0=a,y1=b) for a,b in groups if b-a>=40 and a>=y0-4 and b<=y1+4)
 allboxes[str(sid)]=sorted(boxes,key=lambda x:x['y0'])
(r/'bubble-boxes.json').write_text(json.dumps(allboxes,indent=2))
for s,boxes in allboxes.items():print(s,' '.join(x['speaker'][0]+':'+str(x['y0'])+'-'+str(x['y1']) for x in boxes))
