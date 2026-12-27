# Pose by dragging — design

Approved in chat on 2026-12-26 ("Do it the way you think would be the best, but make it toggleable in the settings
menu, just in case I don't like it").

## Intent

The user liked clicking and dragging her legs around. On her back that still works; with the all-fours sliders in use,
and in the alpha's positions, a drag only moves both legs apart together and everything else is a slider. Posing should
be direct again: take hold of a part and move it.

## What it does

- A round **Pose** button in the viewport, above the orbit button. On, dots show on what can be moved: her knees and
  feet in every position, her hands and elbows on her back; with the free movement alpha also her lower back (on
  her back the dot is at the top of her breastbone) and her hands in the other positions, and the elbow of an arm that
  is free.
- Her arms on her back (added 2026-12-27, "Yeah I mean if you think it's a good idea"): a hand or elbow dragged takes
  the arm over from the ready-made pose it is in, from where it is. It lies on the bed and on her, never in them. An
  elbow is aimed with the hand held in place. The ready-made poses stay as they are; choosing one, Rest, Relax or
  Reset takes the arm back. Her own gestures leave a dragged arm alone, and out of Pose mode her hand stays put.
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
- `BackArm`: an arm on her back by the same angles as the alpha's free arms (`FreeArm`), solved with `BackBed` (the
  bed, sitting up too, and her body) and blended with the ready-made pose by its share, 0 to 1 in a fifth of a second.
  Let go, the share goes back to 0 in 0.7 s: in between her arm is turned joint by joint toward the ready-made pose,
  so it swings over the bed and around her, never through them.
- `PoseMode`: what is held, undo and mirror. `PoseModeOverlay`: the dots, the button and the bar.

## Non-goals

No change to her body's shape. No saved poses yet.
