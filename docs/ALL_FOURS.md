# All Fours on claude

- Replaced the rear silhouette clamp and normal offsets with a continuous pose-space deformation. Body and patch share the field. The shader transforms normals using its derivatives. The rigid canal, mounts, touch targets and Exam/Macro views follow the same frame.
- Beta Lab → Astra → All Fours · release mattress pressure restores the unloaded rest surface before skinning and skips the table-specific gluteal refill. On Back retains the original contact shape and refill.
- Check on Android from behind and below, including narrow and asymmetric leg positions, then switch back. Further posture and lighting work is deferred.

## Hip silhouette follow-up

The previous depth adjustment flattened the hip into the back of the thigh. The revised field redistributes width and depth separately and brings the inner thigh toward the midline. The knee solver starts wider while retaining table contact. Checked rear, oblique and side depth views, four stances, shader linkage and a new profile regression. Recheck the upper inner crease under both lights on Android. Device performance remains unverified.

## Pelvis and inner thigh join

Raised and advanced the All Fours center and its mount together. Reduced travel on the projecting hip surface in two steps to preserve shading normals. The inward pull now ends higher on the thigh than the depth adjustment. On Back is unchanged.

Added regression samples at three heights and below the hip. At seven horizontal sections in the default stance, mean depth from the skin 0.12 units off center to the neighboring crest fell from 0.47 to 0.13 model units. Checked CPU/shader agreement and triangle orientation in default, wide, narrow and asymmetric poses. Narrow legs still create a deeper lower crease. Check low rear and oblique views under both lights on Android before further pose or lighting work.

## All Fours contour correction

The earlier mean inset missed a narrow ridge. Split the central pitch into three shears to release the lower back, roll the inner thigh using its depth before translation, and blend both meshes through one arc. Peak projection now falls on the broad hip. Shared shading normals soften the transition across the different mesh densities. On Back bypasses the correction.

Replaced fixed join probes with posed profiles across five heights, the thigh and the lower back. Checked low, level and high projections, four leg settings, CPU/GPU agreement, triangle orientation and GLES shader linkage. The narrow stance still has the steepest transition. Device appearance and frame time remain unverified.

## 6.3-Astra controls

- Drag either arm vertically to adjust both shoulders. Release to hold the height. In Quick Poses, tap Extended arms or Rest on forearms again to return to the middle position.
- Drag each knee sideways to adjust its position independently. Kneeling travel is 20% wider than before.
- All Fours starts and resets with toes tucked. Drag either foot toward its knee to tuck both feet, or away to release them. Use a side view if the knee and ankle overlap. The Tuck toes button also switches stance.
- Tucking keeps the knees down, raises the heels and adds a small hip lift. Lateral knee travel is 50% wider than the original range.

Check the hip contours under both lighting presets and test arm and foot drags from both sides on a device. The focused JVM tests cover geometry and gesture calculations.

## Muse branch: front-thigh release cliff

Measured on the pose-space field itself (`AllFoursPelvis.surface`, sampled over
ax 0.05..1.40, depth -0.6..1.2, height -1.6..1.2): the worst stretch sat in the
lower hip/inner-thigh join, with max singular value 10.2 and
|d(rear depth)/d(ax)| up to 8.5 near ax 0.65, depth -0.15, height -0.85. Rear
depth fell about 1.6 units between ax 0.5 and 0.8 while the medial roll
compressed lateral motion, so skin crossing that band was stretched into the
steep crease, worst in a narrow stance. The cause was stacking: all three
front-thigh releases (the two shear releases and the advance gate) transitioned
in the same narrow lateral band, ax 0.30..0.85, so their slopes added.

Widened those three ramps in both `AllFoursPelvis` and the shader's
`alignPelvis`, keeping their centers, the full release on the front thigh, and
exactly zero at the midline, so the canal mount, patch seam, and On Back are
unchanged. After: max singular value 7.1, max |d(rear depth)/d(ax)| 4.8, and
the largest rear-depth step per 0.05 of ax across the join slices fell from
0.43 to 0.24. A regression test (`hipInnerThighJoinHasNoDepthCliff`) bounds
that step. Device appearance is unverified: check low rear and oblique views
in narrow, default, wide, and asymmetric stances under both lights, confirm
the front thigh still reads round (not flattened or pushed back), then switch
back to On Back.

## Muse branch: upper butt shelf

The front-thigh release widening above does not move the upper butt at all
(measured on the posed body+patch mesh: max displacement 0.000001 above
height 0.8, 0.01 on the cheek), so it cannot be the fix for a messed-up ass
seen from behind. Rendering the actual posed mesh through the CPU field
showed the visible defect is higher: the sacral/cheek volume bells raised two
silhouette humps 0.09 units above the sacral center with the cheek crest at
1.90 depth, and the shader guide-normal faded out across height 1.02..1.37 /
lateral 0.78..1.20, right where screenshots show the transverse crease.
Lowered and widened the three volume bells in `AllFoursPelvis` and the
shader's `alignPelvis` (hump 0.09 -> 0.06, crest 1.90 -> 1.87 on the same
mesh; cheek edge-normal p95 9.4 -> 8.0 degrees with the guide fade widened to
height 0.85..1.65 / lateral 0.70..1.45). A regression assertion bounds the
hump and crest. This is a softening, not a proven cure: the sharpest measured
band (height 1.2..1.4, medial) is already in the source SDF mesh before the
field, and device appearance is unverified. Check rear close-up and oblique
under both lights; if the transverse crease is still there, the next step is
the source body SDF/contour smoothing, not more field bells.

## Muse branch: side-by-side APK

`gradle :app:assembleMuse` (CI runs it automatically on `muse/*` branches and
uploads a `Bloom-Atlas-muse-APK` artifact) builds the same debug-signed code as
**Bloom Atlas (Muse)**, package `com.aistudio.bloomatlas.vrmqtx.muse`,
version name suffixed `-muse`. The different package means it installs
alongside the main/claude/Astra builds instead of replacing them, with its own
separate app data, so versions can be compared side by side on one phone.

This is an opt-in `muse` build type in `app/build.gradle.kts`, not a change to
`defaultConfig`, `debug`, or `release`. Merging a muse branch into main
therefore does not rename main's APK: main keeps building `assembleDebug` with
the original package and "Bloom Atlas" label, and the muse variant merely
remains available if explicitly requested. There is no `google-services.json`
in the repo, so nothing else needs registering; if one is added later, the
`.muse` package would need its own entry in it for Firebase features to work
in the muse build.
