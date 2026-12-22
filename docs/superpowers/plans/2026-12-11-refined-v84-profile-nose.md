# Refined v84 Profile and Nose Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the Refined v84 head a real nasion, a projecting nose with fuller alae, and a mouth area set back behind the nose.

**Architecture:** SDF edits in `BlossomCraniofacialV84Builder.evalHeadLocalSdfUnshifted` (nose layer, philtrum fill, lip arch) and, if the alae move, the v84 nostril/alar shading in `VulvaGlRenderer.kt` gated by `uHeadOriginal`.

**Tech Stack:** Kotlin, JUnit 4, GLES2 shader strings.

**Spec:** docs/superpowers/specs/2026-12-11-refined-v84-profile-nose-design.md

## Global Constraints
- Original v84, v83, Legacy and MakeHuman heads unchanged.
- Young adult proportions; no stylization of proportions.
- All existing tests in BlossomV84CraniofacialGeometryTest, BlossomHeadV84OriginalTest, BlossomHeadVariantTest stay green.

## Review Focus
- Mouth open / jaw open: lips moved back must not expose teeth through the upper lip.
- Blink and eyelid margins near the new nasion must stay clean (medial canthus).
- Head turn: nose silhouette must stay a single smooth surface (no SDF tear at the nasion carve).
- Original v84 shading must be identical (uHeadOriginal gate).
- Mesh projection: new concavity must not fold the subdivided cage (manifold test).

---

### Task 1: Profile landmarks and nose sculpt

**Files:**
- Modify: `app/src/main/java/com/example/ui/components/BlossomCraniofacialV84Builder.kt` (nose layer, philtrum fill, lips)
- Modify: `app/src/main/java/com/example/ui/components/VulvaGlRenderer.kt` (v84 nostril/alar shading, refined only)
- Test: `app/src/test/java/com/example/BlossomV84CraniofacialGeometryTest.kt`

**Interfaces:**
- Consumes: `BlossomCraniofacialV84Builder.evalHeadLocalSdf(lx, ly, lz)`
- Produces: nothing new

- [ ] **Step 1: Write the failing test** `refinedProfileHasNasionProjectingNoseAndSetBackMouth`: midline front z found by marching `evalHeadLocalSdf` at x=0.002; asserts the spec's targets (nasion dip >= 0.016 with nasion in ly 0.06..0.16, nasofacial >= 30 deg, tip - upper lip >= 0.10, upper lip behind E-line >= 0.024, alar half-width at ly -0.23 >= 0.126).
- [ ] **Step 2: Run it** — `gradle :app:testDebugUnitTest --tests '*V84CraniofacialGeometryTest*'` (harness locally). Expected: FAIL on nasion dip 0.000.
- [ ] **Step 3: Sculpt** the nasion carve, slimmer upper dorsum, tip/columella, wider alae and nostrils, reduced philtrum fill and lip arch; move v84 nostril/alar shading for the refined head.
- [ ] **Step 4: Run the V84, Original and HeadVariant tests.** Expected: all PASS.
- [ ] **Step 5: Render** front, 3/4 and profile before/after; check the owner's markup points.
- [ ] **Step 6: Commit and push**; CI green.
<!-- AI Studio sync refresh 2026-12-22 -->
