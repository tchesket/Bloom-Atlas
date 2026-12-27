import sys, json, numpy as np
import mediapipe as mp
from mediapipe.tasks.python import vision, BaseOptions
from PIL import Image
det = vision.FaceLandmarker.create_from_options(vision.FaceLandmarkerOptions(
    base_options=BaseOptions(model_asset_path='models/face_landmarker.task'), num_faces=1))
out={}
for p in sys.argv[2:]:
    im=np.asarray(Image.open(p).convert('RGB')); h,w=im.shape[:2]
    res=det.detect(mp.Image(image_format=mp.ImageFormat.SRGB, data=np.ascontiguousarray(im)))
    if not res.face_landmarks: print(p,'no face'); continue
    out[p]=[[q.x*w,q.y*h,q.z*w] for q in res.face_landmarks[0]]; print(p,'ok')
json.dump(out,open(sys.argv[1],'w'))
# AI Studio sync refresh 2026-12-22
