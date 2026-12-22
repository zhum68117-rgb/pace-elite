package com.pace.elite

import org.junit.Assert.*
import org.junit.Test

class PaceBackBridgeTest {
    private class Fixture {
        var time = 10_000L
        val bridge = PaceBackBridge { time }
        var begins = 0
        var finishes = 0
        var cancels = 0
        var lastProgress = -1f
        init {
            bridge.onBegin = { begins++ }
            bridge.onProgress = { lastProgress = it }
            bridge.onCancel = { cancels++ }
            bridge.onFinish = { finishes++ }
        }
    }

    @Test fun colorOsStartWithoutProgressHandsOverToEdgeFallback() {
        val f = Fixture()
        f.bridge.nativeStart()
        f.time += 16
        // ColorOS calls onBackStarted but never onBackProgressed: the raw edge swipe takes over.
        assertTrue(f.bridge.fallbackStart())
        f.bridge.fallbackProgress(.42f)
        assertEquals(.42f, f.lastProgress, 0.0001f)
        f.bridge.fallbackFinish()
        f.time += 32
        f.bridge.nativeInvoked() // delayed system callback must not pop a second time
        assertEquals(1, f.finishes)
        assertEquals(0, f.cancels)
        assertEquals(1, f.begins)
    }

    @Test fun stockNativeProgressPreventsFallbackTakeover() {
        val f = Fixture()
        f.bridge.nativeStart()
        f.bridge.nativeProgress(.25f)
        assertFalse(f.bridge.fallbackStart())
        f.bridge.nativeInvoked()
        assertEquals(1, f.finishes)
        assertEquals(0, f.cancels)
    }

    @Test fun fallbackWorksWhenSystemSendsNoCallbacksUntilInvoke() {
        val f = Fixture()
        assertTrue(f.bridge.fallbackStart())
        f.bridge.fallbackProgress(.5f)
        f.bridge.fallbackFinish()
        f.time += 40
        f.bridge.nativeInvoked()
        assertEquals(1, f.finishes)
        assertEquals(1, f.begins)
    }

    @Test fun cancelledFallbackFollowedBySystemCommitStillGoesBackOnce() {
        val f = Fixture()
        f.bridge.nativeStart()
        assertTrue(f.bridge.fallbackStart())
        f.bridge.fallbackProgress(.1f)
        f.bridge.fallbackCancel()
        assertEquals(1, f.cancels)
        f.time += 60
        f.bridge.nativeInvoked()
        assertEquals(1, f.finishes)
    }

    @Test fun directHardwareOrThreeButtonBackStillInvokes() {
        val f = Fixture()
        f.bridge.nativeInvoked()
        assertEquals(1, f.begins)
        assertEquals(1, f.finishes)
    }

    @Test fun nativeProgressAfterFallbackStartRetainsSingleSession() {
        val f = Fixture()
        assertTrue(f.bridge.fallbackStart())
        f.bridge.nativeStart()
        f.bridge.nativeProgress(.3f)
        assertEquals(.3f, f.lastProgress, 0.0001f)
        f.bridge.nativeInvoked()
        f.bridge.fallbackCancel() // local stream ending now is a no-op
        assertEquals(1, f.finishes)
        assertEquals(0, f.cancels)
        assertEquals(1, f.begins)
    }

    @Test fun nativeCancelCancelsOnce() {
        val f = Fixture()
        f.bridge.nativeStart()
        f.bridge.nativeCancel()
        f.bridge.nativeInvoked() // direct invoke after a real cancel? treated as a fresh direct back only after cancel
        assertEquals(1, f.cancels)
    }
}
