# Blossom All Fours on 6.3-Astra

## Stage 1 — Unloaded body geometry (complete)

The supine mattress intersection used to be part of every pose. The body SDF now supports a contact-free surface. Before skinning, All Fours projects the mattress band onto that surface and caches the result. The original On Back samples and mesh connectivity are retained. Pelvic settings invalidate the projection. Beta Lab → Astra → All Fours · release mattress pressure defaults on and can restore the old behavior.

The reclining spine remains the bind frame. The switch releases pressure only. It leaves articulation, landmark placement, corrective weights, contact shading and the known back object alone. Check the result on Android before proceeding.

Debug APK built and verified. BlossomAllFoursTest and BlossomAstraTest passed (11 tests), including posterior depth, repeatable toggling and exact On Back mesh restoration. Device review pending.

## Stage 2 — Pelvic pitch and spinal articulation (complete)

Beta Lab → Astra → All Fours · pelvis and spine defaults on, independently of Stage 1. The pelvis pitches 18° about the active hip axis. A cubic curve joins it to the stationary rib cage. The renderer applies cached cross-section transforms after limb IK and breathing. Pelvic attachments, labels and touch targets share the rigid frame. On Back bypasses articulation.

Debug APK built and verified. All 13 All Fours and Astra tests passed. The vertex shader compiled on Mesa OpenGL ES 2.0.

The support check uses the projected mid-trunk relative to wrists and knees. It is a geometric approximation of balance. Device review remains pending. Hip-flexion contours and landmark placement remain for Stages 3 and 4. The known back object is unchanged.

## Stage 3 — Gluteal and upper-thigh geometry (complete)

Beta Lab → Astra → All Fours · hip contours defaults on. In the posterior band, the leg solver fades out the v65/v66 mattress-limited offsets. A bilateral correction driven by femur flexion and spread restores projection and blends into the upper thighs. Like the other Astra contours, it updates the uploaded geometry and local normals while preserving the source for subsequent poses. Stage 1 and Stage 2 remain independent.

Debug APK built and verified. All 14 focused tests passed. Numerical comparisons at narrow, neutral and wide spread found no triangle reversals relative to the disabled pose. Device review pending. Stage 8 should investigate a pre-existing change in foot vertices on returning to On Back with the full thigh rig. It also occurs with Stage 3 disabled. The known back object remains untouched.

## Remaining stages

Resume only on request, one stage per session.

4. Pelvic anatomical alignment
5. Mesh continuity and deformation
6. Pose-specific rendering
7. General posture
8. Integration and regression testing
