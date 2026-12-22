import sys, json, subprocess
from PIL import Image
tag=sys.argv[1]; out=sys.argv[2]
cams=json.load(open('out/fit_cams.json'))
eyetex=sys.argv[3] if len(sys.argv)>3 else None
meshes=[{"obj":f"/out/head_{tag}.obj","tex":"/out/skin_tex.png","kind":"std","rough":0.62}]
meshes.append({"obj":f"/out/eyes_{tag}.obj","tex":eyetex,"kind":"std","rough":0.15} if eyetex else {"obj":f"/out/eyes_{tag}.obj","color":"#dfe3e6"})
# soft light: projected texture already carries the reference's lighting
light=json.loads(sys.argv[4]) if len(sys.argv)>4 else {"hemi":0.9,"amb":0.35,"key":1.5,"fill":0.45,"keyPos":[-2.0,3.0,6],"fillPos":[5,0.5,3]}
views=[('rfront',cams['rfront']),('r34a',cams['r34a']),('rprofile',cams['rprofile'])]
cfg={"meshes":meshes,"light":light,"views":[{"out":f"out/{out}_{v}.png","w":1122,"h":1402,"ortho":{"s":c[0],"R2":c[1],"t":c[2]}} for v,c in views]}
json.dump(cfg,open('out/cfg_tmp.json','w')); subprocess.run(['node','web/render.js','out/cfg_tmp.json'],check=True)
import os as _os; R=_os.environ.get('MH_REFS','refs').rstrip('/')+'/'
crop=(230,250,1060,1250); W=830//2; H=1000//2
o=Image.new('RGB',(W*3,H*2))
for j,(v,_) in enumerate(views):
    o.paste(Image.open(R+v+'.png').convert('RGB').crop(crop).resize((W,H)),(j*W,0))
    o.paste(Image.open(f'out/{out}_{v}.png').convert('RGB').crop(crop).resize((W,H)),(j*W,H))
o.save(f'out/{out}_cmp.png'); print('saved')
# AI Studio sync refresh 2026-12-22
