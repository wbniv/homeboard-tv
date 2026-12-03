from pathlib import Path
import runpy,json,re
r=Path('/case');data=runpy.run_path(str(r/'transcript-data.py'))
boxes=json.loads((r/'bubble-boxes.json').read_text())
spans=data['base']['SPANS'];order={s:i for i,(s,*_) in enumerate(spans)}
messages=[];used=set()
for m in data['MESSAGES']:
 m=dict(m);sid=m['source'];y=m['anchor']
 if m['bounds']:
  a,b=m['bounds']
 else:
  possible=[(i,x) for i,x in enumerate(boxes[str(sid)]) if x['speaker']==m['speaker']]
  def dist(item):
   _,x=item
   return max(x['y0']-y,0,y-x['y1'])
  i,best=min(possible,key=dist)
  assert dist((i,best))<70,(sid,y,m['text'],best)
  assert (sid,i) not in used,('Duplicate bubble assignment',sid,y,m['text'],best)
  used.add((sid,i));a,b=best['y0'],best['y1']
 m['source']=f'S{sid:02}';m['crop']=[128,a,880,b]
 m['date_context']=next(s[3] for s in spans if s[0]==sid)
 messages.append(m)
messages.sort(key=lambda m:(order[int(m['source'][1:])],m['crop'][1]))
for i,m in enumerate(messages,1):m['id']=f'M{i:03}'
dates={
 '25 Nov 2026':('2026-11-25','25 November 2026','Inferred from Yesterday in the 26 November capture.'),
 '26 Nov 2026':('2026-11-26','26 November 2026','Inferred from same-day timestamps and the capture date.'),
 '27 Nov 2026':('2026-11-27','27 November 2026','Inferred from the day transition in the 27 November capture.'),
 '1 Dec 2026':('2026-12-01','1 December 2026','Date shown as 01/12 in the chat.'),
}
current=None
for i,m in enumerate(messages):
 match=re.match(r'(\d{1,2} (?:Nov|Dec) 2026)',m['timestamp'] or '')
 new_date=match[1] if match else current
 if i==0 or new_date!=current:
  m['date_transition']=(dict(zip(('iso','heading','basis'),dates[new_date])) if new_date else
                        dict(iso=None,heading='Undated opening exchange',basis='No message date is shown for this opening section.'))
 current=new_date
 m['chat_date']=dates[current][0] if current else None
assert [m['date_transition']['iso'] for m in messages if 'date_transition' in m]==[None,'2026-11-25','2026-11-26','2026-11-27','2026-12-01']
(r/'transcript-bound.json').write_text(json.dumps(messages,indent=2,ensure_ascii=False)+'\n')
for sid,*_ in spans:
 leftovers=[x for i,x in enumerate(boxes[str(sid)]) if (sid,i) not in used and not any(m['source']==f'S{sid:02}' and m['kind']=='attachment' and m['crop'][1]<=x['y0'] and x['y1']<=m['crop'][3] for m in messages)]
 if leftovers:print('Unselected rectangles',sid,[(x['speaker'],x['y0'],x['y1']) for x in leftovers])
print('Bound',len(messages),'buyer/seller messages/attachments.')
