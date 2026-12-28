package info.genzj.yaime.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCapsRefreshGuardTest {

    @Test
    fun allowsImmediateRefreshWhenNoKeyIsPressed() {
        val guard = AutoCapsRefreshGuard()
        assertFalse(guard.isKeyPressed)
        assertTrue(guard.tryRunAutoCapsRefresh())
        assertTrue(guard.tryRunDeferredLayoutRefresh())
        assertFalse(guard.hasPendingAutoCapsRefresh)
        assertFalse(guard.hasPendingLayoutRefresh)
    }

    @Test
    fun defersAutoCapsDuringHeldKeyAndFlushesOnceOnRelease() {
        val guard = AutoCapsRefreshGuard()
        var autoCapsFlushes = 0
        var layoutFlushes = 0

        guard.onKeyPressedStateChanged(
            pressed = true,
            onFlushAutoCaps = { autoCapsFlushes++ },
            onFlushLayout = { layoutFlushes++ }
        )
        assertTrue(guard.isKeyPressed)

        // Simulate repeated Backspace deletes + async onUpdateSelection crossing ". "
        assertFalse(guard.tryRunAutoCapsRefresh())
        assertFalse(guard.tryRunAutoCapsRefresh())
        assertFalse(guard.tryRunAutoCapsRefresh())
        assertTrue(guard.hasPendingAutoCapsRefresh)
        assertEquals(0, autoCapsFlushes)
        assertEquals(0, layoutFlushes)

        // Release key -> flushes exactly once
        guard.onKeyPressedStateChanged(
            pressed = false,
            onFlushAutoCaps = { autoCapsFlushes++ },
            onFlushLayout = { layoutFlushes++ }
        )
        assertFalse(guard.isKeyPressed)
        assertFalse(guard.hasPendingAutoCapsRefresh)
        assertEquals(1, autoCapsFlushes)
        assertEquals(0, layoutFlushes)
    }

    @Test
    fun defersLayoutRefreshDuringHeldSpaceAndFlushesOnRelease() {
        val guard = AutoCapsRefreshGuard()
        var autoCapsFlushes = 0
        var layoutFlushes = 0

        guard.onKeyPressedStateChanged(
            pressed = true,
            onFlushAutoCaps = { autoCapsFlushes++ },
            onFlushLayout = { layoutFlushes++ }
        )

        // Simulate single-shift consumption on 1st Space repeat while Space stays held
        assertFalse(guard.tryRunDeferredLayoutRefresh())
        assertFalse(guard.tryRunAutoCapsRefresh())
        assertTrue(guard.hasPendingLayoutRefresh)
        assertTrue(guard.hasPendingAutoCapsRefresh)

        guard.onKeyPressedStateChanged(
            pressed = false,
            onFlushAutoCaps = { autoCapsFlushes++ },
            onFlushLayout = { layoutFlushes++ }
        )
        assertEquals(1, autoCapsFlushes)
        assertEquals(1, layoutFlushes)
        assertFalse(guard.hasPendingAutoCapsRefresh)
        assertFalse(guard.hasPendingLayoutRefresh)
    }

    @Test
    fun resetClearsStateWithoutTriggeringFlushCallbacks() {
        val guard = AutoCapsRefreshGuard()
        var autoCapsFlushes = 0
        var layoutFlushes = 0

        guard.onKeyPressedStateChanged(true, { autoCapsFlushes++ }, { layoutFlushes++ })
        assertFalse(guard.tryRunAutoCapsRefresh())
        assertFalse(guard.tryRunDeferredLayoutRefresh())

        guard.reset()
        assertFalse(guard.isKeyPressed)
        assertFalse(guard.hasPendingAutoCapsRefresh)
        assertFalse(guard.hasPendingLayoutRefresh)

        // Subsequent release notification after reset is a no-op
        guard.onKeyPressedStateChanged(false, { autoCapsFlushes++ }, { layoutFlushes++ })
        assertEquals(0, autoCapsFlushes)
        assertEquals(0, layoutFlushes)
    }
}
