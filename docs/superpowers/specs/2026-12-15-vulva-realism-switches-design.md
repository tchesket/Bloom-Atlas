# Vulva realism switches, resistance and a closed vaginal opening — design

Approved in chat on 2026-12-15 ("Yeah go").

## Intent

The experimental vulva is one Beta Lab switch, hidden in the Vulva tab that only shows with "extra beta options".
The user wants to try each change on its own and keep the ones they like. With it on, she spreads too far, the
vaginal opening gapes into a hole when spread (the vagina is a potential space, not a hole), and pulling up and to the
side draws a line by the hood. Pulling up or down should resist more than pulling sideways, as in real life.

## Goals

- Ten separate switches, all off by default, under a "Vulva realism" heading in the always-visible Beta Lab list
  (also at the top of the Vulva tab when extra options are on). The single "Experimental vulva" switch goes.
  "All off" turns all ten off.
  1. Hooded clitoris: smaller, rounder glans set deeper; rounded hood cowl over it that stays bunched above it.
  2. Lifelike tissue: pigmented inner-labia edges, satin outer faces, small urethral papilla with a slit, fuller rim.
  3. Spread keeps anatomy: outer labia bunch instead of flattening, inner labia stand up, deeper groove between.
  4. Follow-through and swelling: springy release with a little overshoot; labia swell with arousal.
  5. Press together: labia can be pushed together past closed.
  6. Pull under the finger: local pull in any direction.
  7. Smoother inner labia: the cliff fix (sloped inner faces, wandering vestibule wall).
  8. Ruffled edges and frenulum folds.
  9. Vaginal opening detail: uneven rim tags, folds just inside, hollow above the fourchette, moisture.
  10. Closed vaginal opening (new): spreading exposes the vestibule but the opening stays a closed slit.
- Pull resistance follows the Elasticity setting and stiffens steadily. Sideways it adds only a little local
  stretch on top of the spread; up/down reaches about a third of sideways and is stiffer to drag.
- No allowed pull ever folds the skin over itself (the line in the user's screenshot).
- Closed opening: at full spread the opening is at most about 40% wider than at rest, with no deep dark hole.

## Non-goals and anti-goals

- No change with every switch off: shipped meshes and behaviour stay identical.
- Not a hole: the closed opening must not darken or deepen into a cavity when spread.
- No switch combination may break the anatomy (hood through glans, crossing labia, folded skin).

## Approaches

- **One `VulvaRealism` value holding the ten switches (picked).** One field on the deformation state and the session,
  one equality check for rebuilds, `VulvaRealism.ALL` for tests and renders.
- Ten loose Boolean fields: same behaviour, ten times the plumbing and dirty-check sites.
- A bitmask int: least code, opaque to read and easy to get wrong.

## Calls made (builder may tune within them)

- Each existing experimental branch goes to the switch whose pass added it (traced with `git blame`). Hood shape
  pieces from the spread pass (hood apex travel, hood fill over the glans) go with Hooded clitoris, because they are
  fitted to that glans. Mixed lines split by term (e.g. outer-labia keep: spread term → 3, pressed term → 5).
- The shader's experimental uniform is declared but unused by the shader body; it follows Lifelike tissue.
- Pull reach (model units, before elasticity scaling): outward 0.05, inward 0.015, up/down 0.017; reach scales with
  Elasticity (stiffer → shorter). Finger gain: sideways 0.5, up/down 0.35 of the old gain. Gain falls as
  (1 − reach fraction)^(1 + 0.8 × normalised resistance).
- Closed opening: the opening's width, depth, rim and inner folds follow 0.12 × the spread-driven opening.
- If Press is off, release overshoot may not dip below closed.
- "Build on push to claude" already exists (Bloom-Atlas-claude-APK); no workflow change.
<!-- AI Studio sync refresh 2026-12-22 -->
