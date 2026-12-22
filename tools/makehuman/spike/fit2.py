# Shape fit v2: front + 3/4 views by landmarks; profile by silhouette + near-side landmarks.
import sys; sys.path.insert(0,'scripts')
from fitlib import *
from scipy.optimize import lsq_linear, least_squares
from PIL import Image
lam=float(sys.argv[1]) if len(sys.argv)>1 else 3.0
V,VT,F,FT,G=load_obj(); Va=adult_female(V); nv=len(Va)
SKIP={'mouth-dimples-in','mouth-dimples-out','mouth-laugh-lines-in','mouth-laugh-lines-out','eye-bag-incr','eye-bag-decr',
      'eye-bag-in','eye-bag-out','eye-bag-height-incr','eye-bag-height-decr','chin-cleft-incr','chin-cleft-decr'}
vars_=[v for v in target_vars() if v[0] not in SKIP]; K=len(vars_); D=load_deltas(nv,vars_)
corr=json.load(open('out/mh_corr.json')); ref=json.load(open('out/ref_lm.json'))
FOREHEAD={10,338,297,332,284,251,21,54,103,67,109,151,9,8,107,66,105,63,70,336,296,334,293,300,69,108,104,68,71,299,337,333,298,301}
OVAL={10,338,297,332,284,251,389,356,454,323,361,288,397,365,379,378,400,377,152,148,176,149,150,136,172,58,132,93,234,127,162,21,54,103,67,109}
use=[j for j in range(468) if corr[j] is not None and j not in FOREHEAD]
idx=np.array([corr[j][0] for j in use]); bar=np.array([corr[j][1] for j in use])
dL=np.array([(D[k][idx]*bar[:,:,None]).sum(1) for k in range(K)])
def Lm(w): return (Va[idx]*bar[:,:,None]).sum(1)+np.tensordot(w,dL,1)
views={'rfront':1.5,'r34a':1.0,'r34b':0.7,'r34c':0.7,'r34d':0.7}
obs={v:np.array(ref[v]['lm'])[use][:,:2] for v in views}
base_w={v:np.where([j in OVAL for j in use],1.5 if v=='rfront' else 0.7,1.0)*views[v] for v in views}
# profile: silhouette polyline (image px) and near-side/midline landmarks
im=np.asarray(Image.open(__import__('os').environ.get('MH_REFS','refs').rstrip('/')+'/rprofile.png').convert('RGB')).astype(float).mean(2)
sil=np.array([[np.where(im[y,:1100]>45)[0].max(),y] for y in range(468,906,2)],float)
PROF_LM=[1,4,0,17,152,33,133,61,159,145]   # nose tip, pronasale, lips, chin, near (right) eye corners, mouth corner, lids
pl=[use.index(j) for j in PROF_LM if j in use]
pobs=np.array(ref['rprofile']['lm'])[use][pl][:,:2]
mid=np.where((np.abs(Va[:,0])<1e-4)&(Va[:,2]>0.6)&(Va[:,1]>5.70)&(Va[:,1]<7.05))[0]
# keep only skin-surface midline verts (body group)
bodyv=set(np.concatenate([F[i] for i,g in enumerate(G) if g=='body']).tolist()); mid=np.array([i for i in mid if i in bodyv])
# only the outermost (silhouette-forming) midline verts per height band
keep={}
for i in mid:
    b=int(Va[i,1]/0.012)
    if b not in keep or Va[i,2]>Va[keep[b],2]: keep[b]=i
bands=sorted(keep); zb=np.array([Va[keep[b],2] for b in bands])
good=[keep[b] for k,b in enumerate(bands) if zb[k] >= np.max(zb[max(0,k-3):k+4]) - 0.12]
mid=np.array(sorted(good)); print('profile verts',len(mid))
def rotm(a,b,c):
    ca,sa,cb,sb,cc,sc=np.cos(a),np.sin(a),np.cos(b),np.sin(b),np.cos(c),np.sin(c)
    Ry=np.array([[ca,0,sa],[0,1,0],[-sa,0,ca]]); Rx=np.array([[1,0,0],[0,cb,-sb],[0,sb,cb]]); Rz=np.array([[cc,-sc,0],[sc,cc,0],[0,0,1]])
    return Rz@Rx@Ry
def pproj(p,X):
    a,b,c,s,tx,ty=p; R=rotm(a,b,c); q=s*(X@R[:2].T)+[tx,ty]; q[:,1]=-q[:,1]; return q
def sil_res(q):
    # signed distance of points to silhouette polyline (only for points within its y-range)
    out=np.zeros(len(q)); nrm=np.zeros((len(q),2)); ok=(q[:,1]>sil[0,1])&(q[:,1]<sil[-1,1])
    for i in np.where(ok)[0]:
        d=np.linalg.norm(sil-q[i],axis=1); k=np.argmin(d); k0=max(k-2,0); k1=min(k+2,len(sil)-1)
        tng=sil[k1]-sil[k0]; tng/=np.linalg.norm(tng); n=np.array([tng[1],-tng[0]])
        if n[0]<0: n=-n
        out[i]=n@(q[i]-sil[k]); nrm[i]=n
    return out,nrm,ok
def solve_cam(X,p,w):
    q=p.copy(); q[:,1]=-q[:,1]; W=w[:,None]; mx=(X*W).sum(0)/w.sum(); mq=(q*W).sum(0)/w.sum()
    A=np.linalg.lstsq((X-mx)*W,(q-mq)*W,rcond=None)[0].T; U,S,Vt=np.linalg.svd(A,full_matrices=False); R2=U@Vt; s=S.mean()
    return s,R2,mq-s*R2@mx
def proj(c,X): s,R2,t=c; q=s*(X@R2.T)+t; q[:,1]=-q[:,1]; return q
w=np.load('out/fit_w.npy') if False else np.zeros(K)
pcam=np.array([np.radians(90),0.0,0.0,1.0,0,0])
def Xmid(w): return Va[mid]+np.tensordot(w,D[:,mid],1)
for it in range(16):
    X=Lm(w); Xf=Va+np.tensordot(w,D,1)
    a=Xf[idx[:,0]];b=Xf[idx[:,1]];c=Xf[idx[:,2]]; Nl=np.cross(b-a,c-a); Nl/=np.linalg.norm(Nl,axis=1,keepdims=True)
    cams={}; wts={}
    for v in views:
        c0=solve_cam(X,obs[v],base_w[v]); R3=np.cross(c0[1][0],c0[1][1])
        wts[v]=base_w[v]*np.clip((Nl@R3-0.15)/0.25,0,1); cams[v]=solve_cam(X,obs[v],wts[v])
    # profile camera: silhouette + landmarks
    if it==0:
        # init scale/translation from nose tip & chin
        Xm=Xmid(w); s0=(pobs[3,1]-pobs[0,1])/ (X[pl][0,1]-X[pl][3,1]); pcam[3]=s0
        q=pproj(pcam,X[pl][:1]); pcam[4]+=pobs[0,0]-q[0,0]; pcam[5]-=pobs[0,1]-q[0,1]
    def pres(p):
        q=pproj(p,Xmid(w)); r,_,ok=sil_res(q); ql=pproj(p,X[pl])
        return np.concatenate([r*1.0,(ql-pobs).ravel()*0.5])
    lo=[np.radians(85),np.radians(-12),np.radians(-12),0.01,-1e5,-1e5]; hi=[np.radians(95),np.radians(12),np.radians(12),1e4,1e5,1e5]
    pcam=least_squares(pres,np.clip(pcam,lo,hi),bounds=(lo,hi)).x
    # linear system in w
    rows=[];rhs=[]
    for v in views:
        s,R2,t=cams[v]; ww=np.sqrt(wts[v])[:,None]
        base=proj(cams[v],X)
        J=np.stack([s*(dL[k]@R2.T)*np.array([1,-1]) for k in range(K)],-1)
        rows.append((J*ww[:,:,None]).reshape(-1,K)); rhs.append(((obs[v]-base+np.einsum('nck,k->nc',J,w))*ww).reshape(-1))
    a_,b_,c_,s,tx,ty=pcam; R=rotm(a_,b_,c_)
    q=pproj(pcam,Xmid(w)); r,nrm,ok=sil_res(q)
    Jm=np.stack([s*(D[k][mid]@R[:2].T)*np.array([1,-1]) for k in range(K)],-1)   # (m,2,K)
    Js=np.einsum('mc,mck->mk',nrm,Jm)[ok]; ws=2.0
    rows.append(Js*ws); rhs.append((-r[ok]+Js@w)*ws)
    ql=pproj(pcam,X[pl]); Jl=np.stack([s*(dL[k][pl]@R[:2].T)*np.array([1,-1]) for k in range(K)],-1)
    rows.append(Jl.reshape(-1,K)*0.7); rhs.append(((pobs-ql)+np.einsum('nck,k->nc',Jl,w)).ravel()*0.7)
    Aall=np.vstack(rows); sc=np.median(np.abs(Aall).max(0))
    A=np.vstack([Aall,np.sqrt(lam)*sc*np.eye(K)]); bb=np.concatenate(rhs+[np.zeros(K)])
    w=lsq_linear(A,bb,bounds=(0,1)).x
X=Lm(w)
err={v:float(np.sqrt((np.linalg.norm(proj(cams[v],X)-obs[v],axis=1)**2*(wts[v]>0)).sum()/(wts[v]>0).sum())/cams[v][0]) for v in views}
q=pproj(pcam,Xmid(w)); r,_,ok=sil_res(q); err['prof_sil']=float(np.sqrt((r[ok]**2).mean())/pcam[3])
print('lam',lam,'rms (dm):',{k:round(e,4) for k,e in err.items()})
print('profile cam yaw/pitch/roll deg',np.degrees(pcam[:3]).round(1))
print([(vars_[k][0],round(float(w[k]),2)) for k in np.argsort(-w)[:25] if w[k]>0.05])
np.save('out/fit_w.npy',w); Xf=Va+np.tensordot(w,D,1); np.save('out/fit_V.npy',Xf)
R=rotm(*pcam[:3]); camsj={v:[float(cams[v][0]),np.array(cams[v][1]).tolist(),np.array(cams[v][2]).tolist()] for v in views}
camsj['rprofile']=[float(pcam[3]),R[:2].tolist(),[float(pcam[4]),float(pcam[5])]]
json.dump(camsj,open('out/fit_cams.json','w'))
# AI Studio sync refresh 2026-12-22
