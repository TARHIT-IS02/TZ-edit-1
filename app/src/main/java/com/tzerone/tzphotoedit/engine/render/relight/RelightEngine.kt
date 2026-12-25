package com.tzerone.tzphotoedit.engine.render.relight

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.tzerone.tzphotoedit.engine.render.RenderScratch
import com.tzerone.tzphotoedit.engine.render.ShadowAndEmbossRenderer
import com.tzerone.tzphotoedit.model.LayerBlendMode
import com.tzerone.tzphotoedit.model.RelightConfig
import com.tzerone.tzphotoedit.model.RelightLightSource
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Multi-light 3D studio Relight engine modeled after Photoshop's Relight workflow:
 * 1) Global Original Lighting dimming (100% = untouched base, 0% = deep silhouette)
 * 2) Subtle opposite-side directional shadow falloff anchored to primary active light
 * 3) Up to 3 independent lights with 3D position (Left/Right, Low/High), distance
 *    (Close/Far attenuation), diffusion (focused beam vs. soft studio wrap), intensity,
 *    and Kelvin or custom color tinting.
 */
internal object RelightEngine {

    private fun blendColors(c1: Int, c2: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val inv = 1f - k
        return Color.argb(
            (Color.alpha(c1) * inv + Color.alpha(c2) * k).roundToInt().coerceIn(0, 255),
            (Color.red(c1) * inv + Color.red(c2) * k).roundToInt().coerceIn(0, 255),
            (Color.green(c1) * inv + Color.green(c2) * k).roundToInt().coerceIn(0, 255),
            (Color.blue(c1) * inv + Color.blue(c2) * k).roundToInt().coerceIn(0, 255)
        )
    }

    private fun deriveAutoLuminousColor(seed: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(seed, hsv)
        hsv[1] = (hsv[1] * 0.65f).coerceIn(0.12f, 0.88f)
        hsv[2] = max(hsv[2], 0.90f)
        return Color.HSVToColor(hsv)
    }

    private fun lightenColor(c: Int, amount: Float): Int = blendColors(c, Color.WHITE, amount)

    fun render(
        canvas: Canvas,
        relight: RelightConfig,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        alphaFactor: Float,
        autoSeedColor: Int,
        sc: RenderScratch
    ) {
        if (!relight.enabled || width <= 2f || height <= 2f) return
        val masterOp = (relight.opacity.coerceIn(0, 100) / 100f) * alphaFactor
        if (masterOp <= 0.005f) return

        val right = left + width
        val bottom = top + height
        val cx = left + width * 0.5f
        val cy = top + height * 0.5f
        val diag = max(width, height).coerceAtLeast(16f)
        val matchT = (relight.colorMatch.coerceIn(0, 100) / 100f) * 0.22f
        val origLightNorm = relight.originalLighting.coerceIn(0, 100) / 100f

        val activeLights = relight.effectiveLights()
            .filter { it.enabled && it.intensity > 0 }
            .take(RelightConfig.MAX_LIGHTS)

        // Nothing to draw if original lighting is 100% and no active lights exist
        if (origLightNorm >= 0.995f && activeLights.isEmpty()) return

        val saveP = sc.auxPaint
        saveP.reset()
        saveP.xfermode = sc.srcAtopXfermode
        val saveLayerId = canvas.saveLayer(
            left - 2f, top - 2f, right + 2f, bottom + 2f,
            saveP
        )
        saveP.xfermode = null

        val p = sc.paint
        p.reset()
        p.flags = Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG
        p.style = Paint.Style.FILL

        // 1. Original Lighting control (100% = untouched, 0% = deep studio silhouette)
        if (origLightNorm < 0.995f) {
            val dimFactor = (1f - origLightNorm) * masterOp
            // Primary darkening pass preserves natural midtone falloff down to dark silhouette
            val shadowAlpha = (242f * dimFactor).roundToInt().coerceIn(0, 248)
            p.shader = null
            p.color = Color.argb(shadowAlpha, 6, 7, 10)
            ShadowAndEmbossRenderer.clearLayerBlendMode(p)
            canvas.drawRect(left, top, right, bottom, p)

            if (dimFactor > 0.35f) {
                val multAlpha = ((dimFactor - 0.35f) / 0.65f * 180f).roundToInt().coerceIn(0, 190)
                p.color = Color.argb(multAlpha, 10, 12, 18)
                ShadowAndEmbossRenderer.applyLayerBlendModeToPaint(p, LayerBlendMode.MULTIPLY)
                canvas.drawRect(left, top, right, bottom, p)
                ShadowAndEmbossRenderer.clearLayerBlendMode(p)
            }
        }

        // 2. Subtle directional shadow depth anchored to the strongest active light
        val primaryLight = activeLights.maxByOrNull { it.intensity }
        if (primaryLight != null) {
            val dirX = primaryLight.posX.coerceIn(-100, 100) / 100f
            val dirY = -primaryLight.posY.coerceIn(-100, 100) / 100f // positive posY = High (top)
            val dirLen = hypot(dirX, dirY)
            if (dirLen > 0.12f) {
                val nx = dirX / dirLen
                val ny = dirY / dirLen
                val pInt = (primaryLight.intensity.coerceIn(0, 100) / 100f) * masterOp
                val pDiff = primaryLight.diffusion.coerceIn(0, 100) / 100f
                val depthAlpha = ((38f + 56f * (1f - pDiff)) * pInt * (0.45f + 0.55f * (1f - origLightNorm)))
                    .roundToInt().coerceIn(0, 130)
                if (depthAlpha > 4) {
                    val sx0 = cx - nx * diag * 0.60f
                    val sy0 = cy - ny * diag * 0.60f
                    val sx1 = cx + nx * diag * 0.38f
                    val sy1 = cy + ny * diag * 0.38f
                    p.shader = LinearGradient(
                        sx0, sy0, sx1, sy1,
                        intArrayOf(Color.argb(depthAlpha, 8, 10, 18), Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    ShadowAndEmbossRenderer.applyLayerBlendModeToPaint(p, LayerBlendMode.MULTIPLY)
                    canvas.drawRect(left, top, right, bottom, p)
                    ShadowAndEmbossRenderer.clearLayerBlendMode(p)
                    p.shader = null
                }
            }
        }

        // 3. Render each enabled light source (up to 3)
        val autoLuma = if (matchT > 0.01f) deriveAutoLuminousColor(autoSeedColor) else 0
        for (light in activeLights) {
            renderSingleLight(
                canvas = canvas,
                p = p,
                light = light,
                cx = cx,
                cy = cy,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                diag = diag,
                masterOp = masterOp,
                origLightNorm = origLightNorm,
                matchT = matchT,
                autoLuma = autoLuma
            )
        }

        canvas.restoreToCount(saveLayerId)
    }

    private fun renderSingleLight(
        canvas: Canvas,
        p: Paint,
        light: RelightLightSource,
        cx: Float,
        cy: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        diag: Float,
        masterOp: Float,
        origLightNorm: Float,
        matchT: Float,
        autoLuma: Int
    ) {
        val intNorm = light.intensity.coerceIn(0, 100) / 100f
        if (intNorm <= 0.005f) return

        val pxNorm = light.posX.coerceIn(-100, 100) / 100f
        val pyNorm = light.posY.coerceIn(-100, 100) / 100f // +1 = High (top), -1 = Low (bottom)
        val distNorm = light.distance.coerceIn(0, 100) / 100f // 0 = Close, 1 = Far
        val diffNorm = light.diffusion.coerceIn(0, 100) / 100f // 0 = Sharp/Focused, 1 = Broad/Soft

        // Closer lights sit tighter with stronger falloff; farther lights move outward and wrap evenly
        val offsetScale = 0.28f + distNorm * 0.62f
        val lx = cx + pxNorm * diag * offsetScale
        val ly = cy - pyNorm * diag * offsetScale

        // Inverse-distance attenuation scaled gently so Far lights still illuminate cleanly
        val distAtten = 1.15f - distNorm * 0.42f
        val silhouetteBoost = 1f + (1f - origLightNorm) * 0.28f
        val effStr = (intNorm * masterOp * distAtten * silhouetteBoost).coerceIn(0f, 1.35f)

        val baseColor = if (matchT > 0.01f) blendColors(light.color, autoLuma, matchT) else light.color
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)

        // Radius controlled by Diffusion (soft/wide vs sharp/focused) and Distance (Close/Far)
        val spillRadius = (diag * (0.36f + diffNorm * 0.92f + distNorm * 0.34f)).coerceAtLeast(24f)
        val midStop = (0.28f + diffNorm * 0.34f).coerceIn(0.20f, 0.72f)

        // Pass A: Colored atmospheric spill (SCREEN)
        val spillPeakA = (220f * effStr).roundToInt().coerceIn(0, 245)
        val spillMidA = ((92f + diffNorm * 58f) * effStr).roundToInt().coerceIn(0, 195)
        p.shader = RadialGradient(
            lx, ly, spillRadius,
            intArrayOf(
                Color.argb(spillPeakA, r, g, b),
                Color.argb(spillMidA, r, g, b),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, midStop, 1f),
            Shader.TileMode.CLAMP
        )
        ShadowAndEmbossRenderer.applyLayerBlendModeToPaint(p, LayerBlendMode.SCREEN)
        canvas.drawRect(left, top, right, bottom, p)

        // Pass B: Soft-light color integration so skin/textures keep rich contrast
        val softA = ((110f + 50f * (1f - origLightNorm)) * effStr).roundToInt().coerceIn(0, 175)
        if (softA > 4) {
            p.shader = RadialGradient(
                lx, ly, spillRadius * 0.85f,
                intArrayOf(
                    Color.argb(softA, r, g, b),
                    Color.argb((softA * 0.42f).roundToInt(), r, g, b),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.46f, 1f),
                Shader.TileMode.CLAMP
            )
            ShadowAndEmbossRenderer.applyLayerBlendModeToPaint(p, LayerBlendMode.SOFT_LIGHT)
            canvas.drawRect(left, top, right, bottom, p)
        }

        // Pass C: Crisp specular hotspot core (tighter when diffusion is low & distance is close)
        val coreRadius = (spillRadius * (0.22f + diffNorm * 0.30f)).coerceAtLeast(14f)
        val coreCol = lightenColor(baseColor, 0.58f)
        val coreA = ((135f * (1f - diffNorm * 0.45f) * (1.1f - distNorm * 0.35f)) * effStr)
            .roundToInt().coerceIn(0, 185)
        if (coreA > 6) {
            p.shader = RadialGradient(
                lx, ly, coreRadius,
                intArrayOf(
                    Color.argb(coreA, Color.red(coreCol), Color.green(coreCol), Color.blue(coreCol)),
                    Color.argb((coreA * 0.38f).roundToInt(), r, g, b),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.44f, 1f),
                Shader.TileMode.CLAMP
            )
            ShadowAndEmbossRenderer.applyLayerBlendModeToPaint(p, LayerBlendMode.SCREEN)
            canvas.drawRect(left, top, right, bottom, p)
        }

        ShadowAndEmbossRenderer.clearLayerBlendMode(p)
        p.shader = null
    }
}
