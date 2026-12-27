# Experimental vulva: realism pass (design)

**Status:** approved by owner 2026-12-14 ("Yeah go").

## Intent
An exploratory pass to see how much more realistic Blossom's vulva can look and move. It needs to hold up in close-ups the way the Refined face now does, without breaking any existing interaction (touch spread, hood retraction, Clit Rub, butt plug, the peak sequence).

## Findings on main (2026-12-14)
- The glans is a smooth pink bead sitting in front of and above the hood instead of tucked under it. A tiny white spike sits at the top of the cleft.
- The inner labia have a glassy, uniform sheen and a single colour; there is no darker free edge or lighter base.
- The urethral opening is a round navel-like dimple. The vaginal opening is a dark blur.
- When spread, everything becomes one smooth pink sheet: the outer labia don't roll outward and the inner labia don't unfold.
- Motion: one spread value per side on a spring. There is no follow-through, no volume kept under stretch, no arousal swelling or colour change except the glans, and no local dent under fingertips except in Clit Rub.

## Goals (in order)
1. **Clitoris and hood:** the glans sits under a real hood fold, mostly covered at rest, with only its tip showing; the hood slides back to reveal it as it retracts. Remove the spike.
2. **Materials:** inner labia darker and thinner at the free edge, fuller and lighter at the base; moist but not glassy; a slit-like urethral opening; a soft-rimmed vaginal opening.
3. **Spreading:** the outer labia roll outward and the inner labia unfold; the tissue keeps its volume rather than stretching into a sheet.
4. **Physics/behaviour:** a little jiggle and follow-through on release, local dents under fingertips where touch positions exist, and arousal swelling and darkening of the labia.

## Non-goals
- No change to the current vulva when the switch is off. It must stay bit-for-bit the same.
- No new mesh topology or asset files; work inside the existing procedural patch, arch and glans meshes.

## Anti-goals
- A version that looks better in still renders but breaks touch, Clit Rub, the plug, or the peak sequence.
- Shading that looks painted on rather than coming from form.

## Approach (owner-approved)
- A new Beta Lab switch, **Experimental vulva**, off by default, so the owner can flip between the current and new versions on the phone.
- Steps 1–4 above, each judged on matched before-and-after renders (rest and spread; above, front, 3/4 and side light). Any step that looks worse is dropped.
- New shading goes in a new fragment-shader part (parts 1B and 3B are nearly full).

## Left to the builder
Exact constants, which existing masks to reuse, and how the switch reaches the shader.
<!-- AI Studio sync refresh 2026-12-22 -->
