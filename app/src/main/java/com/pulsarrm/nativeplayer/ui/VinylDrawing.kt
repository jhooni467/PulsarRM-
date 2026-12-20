package com.pulsarrm.nativeplayer.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------------------------
// Dibujo del vinilo. Todo son primitivas de Canvas (sin imágenes): los surcos, el borde, los reflejos y las
// imperfecciones se calculan a partir del radio, así que el disco escala sin perder definición.
//
// El disco se compone en capas para que la luz sea coherente con un objeto físico:
//   1. drawVinylShadow  → sombra suave bajo el disco (no gira).
//   2. drawVinylBody    → material, surcos, bandas entre pistas e imperfecciones (GIRA con el disco).
//   3. la etiqueta con la portada (gira).
//   4. drawVinylLight   → reflejos, borde de la etiqueta y orificio central (NO gira: la luz es fija).
// ---------------------------------------------------------------------------------------------------------------

/** Radio de la etiqueta central respecto al radio del disco. */
internal const val VINYL_LABEL_FRACTION = 0.42f

private const val DEG = 0.017453292f

/** Ruido determinista en [0, 1): el mismo disco se dibuja siempre igual (sin parpadeos al recomponer). */
private fun hash01(n: Int): Float {
    val x = sin(n * 12.9898f) * 43758.547f
    return x - floor(x)
}

/** Sombra proyectada por el disco, ligeramente desplazada hacia abajo y a la derecha (luz arriba a la izquierda). */
internal fun DrawScope.drawVinylShadow(light: Boolean, c: Offset = center, r: Float = size.minDimension / 2f) {
    val a = if (light) 0.26f else 0.46f
    val sc = c + Offset(r * 0.02f, r * 0.05f)
    val radius = r * 1.22f
    drawCircle(
        brush = Brush.radialGradient(
            0.00f to Color.Black.copy(alpha = a),
            0.72f to Color.Black.copy(alpha = a * 0.85f),
            0.88f to Color.Black.copy(alpha = a * 0.34f),
            1.00f to Color.Transparent,
            center = sc,
            radius = radius
        ),
        radius = radius,
        center = sc
    )
}

/**
 * Cuerpo del disco: material, surcos, bandas entre pistas, borde e imperfecciones.
 * [detailed] = false dibuja una versión simple para tamaños pequeños (mini reproductor, navegación, vista previa).
 */
internal fun DrawScope.drawVinylBody(
    scene: VinylScene,
    c: Offset = center,
    r: Float = size.minDimension / 2f,
    detailed: Boolean = false,
    labelFraction: Float = VINYL_LABEL_FRACTION
) {
    val u = r / 460f
    val body = scene.discBody
    val darkDisc = body.luminance() < 0.18f
    val groove = if (darkDisc) Color.White else Color.Black

    // Material: algo más claro cerca de la etiqueta y más oscuro hacia el borde.
    drawCircle(
        brush = Brush.radialGradient(
            0.00f to lerp(body, Color.White, if (darkDisc) 0.07f else 0.10f),
            0.45f to lerp(body, Color.White, if (darkDisc) 0.035f else 0.04f),
            1.00f to lerp(body, Color.Black, 0.30f),
            center = c,
            radius = r
        ),
        radius = r,
        center = c
    )

    if (!detailed) {
        val rings = 18
        for (i in 0 until rings) {
            val t = i / (rings - 1f)
            val major = i % 6 == 0
            drawCircle(
                groove.copy(alpha = if (major) 0.22f else 0.09f),
                r * (0.41f + 0.56f * t),
                c,
                style = Stroke(width = (if (major) 1.3f else 0.7f) * r / 180f)
            )
        }
        drawCircle(Color.Black.copy(alpha = 0.30f), r * 0.975f, c, style = Stroke(width = r * 0.045f))
        drawCircle(Color.Black.copy(alpha = 0.50f), r * (labelFraction + 0.03f), c)
        return
    }

    val grooveIn = r * (labelFraction + 0.05f)
    val grooveOut = r * 0.955f

    // Surcos: 150 anillos finísimos con intensidad irregular, como el corte real de un disco.
    val count = 150
    for (i in 0 until count) {
        val t = i / (count - 1f)
        val radius = grooveIn + (grooveOut - grooveIn) * t
        val alpha = 0.016f + hash01(i * 7 + 3) * 0.040f
        val width = (0.55f + hash01(i * 13 + 5) * 0.55f) * u
        drawCircle(groove.copy(alpha = alpha), radius, c, style = Stroke(width = maxOf(width, 0.5f)))
    }

    // Bandas lisas entre pistas: un surco más oscuro y dos filos finos.
    val gaps = floatArrayOf(0.60f, 0.715f, 0.83f, 0.90f)
    for (g in gaps) {
        val radius = r * g
        drawCircle(Color.Black.copy(alpha = 0.40f), radius, c, style = Stroke(width = 3.2f * u))
        drawCircle(groove.copy(alpha = 0.07f), radius - 2.6f * u, c, style = Stroke(width = 0.8f * u))
        drawCircle(groove.copy(alpha = 0.07f), radius + 2.6f * u, c, style = Stroke(width = 0.8f * u))
    }

    // Entrada de la púa (banda exterior lisa) y zona de salida junto a la etiqueta.
    drawCircle(Color.Black.copy(alpha = 0.26f), r * 0.972f, c, style = Stroke(width = r * 0.032f))
    drawCircle(Color.Black.copy(alpha = 0.55f), r * (labelFraction + 0.045f), c)
    drawCircle(groove.copy(alpha = 0.09f), r * (labelFraction + 0.046f), c, style = Stroke(width = 1.0f * u))

    // Imperfecciones que SÍ giran con el disco: arañazos y polvo. Sin ellas un disco de surcos
    // concéntricos parecería parado aunque estuviera girando.
    for (k in 0 until 9) {
        val rr = r * (0.50f + hash01(k * 31 + 1) * 0.44f)
        drawArc(
            color = groove.copy(alpha = 0.05f + hash01(k * 5 + 9) * 0.08f),
            startAngle = hash01(k * 17 + 2) * 360f,
            sweepAngle = 6f + hash01(k * 23 + 4) * 34f,
            useCenter = false,
            topLeft = Offset(c.x - rr, c.y - rr),
            size = Size(rr * 2f, rr * 2f),
            style = Stroke(width = maxOf(0.7f * u, 0.5f), cap = StrokeCap.Round)
        )
    }
    for (k in 0 until 30) {
        val angle = hash01(k * 11 + 7) * 6.2831855f
        val rr = r * (0.48f + hash01(k * 19 + 3) * 0.47f)
        drawCircle(
            groove.copy(alpha = 0.10f + hash01(k * 3 + 1) * 0.18f),
            maxOf((0.5f + hash01(k * 29 + 6) * 0.9f) * u, 0.6f),
            c + Offset(cos(angle) * rr, sin(angle) * rr)
        )
    }

    // Borde con grosor visual: filo claro arriba a la izquierda y oscuro abajo a la derecha.
    drawCircle(
        brush = Brush.sweepGradient(
            0.000f to Color.White.copy(alpha = 0.05f),
            0.125f to Color.Black.copy(alpha = 0.30f),
            0.625f to Color.White.copy(alpha = if (darkDisc) 0.34f else 0.50f),
            1.000f to Color.White.copy(alpha = 0.05f),
            center = c
        ),
        radius = r - 0.9f * u,
        center = c,
        style = Stroke(width = 1.8f * u)
    )
    drawCircle(Color.Black.copy(alpha = 0.50f), r - 2.6f * u, c, style = Stroke(width = 1.1f * u))
}

/**
 * Luz fija sobre el disco (no gira): dos reflejos cónicos opuestos y suaves que atraviesan los surcos, brillo del
 * papel de la etiqueta, borde fino de la etiqueta y orificio central.
 */
internal fun DrawScope.drawVinylLight(
    scene: VinylScene,
    c: Offset = center,
    r: Float = size.minDimension / 2f,
    detailed: Boolean = true,
    labelFraction: Float = VINYL_LABEL_FRACTION
) {
    val u = r / 460f
    val darkDisc = scene.discBody.luminance() < 0.18f
    val peak = if (darkDisc) 0.10f else 0.16f
    val outer = r * 0.955f

    fun lobes(strength: Float) = Brush.sweepGradient(
        0.000f to Color.Transparent,
        0.315f to Color.Transparent,
        0.375f to Color.White.copy(alpha = peak * strength),
        0.435f to Color.Transparent,
        0.815f to Color.Transparent,
        0.875f to Color.White.copy(alpha = peak * strength * 0.85f),
        0.935f to Color.Transparent,
        1.000f to Color.Transparent,
        center = c
    )

    // Reflejo ancho y suave.
    drawCircle(brush = lobes(0.55f), radius = outer, center = c)
    if (detailed) {
        // Los mismos lóbulos, solo sobre algunos surcos: se ve la luz «pasando» por el corte del disco.
        val streaks = lobes(1.6f)
        val streakCount = 64
        val streakIn = r * (labelFraction + 0.06f)
        for (i in 0 until streakCount) {
            val t = i / (streakCount - 1f)
            drawCircle(
                brush = streaks,
                radius = streakIn + (outer - streakIn) * t,
                center = c,
                alpha = 0.25f + hash01(i * 9 + 4) * 0.75f,
                style = Stroke(width = maxOf(0.9f * u, 0.6f))
            )
        }
    }

    // Etiqueta: brillo suave del papel, borde fino y sombra interior.
    val lr = r * labelFraction
    drawCircle(
        brush = Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.10f),
            0.5f to Color.Transparent,
            1.0f to Color.Black.copy(alpha = 0.14f),
            start = Offset(c.x - lr, c.y - lr),
            end = Offset(c.x + lr, c.y + lr)
        ),
        radius = lr,
        center = c
    )
    drawCircle(Color.Black.copy(alpha = 0.26f), lr - r * 0.010f, c, style = Stroke(width = r * 0.012f))
    drawCircle(Color(0xFFF4F2EC).copy(alpha = 0.90f), lr, c, style = Stroke(width = maxOf(r * 0.0105f, 0.8f)))

    // Orificio central.
    val hole = r * 0.030f
    drawCircle(Color(0xFF08090B), hole, c)
    drawCircle(Color.White.copy(alpha = 0.24f), hole, c, style = Stroke(width = maxOf(1.2f * u, 0.6f)))
    drawCircle(Color.Black.copy(alpha = 0.7f), hole * 0.45f, c)
}

// ---------------------------------------------------------------------------------------------------------------
// Brazo del tocadiscos
// ---------------------------------------------------------------------------------------------------------------

/**
 * Geometría del brazo, en unidades de radio del disco con el origen en su centro. El pivote queda arriba a la
 * derecha, fuera del disco, como en un tocadiscos real; [phi] es el ángulo del tubo respecto a la vertical hacia
 * abajo, girando hacia la izquierda: -3° es el reposo (brazo aparcado, con la aguja fuera del disco) y valores mayores acercan la aguja al centro.
 */
internal object TonearmGeometry {
    const val PIVOT_X = 1.02f
    const val PIVOT_Y = -0.78f
    const val TUBE = 1.46f
    const val HEAD = 0.18f
    const val HEAD_OFFSET = 24f
    const val REST = -3f

    /** Radios del surco (sobre el radio del disco) donde la aguja empieza y termina la canción. */
    private const val OUTER_RADIUS = 0.93f
    private const val INNER_RADIUS = 0.56f

    /** Posición de la aguja respecto al centro del disco, en radios. */
    fun stylus(phi: Float): Offset {
        val a = phi * DEG
        val tx = PIVOT_X - TUBE * sin(a)
        val ty = PIVOT_Y + TUBE * cos(a)
        val b = (phi - HEAD_OFFSET) * DEG
        return Offset(tx - HEAD * sin(b), ty + HEAD * cos(b))
    }

    private fun solve(radius: Float): Float {
        var best = 0f
        var bestError = Float.MAX_VALUE
        var phi = 0f
        while (phi <= 70f) {
            val p = stylus(phi)
            val error = abs(kotlin.math.sqrt(p.x * p.x + p.y * p.y) - radius)
            if (error < bestError) {
                bestError = error
                best = phi
            }
            phi += 0.1f
        }
        return best
    }

    val phiOuter: Float = solve(OUTER_RADIUS)
    val phiInner: Float = solve(INNER_RADIUS)

    /** Ángulo del brazo cuando la canción va por [fraction] (0 a 1). */
    fun phiAt(fraction: Float): Float = phiOuter + (phiInner - phiOuter) * fraction.coerceIn(0f, 1f)
}

/**
 * Dibuja el tocadiscos: base translúcida, contrapeso, tubo metálico, cojinete, cabezal, cápsula y aguja, con la
 * sombra proyectada sobre el disco. [lift] (0 = apoyada, 1 = levantada) separa la sombra y agranda un poco el brazo.
 */
internal fun DrawScope.drawTonearm(c: Offset, r: Float, phi: Float, lift: Float, scene: VinylScene) {
    val g = TonearmGeometry
    val u = r / 460f
    val light = scene.light
    val pivot = Offset(c.x + g.PIVOT_X * r, c.y + g.PIVOT_Y * r)
    val tube = g.TUBE * r
    val w = 0.050f * r

    val headMain = if (light) Color(0xFFF6F5F0) else Color(0xFF30333A)
    val headEdge = if (light) Color(0xFFCDCBC2) else Color(0xFF15171B)
    val headHi = if (light) Color.White else Color(0xFF5A5E66)
    val metalEdge = Color(0xFF8C929A)
    val metalMid = Color(0xFFC3C8CF)
    val metalHi = Color(0xFFF7F9FB)

    // 1) Base translúcida (pedestal del brazo).
    val capW = 0.46f * r
    val capH = 0.68f * r
    val capTop = Offset(pivot.x - capW / 2f, pivot.y - 0.20f * r)
    val capRadius = CornerRadius(capW / 2f)
    drawRoundRect(
        Color.Black.copy(alpha = if (light) 0.07f else 0.20f),
        capTop + Offset(0.012f * r, 0.022f * r), Size(capW, capH), capRadius
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = if (light) 0.70f else 0.14f), Color.White.copy(alpha = if (light) 0.32f else 0.04f)),
            startY = capTop.y,
            endY = capTop.y + capH
        ),
        topLeft = capTop, size = Size(capW, capH), cornerRadius = capRadius
    )
    drawRoundRect(
        if (light) Color.Black.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.20f),
        capTop, Size(capW, capH), capRadius, style = Stroke(width = maxOf(1.3f * u, 0.8f))
    )

    // 2) Sombra proyectada (se aleja y se suaviza cuando el brazo está levantado).
    val a = phi * DEG
    val b = (phi - g.HEAD_OFFSET) * DEG
    val tubeEnd = Offset(pivot.x - sin(a) * tube, pivot.y + cos(a) * tube)
    val tip = Offset(tubeEnd.x - sin(b) * g.HEAD * r, tubeEnd.y + cos(b) * g.HEAD * r)
    val shadowOffset = Offset(0.030f * r * (1f + lift * 1.3f), 0.050f * r * (1f + lift * 1.3f))
    val shadowAlpha = (if (light) 0.12f else 0.26f) / (1f + 0.7f * lift)
    drawLine(Color.Black.copy(alpha = shadowAlpha * 0.35f), pivot + shadowOffset, tubeEnd + shadowOffset, 2.6f * w, StrokeCap.Round)
    drawLine(Color.Black.copy(alpha = shadowAlpha * 0.55f), pivot + shadowOffset, tubeEnd + shadowOffset, 1.7f * w, StrokeCap.Round)
    drawLine(Color.Black.copy(alpha = shadowAlpha), pivot + shadowOffset, tubeEnd + shadowOffset, 1.05f * w, StrokeCap.Round)
    drawLine(Color.Black.copy(alpha = shadowAlpha * 1.1f), tubeEnd + shadowOffset, tip + shadowOffset, 0.20f * r, StrokeCap.Round)

    // 3) Brazo, en su propio sistema de coordenadas: el eje del tubo apunta hacia abajo desde el pivote.
    val armScale = 1f + 0.025f * lift
    scale(armScale, armScale, pivot) {
        rotate(phi, pivot) {
            val metal = Brush.horizontalGradient(
                0.00f to metalEdge,
                0.28f to metalHi,
                0.55f to metalMid,
                1.00f to metalEdge,
                startX = pivot.x - w / 2f,
                endX = pivot.x + w / 2f
            )

            // Contrapeso con un anillo fino.
            val cwW = 0.19f * r
            val cwH = 0.27f * r
            val cwTop = pivot.y - 0.34f * r
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    0.00f to headEdge,
                    0.28f to headHi,
                    0.62f to headMain,
                    1.00f to headEdge,
                    startX = pivot.x - cwW / 2f,
                    endX = pivot.x + cwW / 2f
                ),
                topLeft = Offset(pivot.x - cwW / 2f, cwTop),
                size = Size(cwW, cwH),
                cornerRadius = CornerRadius(0.035f * r)
            )
            drawLine(
                headEdge.copy(alpha = 0.8f),
                Offset(pivot.x - cwW / 2f, cwTop + cwH * 0.30f),
                Offset(pivot.x + cwW / 2f, cwTop + cwH * 0.30f),
                strokeWidth = maxOf(0.008f * r, 0.8f)
            )

            // Tubo metálico con brillo especular.
            drawRoundRect(
                brush = metal,
                topLeft = Offset(pivot.x - w / 2f, pivot.y - 0.02f * r),
                size = Size(w, tube + 0.02f * r),
                cornerRadius = CornerRadius(w / 2f)
            )
            drawLine(
                Color.White.copy(alpha = 0.65f),
                Offset(pivot.x - w * 0.18f, pivot.y + 0.12f * r),
                Offset(pivot.x - w * 0.18f, pivot.y + tube - 0.06f * r),
                strokeWidth = w * 0.12f,
                cap = StrokeCap.Round
            )

            // Casquillo del cojinete.
            val bw = 0.105f * r
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    0.00f to metalEdge,
                    0.30f to metalHi,
                    0.60f to metalMid,
                    1.00f to metalEdge,
                    startX = pivot.x - bw / 2f,
                    endX = pivot.x + bw / 2f
                ),
                topLeft = Offset(pivot.x - bw / 2f, pivot.y - 0.075f * r),
                size = Size(bw, 0.20f * r),
                cornerRadius = CornerRadius(0.03f * r)
            )

            // Cabezal con lengüeta, cápsula y aguja. Gira un poco respecto al tubo, como en un brazo real.
            val joint = Offset(pivot.x, pivot.y + tube)
            rotate(-g.HEAD_OFFSET, joint) {
                val hw = 0.19f * r
                val top = joint.y - 0.045f * r
                drawRoundRect(
                    headMain,
                    Offset(joint.x - hw / 2f - 0.045f * r, top + 0.030f * r),
                    Size(0.06f * r, 0.034f * r),
                    CornerRadius(0.015f * r)
                )
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        0.00f to headEdge,
                        0.25f to headHi,
                        0.60f to headMain,
                        1.00f to headEdge,
                        startX = joint.x - hw / 2f,
                        endX = joint.x + hw / 2f
                    ),
                    topLeft = Offset(joint.x - hw / 2f, top),
                    size = Size(hw, 0.15f * r),
                    cornerRadius = CornerRadius(0.035f * r)
                )
                drawRoundRect(
                    headHi.copy(alpha = 0.85f),
                    Offset(joint.x - hw / 2f + 0.012f * r, top + 0.008f * r),
                    Size(hw - 0.024f * r, 0.014f * r),
                    CornerRadius(0.007f * r)
                )
                val cw = 0.11f * r
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        0.00f to Color(0xFF111214),
                        0.35f to Color(0xFF4A4D54),
                        1.00f to Color(0xFF0E0F11),
                        startX = joint.x - cw / 2f,
                        endX = joint.x + cw / 2f
                    ),
                    topLeft = Offset(joint.x - cw / 2f, joint.y + 0.05f * r),
                    size = Size(cw, 0.085f * r),
                    cornerRadius = CornerRadius(0.012f * r)
                )
                val tipY = joint.y + g.HEAD * r
                drawLine(
                    Color(0xFFA3A8B0),
                    Offset(joint.x, joint.y + 0.135f * r),
                    Offset(joint.x, tipY),
                    strokeWidth = maxOf(0.014f * r, 1f),
                    cap = StrokeCap.Round
                )
                drawCircle(Color.White.copy(alpha = 0.65f), maxOf(0.005f * r, 0.6f), Offset(joint.x, tipY))
            }
        }
    }

    // 4) Tapa del pivote.
    drawCircle(
        brush = Brush.radialGradient(
            0f to metalHi,
            1f to metalEdge,
            center = pivot - Offset(0.015f * r, 0.015f * r),
            radius = 0.085f * r
        ),
        radius = 0.065f * r,
        center = pivot
    )
    drawCircle(Color(0xFF26282C), 0.020f * r, pivot)
    drawCircle(Color.White.copy(alpha = 0.45f), 0.007f * r, pivot - Offset(0.006f * r, 0.006f * r))
}
