import sys, json, subprocess
from PIL import Image
tag=sys.argv[1]; tex=sys.argv[2] if len(sys.argv)>2 and sys.argv[2]!='-' else None
cams=json.load(open('out/fit_cams.json'))
views=['rfront','r34a','rprofile']
meshes=[{"obj":f"/out/head_{tag}.obj","color":"#d9b39b"},{"obj":f"/out/eyes_{tag}.obj","color":"#e8e8e8"}]
if tex:
    meshes=[{"obj":f"/out/head_{tag}.obj","tex":tex,"kind":"std","rough":0.55},{"obj":f"/out/eyes_{tag}.obj","tex":tex.replace('skin','eyes'),"kind":"std","rough":0.2}]
cfg={"meshes":meshes,"light":{"hemi":1.0,"key":1.3,"fill":0.5,"keyPos":[2,3,6]},
     "views":[{"out":f"out/{tag}_{v}.png","w":1122,"h":1402,"ortho":{"s":cams[v][0],"R2":cams[v][1],"t":cams[v][2]}} for v in views]}
json.dump(cfg,open('out/cfg_tmp.json','w')); subprocess.run(['node','web/render.js','out/cfg_tmp.json'],check=True)
import os as _os; R=_os.environ.get('MH_REFS','refs').rstrip('/')+'/'
rows=[]
for v in views:
    a=Image.open(R+v+'.png').convert('RGB'); b=Image.open(f'out/{tag}_{v}.png').convert('RGB')
    m=Image.blend(a,b,0.5)
    crop=(230,250,1060,1250)
    rows.append([a.crop(crop),b.crop(crop),m.crop(crop)])
W=830//2; H=1000//2
o=Image.new('RGB',(W*3,H*3))
for i,r in enumerate(rows):
    for j,im in enumerate(r): o.paste(im.resize((W,H)),(j*W,i*H))
o.save(f'out/{tag}_cmp.png'); print('saved')
# AI Studio sync refresh 2026-12-22
