package fr.hydroscope.app

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CrashRecorderTest {
    @Test fun reportContainsVersionAndCause() {
        val r = CrashRecorder.report(Thread.currentThread(), IllegalStateException("cause de test"))
        assertTrue(r.startsWith("HydroScope "))
        assertTrue(r.contains("IllegalStateException: cause de test"))
    }
}
