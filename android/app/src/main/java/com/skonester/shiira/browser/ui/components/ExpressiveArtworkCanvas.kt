package com.skonester.shiira.browser.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.ShiiraSimpleThemeMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws ONE large, balanced, sculptural floral & fluid composition in the virtual coordinate
 * space of the ENTIRE card group (`0..width` x `0..groupHeight`), translated by `-rowOffsetY`
 * for each row so shapes flow continuously out of one card and pick up seamlessly inside
 * the next 2-3 cards across left, center-diagonal, and right regions.
 */
fun DrawScope.drawSpanningGroupArtwork(
    rowIndex: Int,
    totalRows: Int,
    primaryPastel: ShiiraPastelPair,
    secondaryPastel: ShiiraPastelPair,
    artSeed: Int,
    isDark: Boolean,
    rowGapDp: Dp = 2.dp
) {
    if (ShiiraSimpleThemeMode.isActive) return
    val safeTotal = totalRows.coerceAtLeast(1)
    val safeIndex = rowIndex.coerceIn(0, safeTotal - 1)
    val gapPx = rowGapDp.toPx()
    val rowPitch = size.height + gapPx
    val groupHeight = safeTotal * size.height + (safeTotal - 1) * gapPx
    val offsetY = safeIndex * rowPitch
    val w = size.width
    val flip = (abs(artSeed) % 2 == 1)

    fun fx(ratio: Float): Float = if (flip) w * (1f - ratio) else w * ratio

    // Refined, low-contrast translucent palette so large spanning art feels like silky etched glass
    val primaryFill = if (isDark) {
        primaryPastel.container.copy(alpha = 0.095f)
    } else {
        primaryPastel.container.copy(alpha = 0.68f)
    }
    val secondaryFill = if (isDark) {
        secondaryPastel.container.copy(alpha = 0.072f)
    } else {
        secondaryPastel.container.copy(alpha = 0.52f)
    }
    val softWashStart = if (isDark) {
        primaryPastel.container.copy(alpha = 0.045f)
    } else {
        primaryPastel.container.copy(alpha = 0.30f)
    }
    val softWashEnd = if (isDark) {
        secondaryPastel.container.copy(alpha = 0.040f)
    } else {
        secondaryPastel.container.copy(alpha = 0.24f)
    }
    val primaryStroke = if (isDark) {
        primaryPastel.container.copy(alpha = 0.16f)
    } else {
        primaryPastel.onContainer.copy(alpha = 0.085f)
    }
    val secondaryStroke = if (isDark) {
        secondaryPastel.container.copy(alpha = 0.13f)
    } else {
        secondaryPastel.onContainer.copy(alpha = 0.075f)
    }
    val pistilFill = if (isDark) {
        primaryPastel.container.copy(alpha = 0.14f)
    } else {
        primaryPastel.onContainer.copy(alpha = 0.07f)
    }

    drawContext.canvas.save()
    drawContext.canvas.translate(0f, -offsetY)

    // Subtle full-group diagonal ambient wash so the card stack feels unified
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(softWashStart, Color.Transparent, softWashEnd),
            start = Offset(fx(0f), 0f),
            end = Offset(fx(1f), groupHeight)
        ),
        topLeft = Offset.Zero,
        size = Size(w, groupHeight)
    )

    val variant = abs(artSeed) % 3

    when {
        safeTotal == 1 -> {
            // Standalone card: soft curved fluid wave hugging one side + gentle corner bloom on the other
            val sideWave = buildSoftEdgeFluidWave(
                width = w,
                startY = -groupHeight * 0.12f,
                endY = groupHeight * 1.12f,
                depthRatio = 0.34f,
                fromLeft = !flip
            )
            drawPath(path = sideWave, color = secondaryFill)

            val cx = fx(0.91f)
            val cy = groupHeight * 0.58f
            val bloom = buildPolarFlowerPath(
                cx = cx,
                cy = cy,
                baseRadius = 42.dp.toPx(),
                amplitude = 6.5.dp.toPx(),
                petals = if (variant == 0) 12 else 8,
                phaseRad = 0.2f
            )
            drawPath(path = bloom, color = primaryFill)
            drawPath(path = bloom, color = primaryStroke, style = Stroke(width = 1.dp.toPx()))
        }

        safeTotal == 2 -> {
            // 2-card group: smooth organic fluid curve flowing smoothly across BOTH cards on one side
            // + ONE large sculptural bloom straddling the seam between Card 0 and Card 1 on the other side
            val fluidWave = buildSoftEdgeFluidWave(
                width = w,
                startY = groupHeight * 0.04f,
                endY = groupHeight * 1.02f,
                depthRatio = 0.38f,
                fromLeft = !flip
            )
            drawPath(path = fluidWave, color = secondaryFill)
            drawPath(path = fluidWave, color = secondaryStroke, style = Stroke(width = 0.9.dp.toPx()))

            val bloomCx = fx(0.89f)
            val bloomCy = groupHeight * 0.50f
            val bloom = buildPolarFlowerPath(
                cx = bloomCx,
                cy = bloomCy,
                baseRadius = 66.dp.toPx(),
                amplitude = 10.dp.toPx(),
                petals = if (variant == 1) 8 else 12,
                phaseRad = 0.15f
            )
            drawPath(path = bloom, color = primaryFill)
            drawPath(path = bloom, color = primaryStroke, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(color = pistilFill, radius = 14.dp.toPx(), center = Offset(bloomCx, bloomCy))
        }

        safeTotal <= 4 -> {
            // 3-4 card group: Smooth organic fluid blob + curved wave across Cards 0-1 on one side,
            // and ONE large bloom + hugging fluid arc across Cards 2-3 on the opposite side
            val topFluidWave = buildSoftEdgeFluidWave(
                width = w,
                startY = -groupHeight * 0.04f,
                endY = groupHeight * 0.54f,
                depthRatio = 0.40f,
                fromLeft = !flip
            )
            drawPath(path = topFluidWave, color = secondaryFill)

            val topCx = fx(0.09f)
            val topCy = groupHeight * 0.24f
            val topShape = if (variant == 2) {
                buildPolarFlowerPath(
                    cx = topCx,
                    cy = topCy,
                    baseRadius = 64.dp.toPx(),
                    amplitude = 16.dp.toPx(),
                    petals = 4,
                    phaseRad = (PI / 4.0).toFloat()
                )
            } else {
                buildOrganicFluidBlobPath(
                    cx = topCx,
                    cy = topCy,
                    baseRadius = 66.dp.toPx(),
                    wobble1 = 13.dp.toPx(),
                    wobble2 = 8.dp.toPx(),
                    phaseRad = 0.45f
                )
            }
            drawPath(path = topShape, color = secondaryFill)
            drawPath(path = topShape, color = secondaryStroke, style = Stroke(width = 1.dp.toPx()))

            // Smooth opposite-side fluid arc + large bloom straddling the lower 2 cards
            val botFluidWave = buildSoftEdgeFluidWave(
                width = w,
                startY = groupHeight * 0.46f,
                endY = groupHeight * 1.04f,
                depthRatio = 0.36f,
                fromLeft = flip
            )
            drawPath(path = botFluidWave, color = secondaryFill.copy(alpha = secondaryFill.alpha * 0.8f))

            val botCx = fx(0.89f)
            val botCy = groupHeight * 0.76f
            val botBloom = buildPolarFlowerPath(
                cx = botCx,
                cy = botCy,
                baseRadius = 78.dp.toPx(),
                amplitude = 12.dp.toPx(),
                petals = if (variant == 1) 8 else 12,
                phaseRad = 0.25f
            )
            drawPath(path = botBloom, color = primaryFill)
            drawPath(path = botBloom, color = primaryStroke, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(
                color = pistilFill,
                radius = 16.dp.toPx(),
                center = Offset(botCx, botCy),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        else -> {
            // 5-8 card group: Balanced left & right organic fluid curves + spanning flowers across pairs of cards
            val topRightWave = buildSoftEdgeFluidWave(
                width = w,
                startY = -groupHeight * 0.02f,
                endY = groupHeight * 0.34f,
                depthRatio = 0.36f,
                fromLeft = flip
            )
            drawPath(path = topRightWave, color = secondaryFill.copy(alpha = secondaryFill.alpha * 0.78f))

            val topCx = fx(0.90f)
            val topCy = groupHeight * 0.16f
            val topBloom = buildPolarFlowerPath(
                cx = topCx,
                cy = topCy,
                baseRadius = 76.dp.toPx(),
                amplitude = 11.dp.toPx(),
                petals = 12,
                phaseRad = 0.1f
            )
            drawPath(path = topBloom, color = primaryFill)
            drawPath(path = topBloom, color = primaryStroke, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(color = pistilFill, radius = 15.dp.toPx(), center = Offset(topCx, topCy))

            // Mid-opposite smooth fluid wave + organic clover spanning Cards 2-4
            val midWave = buildSoftEdgeFluidWave(
                width = w,
                startY = groupHeight * 0.30f,
                endY = groupHeight * 0.70f,
                depthRatio = 0.42f,
                fromLeft = !flip
            )
            drawPath(path = midWave, color = secondaryFill)

            val midCx = fx(0.08f)
            val midCy = groupHeight * 0.49f
            val midClover = buildPolarFlowerPath(
                cx = midCx,
                cy = midCy,
                baseRadius = 70.dp.toPx(),
                amplitude = 17.dp.toPx(),
                petals = 4,
                phaseRad = (PI / 4.0).toFloat()
            )
            drawPath(path = midClover, color = secondaryFill)
            drawPath(path = midClover, color = secondaryStroke, style = Stroke(width = 1.1.dp.toPx()))

            // Lower sweeping lotus bloom + smooth fluid curve spanning the final 2-3 cards
            val lowWave = buildSoftEdgeFluidWave(
                width = w,
                startY = groupHeight * 0.64f,
                endY = groupHeight * 1.04f,
                depthRatio = 0.35f,
                fromLeft = flip
            )
            drawPath(path = lowWave, color = secondaryFill.copy(alpha = secondaryFill.alpha * 0.75f))

            val lowCx = fx(0.88f)
            val lowCy = groupHeight * 0.81f
            val lowLotus = buildPolarFlowerPath(
                cx = lowCx,
                cy = lowCy,
                baseRadius = 82.dp.toPx(),
                amplitude = 16.dp.toPx(),
                petals = 8,
                phaseRad = (PI / 8.0).toFloat()
            )
            drawPath(path = lowLotus, color = primaryFill)
            drawPath(path = lowLotus, color = primaryStroke, style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(color = pistilFill, radius = 16.dp.toPx(), center = Offset(lowCx, lowCy))
        }
    }

    drawContext.canvas.restore()
}

/**
 * Draws the shared ambient pastel canvas atmosphere (top gradient wash + large calm floral &
 * fluid canvas watermarks on both left and right sides) used by BOTH Main Settings and ALL
 * Settings Sub-Screens for a 100% cohesive look in Light and Dark themes.
 */
fun DrawScope.drawAmbientSettingsCanvas(
    isDark: Boolean,
    primaryPastel: ShiiraPastelPair = ShiiraPastelPalette.Purple,
    includeTopGradientWash: Boolean = true,
    accentContainerColor: Color? = null,
    accentCompanionColor: Color? = null
) {
    if (ShiiraSimpleThemeMode.isActive) {
        drawSimpleAmbientCanvas(isDark = isDark, includeTopGradientWash = includeTopGradientWash)
        return
    }
    val companion = companionPastelPair(primaryPastel)
    val resolvedPrimary = accentContainerColor ?: primaryPastel.container
    val resolvedCompanion = accentCompanionColor ?: companion.container

    val topBlossomColor = if (isDark) {
        resolvedPrimary.copy(alpha = 0.055f)
    } else {
        resolvedPrimary.copy(alpha = 0.24f)
    }
    val midFluidColor = if (isDark) {
        resolvedCompanion.copy(alpha = 0.06f)
    } else {
        resolvedCompanion.copy(alpha = 0.30f)
    }
    val bottomBlossomColor = if (isDark) {
        resolvedPrimary.copy(alpha = 0.06f)
    } else {
        resolvedPrimary.copy(alpha = 0.30f)
    }

    if (includeTopGradientWash) {
        // Placed well below the status bar and top header pill so the top of the screen
        // remains a single continuous uniform canvas surface with zero seam.
        drawPath(
            path = buildPolarFlowerPath(
                cx = size.width * 0.92f,
                cy = 210.dp.toPx(),
                baseRadius = 88.dp.toPx(),
                amplitude = 13.dp.toPx(),
                petals = 12,
                phaseRad = 0.15f
            ),
            color = topBlossomColor
        )
    }

    // Large calm mid-left organic fluid bloom
    drawPath(
        path = buildOrganicFluidBlobPath(
            cx = size.width * 0.04f,
            cy = size.height * 0.48f,
            baseRadius = 116.dp.toPx(),
            wobble1 = 20.dp.toPx(),
            wobble2 = 12.dp.toPx(),
            phaseRad = 0.6f
        ),
        color = midFluidColor
    )

    // Large calm bottom-right 8-petal lotus
    drawPath(
        path = buildPolarFlowerPath(
            cx = size.width * 0.90f,
            cy = size.height * 0.84f,
            baseRadius = 98.dp.toPx(),
            amplitude = 19.dp.toPx(),
            petals = 8,
            phaseRad = 0.35f
        ),
        color = bottomBlossomColor
    )
}

private val flowerPathCache = object : LinkedHashMap<String, Path>(96, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Path>?): Boolean = size > 96
}

private val blobPathCache = object : LinkedHashMap<String, Path>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Path>?): Boolean = size > 64
}

private val fluidWaveCache = object : LinkedHashMap<String, Path>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Path>?): Boolean = size > 64
}

fun buildPolarFlowerPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    amplitude: Float,
    petals: Int,
    phaseRad: Float
): Path {
    val key = "${cx.toInt()}_${cy.toInt()}_${baseRadius.toInt()}_${amplitude.toInt()}_${petals}_${(phaseRad * 100).toInt()}"
    synchronized(flowerPathCache) {
        flowerPathCache[key]?.let { return it }
    }
    val path = Path()
    val steps = 64
    for (i in 0 until steps) {
        val theta = (i.toDouble() / steps) * 2.0 * PI
        val r = baseRadius + amplitude * cos(petals * theta + phaseRad).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) {
            path.moveTo(x, y)
        } else {
            path.lineTo(x, y)
        }
    }
    path.close()
    synchronized(flowerPathCache) {
        flowerPathCache[key] = path
    }
    return path
}

fun buildOrganicFluidBlobPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    wobble1: Float,
    wobble2: Float,
    phaseRad: Float
): Path {
    val key = "${cx.toInt()}_${cy.toInt()}_${baseRadius.toInt()}_${wobble1.toInt()}_${wobble2.toInt()}_${(phaseRad * 100).toInt()}"
    synchronized(blobPathCache) {
        blobPathCache[key]?.let { return it }
    }
    val path = Path()
    val steps = 56
    for (i in 0 until steps) {
        val theta = (i.toDouble() / steps) * 2.0 * PI
        val r = baseRadius +
            wobble1 * sin(3.0 * theta + phaseRad).toFloat() +
            wobble2 * cos(5.0 * theta - phaseRad).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) {
            path.moveTo(x, y)
        } else {
            path.lineTo(x, y)
        }
    }
    path.close()
    synchronized(blobPathCache) {
        blobPathCache[key] = path
    }
    return path
}

/**
 * Soft organic fluid wave hugging the left or right edge across 2+ cards with curved S-contours
 * (no harsh straight-edged diagonal rectangles).
 */
private fun buildSoftEdgeFluidWave(
    width: Float,
    startY: Float,
    endY: Float,
    depthRatio: Float,
    fromLeft: Boolean
): Path {
    val key = "${width.toInt()}_${startY.toInt()}_${endY.toInt()}_${(depthRatio * 100).toInt()}_$fromLeft"
    synchronized(fluidWaveCache) {
        fluidWaveCache[key]?.let { return it }
    }
    val span = (endY - startY).coerceAtLeast(1f)
    val midY = startY + span * 0.52f
    val edgeX = if (fromLeft) 0f else width
    val reachPrimary = if (fromLeft) width * depthRatio else width * (1f - depthRatio)
    val reachSecondary = if (fromLeft) width * (depthRatio * 0.62f) else width * (1f - depthRatio * 0.62f)

    val path = Path().apply {
        moveTo(edgeX, startY)
        cubicTo(
            reachSecondary, startY + span * 0.14f,
            reachPrimary, startY + span * 0.34f,
            reachPrimary * 0.92f + edgeX * 0.08f, midY
        )
        cubicTo(
            reachPrimary * 0.78f + edgeX * 0.22f, startY + span * 0.72f,
            reachSecondary, startY + span * 0.88f,
            edgeX, endY
        )
        close()
    }
    synchronized(fluidWaveCache) {
        fluidWaveCache[key] = path
    }
    return path
}

/**
 * Refined modern minimalist background cover for **Shiira Simple**:
 * soft top radial atmospheric glow, subtle precision dot-matrix fading down the hero zone,
 * and a whisper-light diagonal sheen band so the homepage & settings feel crisp and layered
 * without floral artwork.
 */
private fun DrawScope.drawSimpleAmbientCanvas(
    isDark: Boolean,
    includeTopGradientWash: Boolean
) {
    val primaryGlow = ShiiraSimpleThemeMode.primaryGlowColor
    val secondaryGlow = ShiiraSimpleThemeMode.secondaryGlowColor

    if (includeTopGradientWash) {
        // Soft top-center hero aura behind the status bar, header & wordmark
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = if (isDark) 0.16f else 0.105f),
                    secondaryGlow.copy(alpha = if (isDark) 0.06f else 0.045f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.5f, 36.dp.toPx()),
                radius = (size.width * 0.95f).coerceAtLeast(240.dp.toPx())
            )
        )

        // Subtle side atmospheric depth near top-right corner
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryGlow.copy(alpha = if (isDark) 0.09f else 0.07f),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.92f, 130.dp.toPx()),
                radius = 190.dp.toPx()
            ),
            radius = 190.dp.toPx(),
            center = Offset(size.width * 0.92f, 130.dp.toPx())
        )

        // Architectural precision dot-matrix in top hero area with smooth vertical fade
        val spacing = 22.dp.toPx()
        val dotRadius = 1.15.dp.toPx()
        val maxDotY = 270.dp.toPx().coerceAtMost(size.height * 0.45f)
        val dotBaseColor = ShiiraSimpleThemeMode.dotColor
        val maxAlpha = if (isDark) 0.11f else 0.075f
        var y = spacing * 0.6f
        while (y < maxDotY) {
            val fade = (1f - (y / maxDotY)).coerceIn(0f, 1f)
            val alpha = maxAlpha * fade * fade
            if (alpha > 0.008f) {
                var x = spacing * 0.6f
                while (x < size.width) {
                    drawCircle(
                        color = dotBaseColor.copy(alpha = alpha),
                        radius = dotRadius,
                        center = Offset(x, y)
                    )
                    x += spacing
                }
            }
            y += spacing
        }
    }

    // Whisper-light diagonal sheen band across lower canvas for subtle dimensionality
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                primaryGlow.copy(alpha = if (isDark) 0.035f else 0.025f),
                Color.Transparent
            ),
            start = Offset(0f, size.height * 0.35f),
            end = Offset(size.width, size.height * 0.85f)
        )
    )
}


