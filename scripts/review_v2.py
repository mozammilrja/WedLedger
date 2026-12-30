"""Compare the 456 exported Stitch screens to Android captures and print review sheets.

The export contains one light English image per screen. For the other variants
check the native captures against the same locale/theme Compose rendering.
Metrics rank differences for investigation. They do not constitute sign-off.
"""
import csv
import hashlib
import re
import sys
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageOps, ImageStat

root = Path(__file__).resolve().parents[1]
out = root / 'verification/v2'
sheets = out / 'review'
sheets.mkdir(exist_ok=True)
design = root / 'design/v2/stitch_wedledger_universal_os_extension'
screens = {p.parent.name.split('_')[0].upper() if not p.parent.name.startswith('sup_t01') else 'SUP-T01':p
           for p in sorted(design.glob('*/screen.png')) if re.match(r'(?:\d{3}|[a-z]{1,2}\d{2}|sup_t01)_',p.parent.name)}
screens["141"] = out / "141.png"
assert len(screens)==456, len(screens)
variants = ['en_light','en_dark','hi_light','hi_dark']
files = {}
for batch in ['A','B','C','D','E','F','cloud','recheck']:
    for f in (out / batch).glob('*.webp'):
        files[f.stem] = f

def thumb(p):
    with Image.open(p) as im:
        return im.convert('RGB').resize((48,100),Image.Resampling.BOX)

def delta(a,b):
    return round(sum(ImageStat.Stat(ImageChops.difference(a,b)).mean)/3,2)

def digest(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()

def review(ids, group):
    for start in range(0,len(ids),24):
        selection=ids[start:start+24]
        sheet=Image.new('RGB',(6*218,4*243),'#53505a')
        draw=ImageDraw.Draw(sheet)
        for k,i in enumerate(selection):
            x,y=k%6*218,k//6*243
            draw.text((x+3,y+1),i,fill='white')
            for j,p in enumerate((screens[i], files[i+'_en_light'])):
                with Image.open(p) as im:
                    image=ImageOps.contain(im.convert('RGB'),(104,226),Image.Resampling.LANCZOS)
                    sheet.paste(image,(x+2+106*j,y+15))
        sheet.save(sheets/f'{group}-{start//24+1}.jpg', quality=92)

if len(sys.argv)>1:
    for batch in sys.argv[1:]:
        ids = [i for i in screens if (out/batch/f'{i}_en_light.webp').exists()]
        review(ids,batch)
    sys.exit()

rows=[]
missing=[]
seen=set()
for i,ref in screens.items():
    pair={}
    for v in variants:
        key=f'{i}_{v}'
        if key not in files:
            missing.append(key)
            continue
        seen.add(key)
        f=files[key]
        native=thumb(f)
        pair[v]=native
        host=root/f'verification/native/{key}.png'
        row=[i,v,str(f.relative_to(root)),digest(f),str(ref.relative_to(root)),digest(ref),
             delta(native,thumb(ref)) if v=='en_light' else '',
             delta(native,thumb(host)) if host.exists() else '',
             round(ImageStat.Stat(native.convert('L')).mean[0],1)]
        rows.append(row)
        if ImageStat.Stat(native.convert('L')).stddev[0]<4:
            print('Check blank screen',key)
    for a,b in [('en_light','en_dark'),('hi_light','hi_dark'),('en_light','hi_light'),('en_dark','hi_dark')]:
        if a in pair and b in pair and delta(pair[a],pair[b])<0.25:
            print('Check identical variants',i,a,b)
with (out/'comparison.csv').open('w', newline='') as f:
    w=csv.writer(f)
    w.writerow(['screen','variant','capture','sha256','reference','reference_sha256','stitch_mean_channel_difference','compose_mean_channel_difference','luminance'])
    w.writerows(rows)
(out/'missing.txt').write_text(''.join(k+'\n' for k in missing))
print(len(rows),'base images,',len(files)-len(seen),'additional states,',len(missing),'missing')
sys.exit(bool(missing))
