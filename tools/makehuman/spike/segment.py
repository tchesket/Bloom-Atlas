import numpy as np, mediapipe as mp
from mediapipe.tasks.python import vision, BaseOptions
from PIL import Image
seg=vision.ImageSegmenter.create_from_options(vision.ImageSegmenterOptions(
    base_options=BaseOptions(model_asset_path='models/selfie_multiclass.tflite'), output_category_mask=True, output_confidence_masks=True))
import os as _os; R=_os.environ.get('MH_REFS','refs').rstrip('/')+'/'
for v in ['rfront','r34a','r34b','r34c','r34d','rprofile']:
    im=np.ascontiguousarray(np.asarray(Image.open(R+v+'.png').convert('RGB')))
    r=seg.segment(mp.Image(image_format=mp.ImageFormat.SRGB,data=im))
    conf=[c.numpy_view()[:,:,0].copy() for c in r.confidence_masks]   # 0 bg,1 hair,2 body-skin,3 face-skin,4 clothes,5 other
    face=conf[3]; hair=conf[1]; body=conf[2]
    np.savez_compressed(f'out/seg_{v}.npz',face=face,hair=hair,body=body)
    vis=np.stack([hair,face,body],-1); Image.fromarray((vis*255).astype(np.uint8)).resize((280,350)).save(f'out/seg_{v}.png')
    print(v,face.shape,'face px',int((face>0.5).sum()),'hair px',int((hair>0.5).sum()))
# AI Studio sync refresh 2026-12-22
