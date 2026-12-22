import sys, json, numpy as np
import mediapipe as mp
from mediapipe.tasks.python import vision, BaseOptions
from PIL import Image
opts = vision.FaceLandmarkerOptions(base_options=BaseOptions(model_asset_path='models/face_landmarker.task'),
                                    num_faces=1, output_facial_transformation_matrixes=True)
det = vision.FaceLandmarker.create_from_options(opts)
import os as _os; R=_os.environ.get('MH_REFS','refs').rstrip('/')+'/'
out={}
for name in ['rfront','r34a','r34b','r34c','r34d','rprofile']:
    im=np.asarray(Image.open(R+name+'.png').convert('RGB'))
    h,w=im.shape[:2]
    res=det.detect(mp.Image(image_format=mp.ImageFormat.SRGB, data=np.ascontiguousarray(im)))
    if not res.face_landmarks:
        print(name, 'no face'); continue
    L=np.array([[p.x*w,p.y*h,p.z*w] for p in res.face_landmarks[0]])
    out[name]={'size':[w,h],'lm':L.tolist(),'M':np.array(res.facial_transformation_matrixes[0]).tolist()}
    print(name, w,h, len(L), 'nose tip', L[1][:2].round(1), 'eyes', L[468][:2].round(1) if len(L)>468 else '')
json.dump(out,open('out/ref_lm.json','w'))
# AI Studio sync refresh 2026-12-22
