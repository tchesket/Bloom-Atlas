# Refined v84 head: profile and nose pass — design

**Approved in chat by the owner (2026-12-11):** "Yes, start with the profile and nose".

## Intent
Device check of the Refined v84 head (owner's markup + an outside critique): she reads as a "horse".
Measurement shows the face is not long; the read comes from the profile. Fix that first, alone, so the
change can be judged on its own (one region per pass: profile/nose, then eyes/lids, then
cheeks/chin/jaw, then skin).

## Measured problems (head-local units, 1 mm ~= 0.0082)
- No nasion: the midline rises in one line from the brow to the nose tip (dip depth 0.000).
- Nose barely leaves the face line: nasofacial angle 23 deg (adult women ~30-40 deg).
- Muzzle: tip only 0.074 (9 mm) ahead of the upper lip (12-16 mm typical); upper lip 0.014
  (1.7 mm) behind the nose-tip-to-chin line (~4 mm typical).
- Pinched nostril wings: alar base half-width 0.118 (29 mm wide; intercanthal is 33 mm).
- Pale highlight above the upper lip (convex philtrum fill catching the light).

## Goals
- A soft nasion between the eyes, a slimmer upper bridge widening toward the tip, a tip that projects
  as its own shape, fuller and wider alar wings, and a mouth area that sits back behind the nose.
- Young adult woman, not stylized proportions: no bigger eyes, no smaller chin in this pass.

## Non-goals
Eyes, cheeks, chin/jaw, skin materials, the Original v84 / v83 / MakeHuman heads (all unchanged).

## Approach
Edit only the Refined builder's SDF (`BlossomCraniofacialV84Builder`) and gate any shader shading moves
with `uHeadOriginal` so Original v84 renders as before. Pin the outcome with a profile landmark test.

## Targets (the test)
nasion dip >= 0.016 (2 mm) at eye-crease height; nasofacial angle >= 30 deg; tip >= 0.10 ahead of the
upper lip; upper lip >= 0.024 behind the E-line; alar base half-width >= 0.126; existing profile test
still passes (tip 0.880..0.940, lips/chin hierarchy).
<!-- AI Studio sync refresh 2026-12-22 -->
