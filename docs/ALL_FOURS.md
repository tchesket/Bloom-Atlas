# Blossom All Fours on 6.3-Astra

## Stage 1 — Unloaded body geometry (complete)

The supine mattress intersection used to be part of every pose. The body SDF now supports a contact-free surface. Before skinning, All Fours projects the mattress band onto that surface and caches the result. The original On Back samples and mesh connectivity are retained. Pelvic settings invalidate the projection. Beta Lab → Astra → All Fours · release mattress pressure defaults on and can restore the old behavior.

The reclining spine remains the bind frame. The switch releases pressure only. It leaves articulation, landmark placement, corrective weights, contact shading and the known back object alone. Check the result on Android before proceeding.

Debug APK built and verified. BlossomAllFoursTest and BlossomAstraTest passed (11 tests), including posterior depth, repeatable toggling and exact On Back mesh restoration. Device review pending.

## Remaining stages

Resume only on request, one stage per session.

2. Pelvic pitch and spinal articulation
3. Gluteal and upper-thigh geometry, including reclining assumptions in corrective weights
4. Pelvic anatomical alignment
5. Mesh continuity and deformation
6. Pose-specific rendering
7. General posture
8. Integration and regression testing
