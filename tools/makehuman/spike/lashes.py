# usage: lashes.py <V.npy> <tag> -> out/lashes_<tag>.obj ; also writes out/lash_tex.png once
import sys; sys.path.insert(0,'scripts')
from mhload import *; from subdiv import vertex_normals, write_obj_n
from PIL import Image
V,VT,F,FT,G=load_obj(); Vd=np.load(sys.argv[1]); tag=sys.argv[2]
outV=[];outUV=[];outF=[]
for side in 'lr':
    eye=np.array([F[i] for i,g in enumerate(G) if g==f'helper-{side}-eye']); ec=Vd[np.unique(eye)].mean(0)
    for k,(ln,strength) in enumerate([('2',1.0),('1',0.55)]):
        fi=[i for i,g in enumerate(G) if g==f'helper-{side}-eyelashes-{ln}']
        vs=np.unique(np.concatenate([F[i] for i in fi])); P=Vd[vs]-ec
        ang=np.arctan2(P[:,1],P[:,0]); r=np.linalg.norm(P,axis=1)
        a0,a1=ang.min(),ang.max(); u=(ang-a0)/(a1-a0+1e-9)
        rmin,rmax=r.min(),r.max(); v=(r-rmin)/(rmax-rmin+1e-9)
        if ln=='1':   # lower lashes: pull the outer edge in so they stay short
            Pn=P/np.maximum(r[:,None],1e-9); P=Pn*(rmin+(r-rmin)*0.45)[:,None]; Vd=Vd.copy(); Vd[vs]=P+ec
        base=len(outV); m={x:j for j,x in enumerate(vs)}
        outV+=list(Vd[vs]); outUV+=list(np.stack([u*0.5+0.5*(k),v],1))
        outF+=[[base+m[x] for x in F[i]] for i in fi]
outV=np.array(outV); UV=np.array(outUV)
write_obj_n(f'out/lashes_{tag}.obj',outV,UV,outF,outF,vertex_normals(outV,outF))
T=1024; img=np.zeros((T,T,4),np.uint8); img[...,:3]=(28,20,18)
rng=np.random.default_rng(3); A=np.zeros((T,T),float)
yy=np.arange(T)/T
for half,dens,ln in [(0,170,0.62),(1,110,0.7)]:
    for s in range(dens):
        u0=half*0.5+0.5*rng.uniform(0.03,0.97); L=ln*rng.uniform(0.55,1.0); lean=rng.normal(0,0.012)
        for j,y in enumerate(yy):
            if y>L: break
            x=int((u0+lean*y/L)*T); w=1.1*(1-0.6*y/L)
            x0=max(0,int(x-w)); x1=min(T,int(x+w)+1); A[T-1-j,x0:x1]=np.maximum(A[T-1-j,x0:x1],0.95*(1-0.5*y/L))
img[...,3]=(A*255).astype(np.uint8); Image.fromarray(img).save('out/lash_tex.png'); print('lashes',len(outV))
# AI Studio sync refresh 2026-12-22
