package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.PelvisJoint
import com.example.ui.components.AllFoursPelvis
import com.example.ui.components.VulvaGlTextureView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the round-11 skin fixes in the fragment shader: hair kept off a hand laid over the mons, follicles and
 * body grain that no longer run in rows down the sides of the hips, the strand-based pubic hair, and the navel.
 */
class BlossomSkinDetailShaderTest {
    private val fs = VulvaGlTextureView.FRAGMENT_SHADER

    @Test
    fun pubicHairFollowsUnposedBodyPositionSoAHandOverTheMonsStaysBare() {
        assertTrue(
            "body-mesh pubic hair must be gated by the vertex's bind position",
            fs.contains("float pelvicBindOnly = isBodyMeshBind ? 1.0 - smoothstep(1.2, 1.5, abs(bindPos.x)) : 1.0;"),
        )
        assertTrue(
            "the hair mask must use that gate",
            fs.contains("float anteriorMask = uAllowPubicHair * pelvicZBand * pelvicBindOnly *"),
        )
    }

    @Test
    fun pubicHairIsDrawnAsStrandsNotNoiseBlotches() {
        assertTrue("strands are drawn in layers", fs.contains("for (int lyr = 0; lyr < 3; lyr++)"))
        assertTrue("strands fade out before they alias", fs.contains("float strandRes = 1.0 - smoothstep(0.0035, 0.009, pixelSpan);"))
        assertFalse("the old mirrored noise coordinates (seam at the midline) are gone", fs.contains("vRestPos.y * 28.0 + ax * 18.0"))
    }

    @Test
    fun hipSkinDetailDoesNotRunInRows() {
        assertTrue("follicles are laid on the side plane where the skin faces sideways", fs.contains("(pl == 0 ? skinPos.xy : skinPos.zy) * 66.0"))
        assertTrue("body grain uses rotated lattices", fs.contains("float bC = bodyGrain(bP);"))
        assertFalse("the axis-aligned body grain is gone", fs.contains("vnoise3(bP * 165.0)"))
    }

    @Test
    fun vulvaSkinMeetsTheBodyWithoutALighterPatchOnAllFours() {
        // On all fours the vulva's skin and the body round it shaded as two different skins, so a lighter, pinker
        // rectangle stood out round the vulva and anus. The pelvic zone fades out inside the patch's edge there, and
        // the patch's own skin takes the body's skin shading.
        assertTrue(fs.contains("pelvicSkinZone *= 1.0 - smoothstep(0.62, 0.86, length(patchE));"))
        assertTrue(fs.contains("isBodyMeshBind ? 0.0 : uMeshSurfaceFlags.z * (1.0 - uIsGlansMesh));"))
    }

    @Test
    fun allFoursDrawsASoftFoldUnderEachButtock() {
        // On all fours the back of each thigh ran straight up into the buttock, so the rear read as two columns. A soft
        // fold is drawn on the posed surface from beside the labia out across the back of each thigh, shading only.
        assertTrue(fs.contains("float fD = vWorldPos.z - (0.0747 - 0.0912 * fAx - 0.2446 * fAx * fAx);"))
        assertTrue(fs.contains("dynamicLandmarkAo *= 1.0 - fold * 0.32 * dynCreaseStr;"))
    }

    @Test
    fun solesAnklesAndKneesHaveTheirLandmarks() {
        // On all fours the soles face back and the knees take her weight; both read as smooth balloons without the
        // crease where the tucked toes bend, the ball of the foot, the arch, the hollows beside the Achilles tendon and
        // the knee's joint line. Drawn in the bind frame so they stay on the skin.
        assertTrue(fs.contains("float mtpD = bY - (-5.245 + 0.474 * (bAx - 1.70));"))
        assertTrue(fs.contains("dynamicLandmarkAo *= 1.0 - achHollow * 0.28 * dynCreaseStr;"))
        assertTrue(fs.contains("dynamicLandmarkAo *= 1.0 - jointLine * 0.16 * dynCreaseStr;"))
    }

    @Test
    fun allFoursBackAndButtocksKeepTheirSkinGrainAndDimples() {
        // On all fours the usual rear views sit further away than the fine skin grain reached, so her back and buttocks
        // read as airbrushed: the grain reaches further on that skin there. The two dimples low on her back show too.
        assertTrue(fs.contains("float grainEnd = mix(5.4, 8.4, grainFar);"))
        assertTrue(fs.contains("dynamicLandmarkAo *= 1.0 - venus * 0.18 * dynCreaseStr;"))
    }

    @Test
    fun cleftShadowStopsWhereTheCheeksMeet() {
        // The cleft's shader shadow ran on up her lower back as a wide deep line. It stops where the cheeks meet and
        // stays narrow (the baked shadow is checked in BlossomAllFoursSkinShadeTest).
        assertTrue(fs.contains("float gluteCleftAo = smoothstep(-1.62, -1.08, vRestPos.y) * (1.0 - smoothstep(-0.90, -0.70, vRestPos.y)) *"))
        assertTrue(fs.contains("(1.0 - smoothstep(0.06, 0.34, ax)) * smoothstep(0.18, -0.24, vRestPos.z) *"))
        assertFalse(fs.contains("(1.0 - smoothstep(-0.76, -0.46, vRestPos.y))"))
    }

    @Test
    fun onHerBackTheAllFoursPelvisIsKeptOverHerPelvisAndTippedBackDown() {
        val vs = VulvaGlTextureView.VERTEX_SHADER
        // The share of the all-fours move kept on her back, the same windows as AllFoursPelvis.onBackKeep.
        assertTrue(vs.contains("return afProduct(one - afWindow(X, 0.50, 1.10), one - afWindow(Y, 0.55, 1.15),"))
        assertTrue(vs.contains("afWindow(Y, -2.3, -1.6), afWindow(Z, -1.20, -0.70));"))
        assertEquals(0.50f, AllFoursPelvis.KEEP_X_FULL)
        assertEquals(1.10f, AllFoursPelvis.KEEP_X_NONE)
        assertEquals(0.55f, AllFoursPelvis.KEEP_HEAD_FULL)
        assertEquals(1.15f, AllFoursPelvis.KEEP_HEAD_NONE)
        assertEquals(-2.3f, AllFoursPelvis.KEEP_FEET_NONE)
        assertEquals(-1.6f, AllFoursPelvis.KEEP_FEET_FULL)
        assertEquals(-1.20f, AllFoursPelvis.KEEP_TABLE_NONE)
        assertEquals(-0.70f, AllFoursPelvis.KEEP_TABLE_FULL)
        // The skin takes the pelvis alone; the arch comes out about the hips, skin and canal alike.
        assertTrue(vs.contains("if (uAfTurnLight > 0.5 && uAfWarp.w < 1.5) placePelvisOnBack(pos, nrm);"))
        assertTrue(vs.contains("uniform vec4 uAfBack;"))
        assertTrue(vs.contains("p.yz = uAfBack.yz + back*(p.yz - uAfBack.yz);"))
        assertTrue(vs.contains("pos.yz = uAfBack.yz + back*(pos.yz - uAfBack.yz);"))
        // On all fours the waist is drawn in only a little, as AllFoursPelvis.WAIST_IN.
        assertTrue(vs.contains("0.08*afProduct(afProduct(afBand(D,-3.4,-2.2,-0.35,-1.45),afWindow(U,0.25,1.35)),afWindow(H,-0.90,-0.40)));"))
        assertEquals(0.08f, AllFoursPelvis.WAIST_IN)
        assertFalse(vs.contains("0.27*afProduct(afProduct(afBand(D,-3.4,-2.2,-0.35,-1.45)"))
    }

    @Test
    fun withThePelvisJointHerPelvisTurnsAsOnePieceWithItsShareReadAtRest() {
        val vs = VulvaGlTextureView.VERTEX_SHADER
        assertTrue(vs.contains("uniform vec4 uJoint;"))
        assertTrue(vs.contains("if (uJoint.w > 0.5 && uFreePose < 0.0) turnPelvisJoint(pos, nrm);"))
        // The share is read from her body's bind position (the patch, arch and glans use their own).
        assertTrue(vs.contains("if (aBodyBindHole.z > -1.85 && aBodyBindHole.w < 1.5)\n" +
            "                    sp = vec3(aBodyBindHole.x * 0.64, aBodyBindHole.y * 1.02 - 0.06, aBodyBindHole.z);"))
        assertEquals(0.64f, BlossomSdfBodyBuilder.PATCH_RX)
        assertEquals(1.02f, BlossomSdfBodyBuilder.PATCH_RY)
        assertEquals(-0.06f, BlossomSdfBodyBuilder.PATCH_CENTER_Y)
        // The same windows as PelvisJoint.reach and the table's share read in four steps along each point's arc.
        assertTrue(vs.contains("vec4 side = afProduct(one - afWindow(X, 0.50, 1.10),\n" +
            "                                      one - afProduct(afProduct(afWindow(X, 0.35, 0.65), afWindow(Z, -0.1, 0.9)),\n" +
            "                                                      one - afWindow(Y, 0.6, 1.6)));"))
        assertTrue(vs.contains("vec4 reach = afProduct(afProduct(side, one - afWindow(Y, 0.35, 1.85)), afWindow(Y, -1.9, -1.0));"))
        assertEquals(0.35f, PelvisJoint.THIGH_X_NONE)
        assertEquals(0.65f, PelvisJoint.THIGH_X_FULL)
        assertEquals(-0.10f, PelvisJoint.THIGH_Z_NONE)
        assertEquals(0.90f, PelvisJoint.THIGH_Z_FULL)
        assertEquals(0.60f, PelvisJoint.THIGH_UP_FULL)
        assertEquals(1.60f, PelvisJoint.THIGH_UP_NONE)
        // The table's share is read along the arc from where the point is drawn (PelvisJoint.angle's py, pz).
        assertTrue(vs.contains("vec4 ry = vec4(p.y - pivot.x, 0.0, 1.0, 0.0);"))
        assertTrue(vs.contains("vec4 rz = vec4(p.z - pivot.y, 0.0, 0.0, 1.0);"))
        assertTrue(vs.contains("for (int k = 0; k < 4; k++) {"))
        assertTrue(vs.contains("a += (0.25*th) * afProduct(reach, afWindow(zk, -1.20, -0.70));"))
        assertEquals(4, PelvisJoint.PATH_STEPS)
        assertEquals(0.50f, PelvisJoint.X_FULL)
        assertEquals(1.10f, PelvisJoint.X_NONE)
        assertEquals(0.35f, PelvisJoint.HEAD_FULL)
        assertEquals(1.85f, PelvisJoint.HEAD_NONE)
        assertEquals(-1.9f, PelvisJoint.FEET_NONE)
        assertEquals(-1.0f, PelvisJoint.FEET_FULL)
        assertEquals(-1.20f, PelvisJoint.TABLE_NONE)
        assertEquals(-0.70f, PelvisJoint.TABLE_FULL)
        // A free pose's own fade (PelvisJoint.reach and angle, free): the inner thigh wall and her thighs hand the turn
        // over more gently, it reaches further out to her sides, and its table share is spread out across her cheeks,
        // read in 16 steps; on her back the values above stay.
        assertTrue(vs.contains("one - afProduct(afProduct(afWindow(X, 0.35, 0.95), afWindow(Z, 0.10, 1.20)),"))
        assertTrue(vs.contains("reach = afProduct(afProduct(freeSide, one - afWindow(Y, 0.35, 1.85)), afWindow(Y, -2.4, -1.0));"))
        assertTrue(vs.contains("for (int k = 0; k < 16; k++) {"))
        assertTrue(vs.contains("vec4 freeSide = afProduct(one - afWindow(X, 0.50, 1.40),"))
        assertTrue(vs.contains("a += (0.0625*th) * afProduct(reach, afWindow(zk, -1.60, -0.40));"))
        assertEquals(0.95f, PelvisJoint.FREE_THIGH_X_FULL)
        assertEquals(0.10f, PelvisJoint.FREE_THIGH_Z_NONE)
        assertEquals(1.20f, PelvisJoint.FREE_THIGH_Z_FULL)
        assertEquals(-2.4f, PelvisJoint.FREE_FEET_NONE)
        assertEquals(16, PelvisJoint.FREE_PATH_STEPS)
        assertEquals(1.40f, PelvisJoint.FREE_X_NONE)
        assertEquals(-1.60f, PelvisJoint.FREE_TABLE_NONE)
        assertEquals(-0.40f, PelvisJoint.FREE_TABLE_FULL)
        // Nothing turns down through the table top.
        assertTrue(vs.contains("float floorZ = min(p.z, -1.14);"))
        assertEquals(-1.14f, BlossomBodyBuilder.MATTRESS_TOP_Z)
    }

    @Test
    fun onAllFoursThePelvisJointBlendsOnlyHerTrunk() {
        val vs = VulvaGlTextureView.VERTEX_SHADER
        // With the switch on, her skin on all fours takes the trunk blend in place of the approved shape alone;
        // the canal keeps the approved mount.
        assertTrue(vs.contains("uniform float uAfTrunk;"))
        assertTrue(vs.contains("else if (uAfTrunk > 0.5 && uAfWarp.w < 1.5) trunkBlend(pos, nrm);"))
        // Chest, arms and head stay; the approved shape underneath; the blend as PelvisJoint.trunkShare.
        assertTrue(vs.contains("if (p.y > 3.0) return;"))
        assertEquals(3.0f, PelvisJoint.TRUNK_CHEST_Y)
        assertTrue(vs.contains("alignPelvis(p, n);\n                vec2 g = pelvicRamp(b.z, -0.7, 0.7);"))
        assertTrue(vs.contains("vec2 s1 = pelvicRamp(b.y, -0.29, 2.72);"))
        assertTrue(vs.contains("vec2 s2 = pelvicRamp(b.y, 0.05, 2.73);"))
        // The spine as PelvisJoint.spine.
        assertTrue(vs.contains("float tt = (min(p0.y, b.y) - 1.08) / 1.92;"))
        assertTrue(vs.contains("float r = -0.5235988 * (t * t * (3.0 - 2.0 * t) - 1.0);"))
        assertTrue(vs.contains("vec2 c = vec2(3.0, -0.25);"))
        assertEquals(-0.5235988f, PelvisJoint.TRUNK_TURN)
        assertEquals(1.08f, PelvisJoint.TRUNK_Y0)
        assertEquals(1.92f, PelvisJoint.TRUNK_LENGTH)
        assertEquals(-0.25f, PelvisJoint.TRUNK_PIVOT_Z)
        assertTrue(vs.contains("trunkStep(-0.9324695, 0.1713245, t, hf, c);"))
        assertTrue(vs.contains("trunkStep(0.2386192, 0.4679139, t, hf, c);"))
    }

    @Test
    fun inAFreePoseHerBodyIsOneBlendOfTheTwoShapes() {
        val vs = VulvaGlTextureView.VERTEX_SHADER
        // PelvisJoint.freePose: her pelvis turned as the joint turns it on her back, without the mattress
        // (PelvisJoint.turned), and her trunk on all fours, each from the point as drawn, mixed by uFreePose (off: -1);
        // the normals and the shading tilt the same way, the tilt from the joint's turn.
        assertTrue(vs.contains("uniform float uFreePose;"))
        assertTrue(vs.contains("if (uFreePose >= 0.0) {"))
        assertTrue(vs.contains("if (uJoint.w > 0.5 && uFreePose < 1.0 && freeW < 1.0) turnJoint(pb, nb, false);"))
        assertTrue(vs.contains("vTiltA = mix(vTiltA, freeTilt, freeW);"))
        // Its tilt is the skin's local turn, as the all-fours end's (the whole angle over her pelvis).
        assertTrue(vs.contains("if (!mattress) vTiltA = atan(pz.z - py.w, py.z + pz.w);"))
        assertTrue(vs.contains("if (mattress && pz.x < floorZ) pz = onTable ? afValue(-1.14) : vec4(floorZ, 0.0, 0.0, 1.0);"))
        assertTrue(vs.contains("void turnPelvisJoint(inout vec3 p, inout vec3 n) {\n                turnJoint(p, n, true);"))
        // The all-fours end is taken from the point as drawn, before the turn: the turn comes after it.
        assertTrue(vs.indexOf("if (uJoint.w > 0.5 && uFreePose < 1.0 && freeW < 1.0) turnJoint(pb, nb, false);") >
            vs.indexOf("if (uAfWarp.w < 1.5) trunkBlend(pos, nrm);\n                        else alignPelvis(pos, nrm);"))
        // Not below her knees: the blend fades out from rest y -2.2 to -2.9 (PelvisJoint.freePose).
        assertTrue(vs.contains("float freeW = uFreePose * smoothstep(-2.9, -2.2, freeRestY);"))
        assertTrue(vs.contains("if (uAfWarp.w < 1.5) trunkBlend(pos, nrm);\n                        else alignPelvis(pos, nrm);"))
        assertTrue(vs.contains("pos = mix(pb, pos, freeW);"))
        assertTrue(vs.contains("nrm = normalize(mix(nb, nrm, freeW));"))
    }

    @Test
    fun aFreePosesLowerBackBendsAndTipsHerAsTheCpuDoes() {
        val vs = VulvaGlTextureView.VERTEX_SHADER
        // FreeBack, line for line (BlossomFreeBackTest.shaderFreeBack transcribes these): after the free pose's mix,
        // before the support bend; off (mode 0) with all three sliders at 0.
        val lines = listOf(
            "uniform vec4 uBackAxis;",
            "uniform vec4 uBackTip;",
            "float backPhase(float u) { return 1.0 - u * u * (3.0 - 2.0 * u); }",
            "return v * c + cross(k, v) * sin(a) + k * dot(k, v) * (1.0 - c);",
            "float a = uBackAxis.w * backPhase(u + hf * (x + 1.0));",
            "cs += 1.92 * hf * wgt * vec2(cos(a), sin(a));",
            "float rx = aBodyBindHole.x * 0.64;",
            "by = aBodyBindHole.y * 1.02 - 0.06;",
            "tipOnly = p.y > 3.0 || (by > -0.6 && abs(rx) + 0.26 * by > 2.10);",
            "} else if (uBackTip.w < 2.5) {\n                    by = -9.0;\n                } else if (uBackTip.w < 3.5) {\n                    tipOnly = p.y > 3.0;\n                } else {\n                    tipOnly = true;\n                }",
            "if (b.y > -0.6 && abs(b.x) + 0.26 * b.y > 2.10) return;",
            "float u = clamp((min(p.y, by) - 1.08) / 1.92, 0.0, 1.0);",
            "backStep(-0.9324695, 0.1713245, u, hf, cs);",
            "backStep(-0.6612094, 0.3607616, u, hf, cs);",
            "backStep(-0.2386192, 0.4679139, u, hf, cs);",
            "backStep(0.2386192, 0.4679139, u, hf, cs);",
            "backStep(0.6612094, 0.3607616, u, hf, cs);",
            "backStep(0.9324695, 0.1713245, u, hf, cs);",
            "float q = (1.92 * (1.0 - u) - cs.x) * k.y;",
            "vec3 o = vec3(cs.y * k.z - q * k.x, 3.0 - cs.x - q * k.y, -0.65 - cs.y * k.x - q * k.z);",
            "vec3 v = vec3(p.x, p.y - 1.08 - u * 1.92, p.z + 0.65);",
            "float ar = uBackAxis.w * backPhase(u);",
            "float th = (u > 0.0 && u < 1.0) ? -uBackAxis.w * 6.0 * u * (1.0 - u) / 1.92 : 0.0;",
            "vec3 a = th * cross(k, v);",
            "n = vec3(n.x * (1.0 + a.y), n.y - n.x * a.x - n.z * a.z, n.z * (1.0 + a.y));",
            "p = o + backRot(v, ar);",
            "n = backRot(n, ar);",
            "float c = cos(uBackTip.x), s = sin(uBackTip.x);",
            "vec2 d = p.yz - uBackTip.yz;",
            "p.yz = uBackTip.yz + vec2(c * d.x - s * d.y, s * d.x + c * d.y);",
            "n = normalize(vec3(n.x, c * n.y - s * n.z, s * n.y + c * n.z));",
            "if (uJoint.w > 0.5 && uFreePose < 0.0) turnPelvisJoint(pos, nrm);\n                if (uNeck.w > 0.5) freeNeck(pos, nrm);",
            "} else if (uBackTip.w > 0.5) freeBack(pos, nrm);"
        )
        for (l in lines) assertTrue(l, vs.contains(l))
        assertTrue(vs.indexOf("} else if (uBackTip.w > 0.5) freeBack(pos, nrm);") < vs.indexOf("supportBend(p,n,vec2(1.5,0.2)"))
    }

    @Test
    fun onHerBackHerLowerBackBendsAsTheCpuDoes() {
        val vs = VulvaGlTextureView.VERTEX_SHADER
        // LyingBend, line for line (BlossomLyingBackTest.shaderLyingBack and LyingBend.bed transcribe these).
        val lines = listOf(
            "float lyingGrow(float u) { return u * u * (3.0 - 2.0 * u); }",
            "float a = -uBackAxis.w * lyingGrow(hf * (x + 1.0));",
            "cs += 2.32 * hf * wgt * vec2(cos(a), sin(a));",
            "float hf = 0.5 * u;",
            "lyingStep(-0.9324695, 0.1713245, hf, cs);",
            "lyingStep(-0.6612094, 0.3607616, hf, cs);",
            "lyingStep(-0.2386192, 0.4679139, hf, cs);",
            "lyingStep(0.2386192, 0.4679139, hf, cs);",
            "lyingStep(0.6612094, 0.3607616, hf, cs);",
            "lyingStep(0.9324695, 0.1713245, hf, cs);",
            "float q = (2.32 * u - cs.x) * k.y;",
            "return vec3(q * k.x - cs.y * k.z, 1.08 + cs.x + q * k.y, -0.65 + cs.y * k.x + q * k.z + uBackTip.x * lyingGrow(u));",
            "bool chest = uBackTip.w > 6.5;",
            "if (uBackTip.w < 5.5) {\n                    float rx = aBodyBindHole.x * 0.64, ry = aBodyBindHole.y * 1.02 - 0.06;\n                    by = min(by, ry);\n                    chest = ry > -0.6 && abs(rx) + 0.26 * ry > 2.10;\n                }",
            "float u = chest ? 1.0 : clamp((by - 1.08) / 2.32, 0.0, 1.0);",
            "if (u <= 0.0) return;",
            "vec3 v = vec3(p.x, p.y - 1.08 - u * 2.32, p.z + 0.65);",
            "float ar = -uBackAxis.w * lyingGrow(u);",
            "p = lyingSpine(u) + backRot(v, ar);",
            "float slope = 6.0 * u * (1.0 - u) / 2.32;",
            "vec3 a = -uBackAxis.w * slope * cross(uBackAxis.xyz, v) + backRot(vec3(0.0, 0.0, uBackTip.x * slope), -ar);",
            "n = normalize(backRot(vec3(n.x * (1.0 + a.y), n.y - n.x * a.x - n.z * a.z, n.z * (1.0 + a.y)), ar));",
            "vec3 c = lyingSpine(u) + backRot(vec3(0.0, p.y - 1.08 - u * 2.32, 0.0), -uBackAxis.w * lyingGrow(u));",
            "float end = 1.0 - smoothstep(7.5, 8.5, p.y);",
            "c.x *= end;",
            "p.x += c.x * clamp((2.55 - abs(p.x)) / max(1.6 * abs(c.x), 1.0), 0.0, 1.0);",
            "p.y += end * (c.y - p.y);",
            "if (uNeck.w > 0.5) freeNeck(pos, nrm);\n                if (uBackTip.w > 4.5) {\n                    // The bed is only drawn with her: it is shaded where it lies.\n                    if (uBackTip.w < 7.5) lyingBack(pos, nrm);\n                } else if (uBackTip.w > 0.5) freeBack(pos, nrm);",
            "if (uBackTip.w > 7.5) pos = lyingBed(pos);\n                gl_Position = uMvp * vec4(sitUpBend(pos), 1.0);"
        )
        for (l in lines) assertTrue(l, vs.contains(l))
        assertTrue(vs.indexOf("lyingBack(pos, nrm);") < vs.indexOf("vWorldPos = worldPos.xyz;"))
        assertTrue(vs.indexOf("vWorldPos = worldPos.xyz;") < vs.indexOf("pos = lyingBed(pos);"))
    }

    @Test
    fun aFreePosesNeckTurnsHerHeadAsTheCpuDoes() {
        val vs = VulvaGlTextureView.VERTEX_SHADER
        // FreeNeck.draw, line for line, and its normals; before the lower back bends, off (mode 0) unless she lies.
        val lines = listOf(
            "uniform vec4 uNeck;",
            "float t = clamp((p.y - 4.65) / 0.85, 0.0, 1.0);",
            "if (uNeck.w < 1.5) a *= 1.0 - smoothstep(0.55, 0.85, abs(aBodyBindHole.x * 0.64));",
            "vec3 k = vec3(uNeck.x, 0.0, uNeck.y);",
            "vec3 v = p - vec3(0.0, 5.0, -0.99);",
            "vec3 u = a * (6.0 * t * (1.0 - t) / 0.85) * cross(k, v);",
            "n.y -= dot(u, n) / (1.0 + u.y);",
            "a *= t * t * (3.0 - 2.0 * t);",
            "p = vec3(0.0, 5.0, -0.99) + v * c + cross(k, v) * s + k * dot(k, v) * (1.0 - c);",
            "n = normalize(n * c + cross(k, n) * s + k * dot(k, n) * (1.0 - c));"
        )
        for (l in lines) assertTrue(l, vs.contains(l))
    }

    @Test
    fun theVulvaPatchTurnsWithThePelvisJointByWhereItRests() {
        val vs = VulvaGlTextureView.VERTEX_SHADER
        // On her back the joint reads the patch's rest position (w = -3) as it does the body's bind position.
        assertTrue(vs.contains("if (aBodyBindHole.z > -1.85 && aBodyBindHole.w < 1.5)\n                    sp = vec3(aBodyBindHole.x * 0.64, aBodyBindHole.y * 1.02 - 0.06, aBodyBindHole.z);"))
        // On all fours the trunk blend reads it the same way; the patch's shading reads the default as before.
        assertTrue(vs.contains("vec3 b = (aBodyBindHole.z > -1.85 && aBodyBindHole.w < 1.5)\n                    ? vec3(aBodyBindHole.x * 0.64, aBodyBindHole.y * 1.02 - 0.06, aBodyBindHole.z) : p;"))
        assertTrue(vs.contains("if (aBodyBindHole.w < -1.5) vBodyBindHole = vec4(2.0, 2.0, -2.0, 0.0);"))
    }

    @Test
    fun navelHasItsOwnRelief() {
        assertTrue(fs.contains("float navelH(vec2 q, vec2 d)"))
        assertTrue(fs.contains("vec2 nq = bindPos.xy - vec2(0.0, 2.05);"))
    }
}
// AI Studio sync refresh 2026-12-22
