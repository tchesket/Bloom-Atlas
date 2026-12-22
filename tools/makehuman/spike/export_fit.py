import sys; sys.path.insert(0,'scripts')
from fitlib import *; from subdiv import *
V,VT,F,FT,G=load_obj(); Vf=np.load(sys.argv[1]) if len(sys.argv)>1 else adult_female(V)
tag=sys.argv[2] if len(sys.argv)>2 else 'fit'
hf=head_faces(adult_female(V),F,G)
used=np.unique(np.concatenate([F[i] for i in hf])); rm=-np.ones(len(V),int); rm[used]=np.arange(len(used))
HV=Vf[used]; HF=[rm[F[i]].tolist() for i in hf]; HFT=[FT[i] for i in hf]
SV,SF,SUV,SFT=catmull_clark(HV,HF,VT,HFT)
SV,SF,SUV2,SFT2=catmull_clark(SV,SF,SUV,SFT)   # level 2
write_obj_n(f'out/head_{tag}.obj',SV,SUV2,SF,SFT2,vertex_normals(SV,SF))
P,PVT,PF,PFT=fit_mhclo(Vf,MH+'eyes/high-poly/high-poly.mhclo')
write_obj_n(f'out/eyes_{tag}.obj',P,PVT,PF,PFT,vertex_normals(P,PF))
np.save(f'out/head_{tag}_verts.npy',SV)
print(tag,'head verts',len(SV),'quads',len(SF))
# AI Studio sync refresh 2026-12-22
