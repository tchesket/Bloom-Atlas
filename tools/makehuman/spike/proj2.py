import sys, time; sys.path.insert(0,'scripts')
from fitlib import *; from subdiv import *; from raster import *
from PIL import Image
T=int(sys.argv[1]) if len(sys.argv)>1 else 2048
DELIGHT=True
V,VT,F,FT,G=load_obj(); Vf=np.load('out/fit_V.npy')
hf=head_faces(adult_female(V),F,G)
used=np.unique(np.concatenate([F[i] for i in hf])); rm=-np.ones(len(V),int); rm[used]=np.arange(len(used))
HV=Vf[used]; HF=[rm[F[i]].tolist() for i in hf]; HFT=[FT[i] for i in hf]
SV,SF,SUV,SFT=catmull_clark(HV,HF,VT,HFT); SN=vertex_normals(SV,SF)
tris=np.array([[f[0],f[1],f[2]] for f in SF]+[[f[0],f[2],f[3]] for f in SF])
ttri=np.array([[t[0],t[1],t[2]] for t in SFT]+[[t[0],t[2],t[3]] for t in SFT])
uvmin=SUV.min(0); uvmax=SUV.max(0); print('uv bbox',uvmin.round(3),uvmax.round(3))
# eyes
EP,EVT,EF,EFT=fit_mhclo(Vf,MH+'eyes/high-poly/high-poly.mhclo')
etris=np.array([[f[0],f[k],f[k+1]] for f in EF for k in range(1,len(f)-1)])
cams=json.load(open('out/fit_cams.json'))
import os as _os; R=_os.environ.get('MH_REFS','refs').rstrip('/')+'/'
VW={'rfront':1.0,'r34a':0.8,'r34b':0.5,'r34c':0.5,'r34d':0.8,'rprofile':0.8}
# UV-space raster of head: texel -> (tri, bary)
t0=time.time()
UVp=np.stack([SUV[:,0]*T, (1-SUV[:,1])*T],1)
_,tid,tb=raster_tris(UVp[ttri.reshape(-1)].reshape(-1,2), np.zeros(len(ttri)*3), np.arange(len(ttri)*3).reshape(-1,3), T, T)
cov=tid>=0; print('uv raster',round(time.time()-t0,1),'s covered',cov.mean().round(3))
ti=tid[cov]; b=tb[cov]
Pt=(SV[tris[ti]]*b[:,:,None]).sum(1); Nt=(SN[tris[ti]]*b[:,:,None]).sum(1); Nt/=np.linalg.norm(Nt,axis=1,keepdims=True)
acc=np.zeros((len(Pt),3)); wsum=np.zeros(len(Pt))
for v,vw in VW.items():
    s,R2,t=cams[v]; R2=np.array(R2); t=np.array(t); R3=np.cross(R2[0],R2[1])
    img=np.asarray(Image.open(R+v+'.png').convert('RGB')).astype(np.float32); H,W=img.shape[:2]
    sg=np.load(f'out/seg_{v}.npz')
    from scipy import ndimage as ndi
    fm=sg['face']>0.5; lab,n=ndi.label(fm)
    if n>1:
        sizes=ndi.sum(fm,lab,range(1,n+1)); fm=lab==(1+int(np.argmax(sizes)))   # drop ears (separate blobs)
    skin=np.clip(fm*sg['face']+sg['body'],0,1)
    hair=np.clip(ndi.maximum_filter(sg["hair"],size=17)*1.5,0,1)          # dilated hair mask
    skin=ndi.minimum_filter(skin,size=5)
    # exclude the eye openings (sclera/iris) from the skin texture
    from PIL import ImageDraw
    LMv=np.array(json.load(open('out/ref_lm.json'))[v]['lm'])
    em=Image.new('L',(W,H),0); dr=ImageDraw.Draw(em)
    for ring in ([33,7,163,144,145,153,154,155,133,173,157,158,159,160,161,246],[362,382,381,380,374,373,390,249,263,466,388,387,386,385,384,398]):
        dr.polygon([tuple(LMv[k,:2]) for k in ring],fill=255)
    mouth=[78,191,80,81,82,13,312,311,310,415,308,324,318,402,317,14,87,178,88,95]
    mm=Image.new('L',(W,H),0); ImageDraw.Draw(mm).polygon([tuple(LMv[k,:2]) for k in mouth],fill=255)
    em=ndi.maximum_filter(np.asarray(em)>0,size=7)|ndi.maximum_filter(np.asarray(mm)>0,size=9); skin=skin*(~em)
    # de-light: divide out large-scale luminance (sigma ~ 1/12 face width), keep chroma and fine detail
    if DELIGHT:
        Y=img@np.array([0.299,0.587,0.114],np.float32); Mk=(skin>0.5).astype(np.float32)
        sig=float(sys.argv[2]) if len(sys.argv)>2 else 28.0
        Lb=ndi.gaussian_filter(Y*Mk,sig)/np.maximum(ndi.gaussian_filter(Mk,sig),1e-3)
        Yt=np.median(Y[Mk>0]); img=np.clip(img*(Yt/np.maximum(Lb,20))[...,None],0,255)
    # fade out within ~22 px of any non-skin pixel (hair edges, silhouette)
    dist=ndi.distance_transform_edt((skin>0.5)&(hair<0.2)); skin=skin*np.clip(dist/22.0,0,1)
    def toimg(X): q=s*(X@R2.T)+t; return np.stack([q[:,0],-q[:,1]],1), X@R3
    allV=np.vstack([SV,EP]); alltr=np.vstack([tris,etris+len(SV)])
    P2,Z=toimg(allV); zb,_,_=raster_tris(P2,Z,alltr,H,W)
    q,zt=toimg(Pt); xi=np.clip(q[:,0].astype(int),0,W-1); yi=np.clip(q[:,1].astype(int),0,H-1)
    vis=zt>=zb[yi,xi]-0.012
    facing=np.clip(Nt@R3,0,1)
    m=bilinear(skin[...,None],q[:,0],q[:,1])[:,0]*(1-bilinear(hair[...,None],q[:,0],q[:,1])[:,0])
    brow=np.clip((6.965-Pt[:,1])/0.10,0,1)                      # nothing above the brows (fringe)
    ear=np.clip((np.abs(Pt[:,0])-0.62)/-0.05,0,1)                # nothing on the ears
    wgt=vw*vis*np.clip((facing-0.2)/0.8,0,1)**4*np.clip((m-0.5)/0.4,0,1)*brow*ear
    acc+=bilinear(img,q[:,0],q[:,1])*wgt[:,None]; wsum+=wgt
    print(v,'texels used',int((wgt>0.01).sum()),round(time.time()-t0,1),'s')
from scipy import ndimage as ndi
col=np.zeros((T,T,3)); wt=np.zeros((T,T))
known=wsum>0.02
cc=np.zeros((len(Pt),3)); cc[known]=acc[known]/wsum[known,None]
col[cov]=cc; wt[cov]=np.clip(wsum/0.15,0,1)*known
good=(wsum>0.5); tone=np.median(cc[good],0); print('tone',tone.round())
sc=T/4096
def nblur(X,W,s): return ndi.gaussian_filter(X*W[...,None],(s,s,0))/np.maximum(ndi.gaussian_filter(W,s),1e-4)[...,None]
L=nblur(col,wt,40*sc)                       # local low-pass of projected colour
Ls=nblur(col,wt,160*sc); ws=np.clip(ndi.gaussian_filter(wt,160*sc)*1.6,0,1)[...,None]
B=tone*(1-ws)+Ls*ws                          # seamless base tone field
Lb=nblur(B,np.ones_like(wt),40*sc)
det=(col-L)*wt[...,None]                    # high-pass detail where projected
ym=np.full((T,T),9.0); ym[cov]=Pt[:,1]; um=ndi.gaussian_filter(np.clip((6.86-ym)/0.12,0,1),20*sc)
dm=ndi.gaussian_filter(np.clip((6.99-ym)/0.06,0,1)*wt,12*sc)
fin=B+(L-Lb)*(np.clip(ndi.gaussian_filter(wt,30*sc),0,1)*um)[...,None]+det*(1+0.6*(1-um))[...,None]*(dm/np.maximum(wt,1e-3)).clip(0,1)[...,None]
fin=push_pull(np.where(cov[...,None],fin,0),cov.astype(float))
rng=np.random.default_rng(1); n=ndi.gaussian_filter(rng.standard_normal((T,T)),1.2*sc+0.6)
fin=fin*(1+0.018*n/n.std())[...,None]       # faint pore/grain variation everywhere
Image.fromarray(np.clip(fin,0,255).astype(np.uint8)).save('out/skin_tex2.png'); print('saved skin_tex2')
# AI Studio sync refresh 2026-12-22
