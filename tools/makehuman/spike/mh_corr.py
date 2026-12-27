# Map mediapipe landmarks detected on the MH front render back onto MH surface points (barycentric).
import sys; sys.path.insert(0,'scripts')
from fitlib import *
V,VT,F,FT,G=load_obj(); Va=adult_female(V)
hf=head_faces(Va,F,G); T=tri_faces(F,hf)
eyes_P,_,eyeF,_=fit_mhclo(Va,MH+'eyes/high-poly/high-poly.mhclo')
lm=json.load(open('out/base_lm.json'))
cams={'out/base_front.png':cam_from_three([0,6.55,9.5],[0,6.55,1.0],20,700,875),
      'out/base_34.png':cam_from_three([5.5,6.55,7.8],[0,6.55,0.6],20,700,875)}
corr={}
for key in ['out/base_front.png','out/base_34.png']:
    c=cams[key]; L=np.array(lm[key])
    res=[]
    for j in range(468):
        o,d=pixel_ray(c,L[j,0],L[j,1]); h=raycast(Va,T,o,d)
        if h is None: res.append(None); continue
        k,b=h; n=np.cross(Va[T[k,1]]-Va[T[k,0]],Va[T[k,2]]-Va[T[k,0]]); n/=np.linalg.norm(n)
        res.append((T[k].tolist(),b.tolist(),float(abs(n@d))))
    corr[key]=res
    print(key,'hits',sum(r is not None for r in res))
# choose per landmark the view whose ray is least grazing
final=[]
for j in range(468):
    best=None
    for key in corr:
        r=corr[key][j]
        if key=="out/base_front.png": best=r
    final.append(best)
json.dump(final,open('out/mh_corr.json','w'))
print('final',sum(r is not None for r in final))
# AI Studio sync refresh 2026-12-22
