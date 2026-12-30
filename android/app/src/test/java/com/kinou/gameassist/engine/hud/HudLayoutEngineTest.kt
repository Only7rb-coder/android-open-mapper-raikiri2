package com.kinou.gameassist.engine.hud

import com.kinou.gameassist.data.model.ButtonConfig
import com.kinou.gameassist.data.model.GameProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HudLayoutEngineTest {
    private fun profile() = GameProfile(
        id = "profile-1", name = "Test",
        buttons = mutableListOf(
            ButtonConfig("fire", "Fire", "BUTTON_R1", .2f, .2f),
            ButtonConfig("jump", "Jump", "BUTTON_A", .2f, .2f)
        )
    )

    @Test fun generationIsDeterministicAndPreservesAssignmentsAndSource() {
        val original = profile()
        val first = HudLayoutEngine.generate(original, HudLayoutEngine.Style.COMPETITIVE)
        val second = HudLayoutEngine.generate(original, HudLayoutEngine.Style.COMPETITIVE)
        assertEquals(first.buttons, second.buttons)
        assertEquals("BUTTON_R1", first.buttons[0].gamepadButton)
        assertEquals(.2f, original.buttons[0].x, 0f)
        assertNotEquals(original.buttons[0].x, first.buttons[0].x)
    }

    @Test fun templatesProduceDistinctCoordinates() {
        val black = HudLayoutEngine.generate(profile(), HudLayoutEngine.Style.BLACK_LABEL)
        val claw = HudLayoutEngine.generate(profile(), HudLayoutEngine.Style.CLAW)
        assertNotEquals(black.buttons.map { it.x to it.y }, claw.buttons.map { it.x to it.y })
    }

    @Test fun adaptationPreservesPixelEquivalentPosition() {
        val source = profile()
        source.buttons[0].x = .5f; source.buttons[0].y = .5f; source.buttons[0].radius = .1f
        val adapted = HudLayoutEngine.adapt(source, HudLayoutEngine.ScreenSize(1000, 1000), HudLayoutEngine.ScreenSize(2000, 500))
        assertEquals(.25f, adapted.buttons[0].x, .0001f)
        assertEquals(1f, adapted.buttons[0].y, .0001f)
        assertEquals(.2f, adapted.buttons[0].radius, .0001f)
    }

    @Test fun optimizerMovesOverlappingControlsAndLeavesSourceUntouched() {
        val source = profile()
        source.joystick.centerX = .2f; source.joystick.centerY = .2f; source.joystick.radius = .14f
        val result = HudLayoutEngine.optimize(source)
        assertTrue(result.movedButtonIds.isNotEmpty())
        assertEquals(.2f, source.buttons.first().x, 0f)
        assertTrue(result.profile.buttons.first().x != source.buttons.first().x || result.profile.buttons.first().y != source.buttons.first().y)
    }
}
