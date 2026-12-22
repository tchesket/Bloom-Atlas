import numpy as np, re, os
import os as _os
MH=_os.environ.get('MH_DATA','makehuman/data').rstrip('/')+'/'
def load_obj(path=MH+'3dobjs/base.obj'):
    V=[];VT=[];F=[];FT=[];G=[];g=None
    for line in open(path):
        if line.startswith('v '): V.append([float(x) for x in line.split()[1:4]])
        elif line.startswith('vt '): VT.append([float(x) for x in line.split()[1:3]])
        elif line.startswith('g '): g=line.split()[1]
        elif line.startswith('f '):
            idx=[t.split('/') for t in line.split()[1:]]
            F.append([int(t[0])-1 for t in idx]); FT.append([int(t[1])-1 if len(t)>1 and t[1] else -1 for t in idx]); G.append(g)
    return np.array(V),np.array(VT),F,FT,G
def load_target(path):
    idx=[];d=[]
    for line in open(path):
        if line.startswith('#') or not line.strip(): continue
        p=line.split(); idx.append(int(p[0])); d.append([float(x) for x in p[1:4]])
    return np.array(idx,dtype=int),np.array(d)
def apply(V,path,w=1.0):
    i,d=load_target(path); V=V.copy()
    if len(i): V[i]+=w*d
    return V
def adult_female(V):
    V=apply(V,MH+'targets/macrodetails/caucasian-female-young.target')
    V=apply(V,MH+'targets/macrodetails/universal-female-young-averagemuscle-averageweight.target')
    return V

def load_mhclo(path):
    sc={}; refs=[]; ws=[]; offs=[]; obj=None; inverts=False
    for line in open(path):
        p=line.split()
        if not p or p[0].startswith('#'): continue
        if p[0] in ('x_scale','y_scale','z_scale'): sc[p[0][0]]=(int(p[1]),int(p[2]),float(p[3]))
        elif p[0]=='obj_file': obj=p[1]
        elif p[0]=='verts': inverts=True; continue
        elif inverts and p[0][0].isdigit():
            if len(p)==1: refs.append([int(p[0])]*3); ws.append([1,0,0]); offs.append([0,0,0])
            else: refs.append([int(x) for x in p[0:3]]); ws.append([float(x) for x in p[3:6]]); offs.append([float(x) for x in p[6:9]])
        elif inverts: inverts=False
    return np.array(refs),np.array(ws),np.array(offs),sc,os.path.join(os.path.dirname(path),obj)
def fit_mhclo(V,path):
    refs,ws,offs,sc,obj=load_mhclo(path)
    s=np.array([abs(V[sc[a][0]][k]-V[sc[a][1]][k])/sc[a][2] for k,a in enumerate('xyz')])
    P=(V[refs]*ws[:,:,None]).sum(1)+offs*s
    PV,PVT,PF,PFT,PG=load_obj(obj)
    return P,PVT,PF,PFT
def head_faces(V,F,G,ymin=5.75):
    return [i for i,g in enumerate(G) if g=='body' and V[F[i]][:,1].min()>ymin]
def write_obj(path,V,VT,F,FT,N=None):
    with open(path,'w') as f:
        for v in V: f.write('v %.6f %.6f %.6f\n'%tuple(v))
        for t in VT: f.write('vt %.6f %.6f\n'%tuple(t))
        for a,b in zip(F,FT): f.write('f '+' '.join('%d/%d'%(i+1,j+1) for i,j in zip(a,b))+'\n')
# AI Studio sync refresh 2026-12-22
