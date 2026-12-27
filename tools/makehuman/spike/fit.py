import sys; sys.path.insert(0,'scripts')
from fitlib import *
from scipy.optimize import lsq_linear
V,VT,F,FT,G=load_obj(); Va=adult_female(V); nv=len(Va)
vars_=target_vars(); K=len(vars_); print('vars',K)
D=load_deltas(nv,vars_)
corr=json.load(open('out/mh_corr.json'))
ref=json.load(open('out/ref_lm.json'))
# landmark subset: drop iris (468+) and forehead/hairline oval points (hidden by fringe in refs)
FOREHEAD={10,338,297,332,284,251,21,54,103,67,109,151,9,8,107,66,105,63,70,336,296,334,293,300,69,108,104,68,71,299,337,333,298,301}
OVAL={10,338,297,332,284,251,389,356,454,323,361,288,397,365,379,378,400,377,152,148,176,149,150,136,172,58,132,93,234,127,162,21,54,103,67,109}
use=[j for j in range(468) if corr[j] is not None and j not in FOREHEAD]
idx=np.array([corr[j][0] for j in use]); bar=np.array([corr[j][1] for j in use])
def L_of(X): return (X[idx]*bar[:,:,None]).sum(1)              # (n,3)
dL=np.array([(D[k][idx]*bar[:,:,None]).sum(1) for k in range(K)])  # (K,n,3)
views={'rfront':1.5,'r34a':1.0,'r34b':0.7,'r34c':0.7,'r34d':0.7,'rprofile':1.2}
obs={}; wts={}
for v in views:
    L=np.array(ref[v]['lm'])[use]; z=L[:,2]
    w=np.where([j in OVAL for j in use],0.5,1.0)*views[v]
    obs[v]=L[:,:2]; wts[v]=w
def solve_cam(X,p,w):
    # scaled orthographic: p ~ s*R[:2]@X + t  (image y down -> flip)
    q=p.copy(); q[:,1]=-q[:,1]
    W=w[:,None]; mx=(X*W).sum(0)/w.sum(); mq=(q*W).sum(0)/w.sum()
    A=np.linalg.lstsq((X-mx)*W,(q-mq)*W,rcond=None)[0].T   # 2x3
    U,S,Vt=np.linalg.svd(A,full_matrices=False); R2=U@Vt; s=S.mean()
    t=mq-s*R2@mx
    return s,R2,t
def proj(c,X):
    s,R2,t=c; q=s*(X@R2.T)+t; q[:,1]=-q[:,1]; return q
w=np.zeros(K); lam=float(sys.argv[1]) if len(sys.argv)>1 else 3.0
base_w={v:wts[v].copy() for v in views}
def normals_at(Xfull):
    a=Xfull[idx[:,0]];b=Xfull[idx[:,1]];c=Xfull[idx[:,2]]
    n=np.cross(b-a,c-a); return n/np.linalg.norm(n,axis=1,keepdims=True)
for it in range(14):
    X=L_of(Va)+np.tensordot(w,dL,1)
    cams={v:solve_cam(X,obs[v],wts[v]) for v in views}
    Nl=normals_at(Va+np.tensordot(w,D,1))
    for v in views:
        R2=cams[v][1]; R3=np.cross(R2[0],R2[1])
        facing=Nl@R3
        wts[v]=base_w[v]*np.clip((facing-0.15)/0.25,0,1)
    cams={v:solve_cam(X,obs[v],wts[v]) for v in views}
    # linear system in w
    rows=[];rhs=[]
    for v in views:
        s,R2,t=cams[v]; ww=np.sqrt(wts[v])[:,None]
        base=proj(cams[v],X-np.tensordot(w,dL,1))          # projection of X0 part
        J=np.stack([s*(dL[k]@R2.T)*np.array([1,-1]) for k in range(K)],-1)  # (n,2,K)
        rows.append((J*ww[:,:,None]).reshape(-1,K)); rhs.append(((obs[v]-base)*ww).reshape(-1))
    A=np.vstack(rows+[np.sqrt(lam)*np.eye(K)*np.median(np.abs(np.vstack(rows)).max(0))]); b=np.concatenate(rhs+[np.zeros(K)])
    w=lsq_linear(A,b,bounds=(0,1)).x
    err={v:np.sqrt((np.linalg.norm(proj(cams[v],L_of(Va)+np.tensordot(w,dL,1))-obs[v],axis=1)**2*(wts[v]>0)).sum()/(wts[v]>0).sum())/cams[v][0] for v in views}
print('rms err (MH units, dm):',{k:round(float(e),4) for k,e in err.items()})
top=np.argsort(-w)[:30]; print([(vars_[k][0],round(float(w[k]),2)) for k in top if w[k]>0.02])
np.save('out/fit_w.npy',w); json.dump([n for n,_ in vars_],open('out/fit_vars.json','w'))
json.dump({v:[float(cams[v][0]),np.array(cams[v][1]).tolist(),np.array(cams[v][2]).tolist()] for v in views},open('out/fit_cams.json','w'))
Xf=Va+np.tensordot(w,D,1); np.save('out/fit_V.npy',Xf)
# AI Studio sync refresh 2026-12-22
