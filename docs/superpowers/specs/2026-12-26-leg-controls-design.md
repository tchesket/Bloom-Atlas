# Leg controls and the free movement alpha — design

Approved in chat on 2026-12-26 ("yes, start on the settings switch and leg controls").

## Intent

The free pose works in parts but is buried at the end of the Beta Lab, has up to 17 sliders and is not good enough to
be a default. The user liked it best when it was only leg controls, and wants those for the positions the app already
has. Everything else becomes an alpha, off by default, that they can try when they want to.

## Goals

- **Leg controls**, in the Movements menu right under the On Back and All Fours buttons, always there: "Adjust legs",
  a Reset button and a few sliders. "Left" is the leg on the left of the screen in that position's opening view.
  - All Fours: Left leg, Right leg (bent to straight), Legs apart, Knee bend. These are the free pose's leg angles;
    touching one starts them, Reset goes back to the plain all-fours legs.
  - On Back: Left leg, Right leg (bent to straight), Legs apart, Knees out. These drive the leg settings the real
    On Back position already has, so her pelvis stays exactly where that position puts it. That position has no knee
    angle of its own (a leg bends at hip and knee together), so its fourth slider is the frog-leg fall of the knees.
- **The pelvis joint is on when the app starts**, so her corrected pelvis is what every position begins from. The Beta
  Lab switch stays for turning it off; using the all-fours sliders turns it back on, since they need it.
- **Settings > Alpha Lab > "Free movement (Alpha)"**, off by default. On, the Movements menu also shows more positions
  (kneeling up, standing, sitting, on her side) and the back and arm sliders. Off, they are gone and she is back in a
  plain position with at most her legs adjusted.
- The alpha has no "on her back" positions of its own: On Back is the real one (straight legs: both leg sliders).
- On her back the alpha's "Back and arms" sliders work too (added 2026-12-27, "when the alpha pose setting is turned on,
  and she's on her back, I don't get the back/arms/etc alpha controls available. I need those"): arch, lean and twist of
  her lower back, and for each arm Raise, Out, Elbow, Forearm and Palm. Her pelvis and legs stay exactly where On Back
  puts them; her spine bends up from her waist (`LyingBack`, `LyingBend`), her chest, arms and head go with it, and the
  bed holds her shoulders, elbows and hands. The close views of her face and chest follow her. All fours, alpha off and
  Reset straighten her again.
- The free pose controls leave the Beta Lab.

## Non-goals

- The alpha's own faults (standing disappears, sitting sinks into the floor, slow sliders lying down and sitting, the
  pelvis in positions off all fours) are the next round, after the user has tried this one.
- No change to her pelvis, hips or thighs. Existing pose buttons and dragging keep working.

## Approaches

- **Drive what each position already has (picked).** On Back keeps its own leg settings, All Fours uses the free pose's
  legs. Nothing about her body changes on her back; the cost is a different fourth slider there.
- One free pose for both positions: the same four sliders everywhere, but on her back it skips the pelvis correction,
  which is the fault the user reported.
- Leave the sliders in the Beta Lab and only hide the extras: least work, still hard to find.
