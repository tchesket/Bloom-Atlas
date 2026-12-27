# Experimental vulva: press, local pull, richer inner labia and vestibule

**Why:** touching Blossom's vulva should feel like handling real, soft tissue rather than toggling between
"spread" and "not spread", and the inner labia and vestibule should look as detailed as the rest of her.
Owner's words: "pull the labia down at an angle", "local pull under the finger", "make it look and feel more
realistic".

**Scope:** everything sits behind the Beta Lab "Experimental vulva" switch. Switch off = today's vulva and
today's touch behaviour, unchanged.

## Goals
1. **Press together:** a labia drag can go about a quarter of the spread range past closed. The outer labia meet
   and bulge a little; the inner labia tuck away. Release springs back (with the step-4 follow-through).
2. **Local pull under the finger:** a drag on a labium moves the tissue under the finger in the drag's direction
   (any angle, e.g. down-and-out). The pull fades along the labium towards the top (by the clitoris) and the
   bottom (fourchette), which stay attached. Down stretches and thins; up bunches. Sideways drag still opens the
   vulva as today; the local pull adds the direction. Elasticity setting applies; release springs back.
3. **Inner labia detail:** irregular ruffled free edges with fine wrinkles, different on each side; a slightly
   thicker, curled rim; the small folds running from under the clitoris into each inner labium.
4. **Vestibule detail:** small irregular tissue tags around the vaginal opening; soft folds just inside it; the
   small hollow below it; a gradual pink-to-darker colour change out to the labia; moisture pooling near the
   opening.

## Non-goals / anti-goals
- No change with the switch off. No change to Blossom's own hand-spread poses.
- Nothing that looks worse in matched renders ships; each detail item is checked off vs on.
- No glitching at the extremes (labia crossing through each other, holes, spikes).

## Approaches
- Pull: **local under the finger** (chosen by owner) vs whole-side slide (simpler, reads like moving a flap).
- Implementation (builder's call): the vulva skin patch is a height field, so the pull warps where it is
  sampled (inverse warp); the labia/hood sheet moves its vertices directly with the same falloff, so the two stay
  in step. Pressing reuses the spread values with a negative floor.

## Left to the builder
Exact amounts, falloff widths, and detail shapes, tuned against renders.
<!-- AI Studio sync refresh 2026-12-22 -->
