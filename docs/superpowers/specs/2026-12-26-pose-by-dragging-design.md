# Pose by dragging — design

Approved in chat on 2026-12-26 ("Do it the way you think would be the best, but make it toggleable in the settings
menu, just in case I don't like it").

## Intent

The user liked clicking and dragging her legs around. On her back that still works; with the all-fours sliders in use,
and in the alpha's positions, a drag only moves both legs apart together and everything else is a slider. Posing should
be direct again: take hold of a part and move it.

## What it does

- A round **Pose** button in the viewport, above the orbit button. On, dots show on what can be moved: her knees and
  feet in every position; with the free movement alpha also her hands and her lower back (off her back).
- A dot follows the finger. The joint angles that put it there are solved within the sliders' own limits, with the
  floor rules she is drawn with. Each leg moves by itself. Two fingers can hold two dots.
- In Pose mode nothing else on her reacts to touch: dragging anywhere else turns the camera, two fingers zoom and pan.
- A bar with **Undo**, **Mirror** (the limb moved last, onto the other side), **Reset** and **Done**.
- **Settings > "Pose by dragging"**, on by default. Off: no button, everything as before. The sliders stay either way.

## Approaches

- **Pose button with dots (picked).** Touching her already does other things, so posing needs its own mode; the dots
  show what can be held and are easy to hit.
- Dragging any part at any time: no extra tap, but it competes with every existing touch.
- Ready-made pose cards: quick but no control. Could be added next to this.

## How

- `FreeLegPose` keeps its shared outward and knee angles and gains half of each one's left/right difference, 0 by
  default, so every existing pose, slider and body shape rule is exactly as before. Her pelvis and buttocks still
  follow the shared (average) values.
- `PoseHandles`: where each dot is as drawn, which one a finger hits, and the solver (damped least squares on the dot's
  screen position, by differences of the same rig she is drawn with).
- `PoseMode`: what is held, undo and mirror. `PoseModeOverlay`: the dots, the button and the bar.

## Non-goals

No change to her body's shape. No dots for her hands on her back (those are the named arm poses). No saved poses yet.
