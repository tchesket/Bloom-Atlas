# usage: python scripts/design.py designs/<name>.json  -> out/head_<name>.obj, renders, sheet
import sys, json, subprocess, os; sys.path.insert(0,'scripts')
from fitlib import *; from subdiv import *
from PIL import Image
spec=json.load(open(sys.argv[1])); tag=os.path.basename(sys.argv[1])[:-5]
V,VT,F,FT,G=load_obj(); Vb=adult_female(V)
vars_=dict(target_vars())
Vd=Vb.copy()
for n,w in spec.get('w',{}).items():
    for p in vars_[n]:
        i,d=load_target(p)
        if len(i): Vd[i]+=w*d
np.save(f'out/{tag}_V.npy',Vd)
subprocess.run([sys.executable,'scripts/export_fit.py',f'out/{tag}_V.npy',tag],check=True)
if spec.get('lashes'):
    subprocess.run([sys.executable,'scripts/lashes.py',f'out/{tag}_V.npy',tag],check=True)
    spec.setdefault('extra',[]).append({"obj":f"/out/lashes_{tag}.obj","tex":"/out/lash_tex.png","kind":"std","rough":0.7,"alpha":True})
c=np.array([0,6.62,0.55]); D=7.6; fov=19
views=[('front',0),('q34',-35),('prof',-90)]
def eye(a): a=np.radians(a); return [float(c[0]+D*np.sin(a)),6.70,float(c[2]+D*np.cos(a))]
tex=spec.get('tex','/out/skin_tex.png'); etex=spec.get('eyetex','/out/eyes_tex.png')
light=spec.get('light',{"hemi":0.9,"amb":0.35,"key":1.5,"fill":0.45,"keyPos":[-2.0,3.0,6],"fillPos":[5,0.5,3]})
extra=spec.get('extra',[])
cfgs=[]
for mode in spec.get('modes',['clay','tex']):
    if mode=='clay': meshes=[{"obj":f"/out/head_{tag}.obj","color":"#d9b39b"},{"obj":f"/out/eyes_{tag}.obj","color":"#e8e8e8"}]
    else: meshes=[{"obj":f"/out/head_{tag}.obj","tex":tex,"kind":"std","rough":0.6},{"obj":f"/out/eyes_{tag}.obj","tex":etex,"kind":"std","rough":0.15}]+extra
    cfgs.append({"meshes":meshes,"light":light,"views":[{"out":f"out/{tag}_{mode}_{v}.png","w":700,"h":820,"fov":fov,"eye":eye(a),"target":c.tolist()} for v,a in views]})
for cf in cfgs:
    json.dump(cf,open('out/cfg_tmp.json','w')); subprocess.run(['node','web/render.js','out/cfg_tmp.json'],check=True)
modes=spec.get('modes',['clay','tex']); W,H=700,820; o=Image.new('RGB',(W*3,H*len(modes)))
for r,mode in enumerate(modes):
    for j,(v,_) in enumerate(views): o.paste(Image.open(f'out/{tag}_{mode}_{v}.png').convert('RGB'),(j*W,r*H))
o.resize((W*3//2,H*len(modes)//2)).save(f'out/{tag}_sheet.png'); print('sheet',f'out/{tag}_sheet.png')
# AI Studio sync refresh 2026-12-22
