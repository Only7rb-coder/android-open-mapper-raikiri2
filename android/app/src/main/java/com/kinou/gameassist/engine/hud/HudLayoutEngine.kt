package com.kinou.gameassist.engine.hud

import com.kinou.gameassist.data.model.ButtonConfig
import com.kinou.gameassist.data.model.GameProfile
import com.kinou.gameassist.data.model.deepCopy
import kotlin.math.hypot

/** Deterministic layout operations for the normalized coordinates stored in GameProfile. */
object HudLayoutEngine {
    enum class Style { BLACK_LABEL, COMPETITIVE, PRECISION, MINIMAL, CLAW, SYMMETRIC }

    data class ScreenSize(val widthPx: Int, val heightPx: Int) {
        init { require(widthPx > 0 && heightPx > 0) { "Screen dimensions must be positive" } }
    }

    data class Issue(val firstId: String, val secondId: String, val overlap: Float)
    data class Optimization(val profile: GameProfile, val movedButtonIds: List<String>, val remainingIssues: List<Issue>)

    private data class Point(val x: Float, val y: Float)
    private data class Circle(val id: String, val x: Float, val y: Float, val radius: Float)

    /** Repositions existing mapped buttons while preserving assignments and all non-layout settings. */
    fun generate(source: GameProfile, style: Style): GameProfile {
        val result = source.deepCopy()
        val anchors = anchors(style)
        result.buttons.forEachIndexed { index, button ->
            val point = anchors[index % anchors.size]
            val cycle = index / anchors.size
            val row = cycle + 1
            button.x = (point.x + if (cycle % 2 == 0) 0f else 0.025f).coerceIn(0.05f, 0.95f)
            button.y = (point.y + row * 0.07f).coerceIn(0.08f, 0.92f)
        }
        when (style) {
            Style.SYMMETRIC -> {
                result.joystick.centerX = 0.20f
                result.camera.rectX1 = 0.52f; result.camera.rectX2 = 0.98f
            }
            Style.CLAW -> {
                result.joystick.centerX = 0.17f; result.joystick.centerY = 0.75f
                result.camera.rectY1 = 0.10f; result.camera.rectY2 = 0.82f
            }
            Style.PRECISION -> result.buttons.forEach { it.radius = (it.radius * 0.82f).coerceIn(0.02f, 0.12f) }
            Style.MINIMAL -> result.buttons.forEach { it.radius = (it.radius * 0.90f).coerceIn(0.02f, 0.12f) }
            else -> Unit
        }
        return result
    }

    /** Rescales pixel-equivalent positions and radii between known display sizes. */
    fun adapt(source: GameProfile, from: ScreenSize, to: ScreenSize): GameProfile {
        val result = source.deepCopy()
        fun x(value: Float) = (value * from.widthPx / to.widthPx).coerceIn(0f, 1f)
        fun y(value: Float) = (value * from.heightPx / to.heightPx).coerceIn(0f, 1f)
        fun radius(value: Float) = (value * from.heightPx / to.heightPx).coerceIn(0.01f, 0.5f)
        result.buttons.forEach { it.x = x(it.x); it.y = y(it.y); it.radius = radius(it.radius) }
        result.joystick.centerX = x(result.joystick.centerX)
        result.joystick.centerY = y(result.joystick.centerY)
        result.joystick.radius = radius(result.joystick.radius)
        result.camera.rectX1 = x(result.camera.rectX1); result.camera.rectX2 = x(result.camera.rectX2)
        result.camera.rectY1 = y(result.camera.rectY1); result.camera.rectY2 = y(result.camera.rectY2)
        result.camera.joystickRadius = radius(result.camera.joystickRadius)
        return result
    }

    /** Detects actual button-button and button-control-region overlaps on normalized profile data. */
    fun validate(profile: GameProfile, safeMargin: Float = 0.02f): List<Issue> {
        val circles = circles(profile)
        val issues = mutableListOf<Issue>()
        profile.buttons.forEach { button ->
            if (button.x - button.radius < safeMargin || button.x + button.radius > 1f - safeMargin ||
                button.y - button.radius < safeMargin || button.y + button.radius > 1f - safeMargin
            ) issues += Issue(button.id, "safe-area", safeMargin)
        }
        for (i in circles.indices) for (j in i + 1 until circles.size) {
            val a = circles[i]; val b = circles[j]
            val overlap = a.radius + b.radius - hypot(a.x - b.x, a.y - b.y)
            if (overlap > 0f) issues += Issue(a.id, b.id, overlap)
        }
        return issues
    }

    /** Makes a copied profile and moves buttons to the nearest safe grid point, never mutating source. */
    fun optimize(source: GameProfile, safeMargin: Float = 0.03f): Optimization {
        val result = source.deepCopy()
        val moved = mutableListOf<String>()
        val fixed = mutableListOf<Circle>()
        if (result.joystick.enabled) fixed += Circle("joystick", result.joystick.centerX, result.joystick.centerY, result.joystick.radius)
        if (result.camera.enabled && result.camera.mode == com.kinou.gameassist.data.model.CameraMode.JOYSTICK) {
            fixed += Circle("camera", (result.camera.rectX1 + result.camera.rectX2) / 2f,
                (result.camera.rectY1 + result.camera.rectY2) / 2f, result.camera.joystickRadius)
        }
        val grid = (1..9).flatMap { row -> (1..9).map { col -> Point(col / 10f, row / 10f) } }
        result.buttons.forEach { button ->
            val radius = button.radius.coerceIn(0.02f, 0.12f)
            val conflicts = { x: Float, y: Float -> fixed.any { hypot(x - it.x, y - it.y) < radius + it.radius + safeMargin } }
            val outsideSafeArea = { x: Float, y: Float ->
                x - radius < safeMargin || x + radius > 1f - safeMargin ||
                    y - radius < safeMargin || y + radius > 1f - safeMargin
            }
            if (conflicts(button.x, button.y) || outsideSafeArea(button.x, button.y)) {
                val destination = grid.asSequence()
                    .filter { it.x >= safeMargin + radius && it.x <= 1f - safeMargin - radius && it.y >= safeMargin + radius && it.y <= 1f - safeMargin - radius }
                    .filterNot { conflicts(it.x, it.y) }
                    .minByOrNull { hypot(button.x - it.x, button.y - it.y) }
                if (destination != null) {
                    button.x = destination.x; button.y = destination.y
                    fixed += Circle(button.id, button.x, button.y, radius)
                    moved += button.id
                } else fixed += Circle(button.id, button.x, button.y, radius)
            } else fixed += Circle(button.id, button.x, button.y, radius)
        }
        return Optimization(result, moved, validate(result, safeMargin))
    }

    private fun circles(profile: GameProfile): List<Circle> = buildList {
        if (profile.joystick.enabled) add(Circle("joystick", profile.joystick.centerX, profile.joystick.centerY, profile.joystick.radius))
        if (profile.camera.enabled && profile.camera.mode == com.kinou.gameassist.data.model.CameraMode.JOYSTICK)
            add(Circle("camera", (profile.camera.rectX1 + profile.camera.rectX2) / 2f,
                (profile.camera.rectY1 + profile.camera.rectY2) / 2f, profile.camera.joystickRadius))
        profile.buttons.forEach { add(Circle(it.id, it.x, it.y, it.radius)) }
    }

    private fun anchors(style: Style): List<Point> = when (style) {
        Style.BLACK_LABEL -> listOf(Point(.78f,.70f),Point(.89f,.60f),Point(.90f,.81f),Point(.76f,.48f),Point(.65f,.74f),Point(.69f,.55f))
        Style.COMPETITIVE -> listOf(Point(.82f,.70f),Point(.92f,.55f),Point(.92f,.82f),Point(.78f,.43f),Point(.68f,.72f),Point(.68f,.50f))
        Style.PRECISION -> listOf(Point(.75f,.69f),Point(.88f,.60f),Point(.90f,.80f),Point(.76f,.48f),Point(.64f,.75f),Point(.66f,.54f))
        Style.MINIMAL -> listOf(Point(.87f,.71f),Point(.93f,.58f),Point(.92f,.84f),Point(.78f,.49f))
        Style.CLAW -> listOf(Point(.72f,.67f),Point(.87f,.55f),Point(.92f,.76f),Point(.78f,.43f),Point(.65f,.49f),Point(.62f,.82f))
        Style.SYMMETRIC -> listOf(Point(.76f,.70f),Point(.87f,.59f),Point(.87f,.81f),Point(.74f,.48f),Point(.63f,.70f),Point(.63f,.50f))
    }
}
