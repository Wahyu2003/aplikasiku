package com.skyzn.notihistory.modern

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CaptureGateTest {
    @Test fun queuedEventsFromPriorPolicyAreRejected()=runBlocking {
        val before=CaptureGate.generation
        var writes=0
        CaptureGate.record(before){writes++}
        CaptureGate.mutate{}
        CaptureGate.record(before){writes++}
        CaptureGate.record(CaptureGate.generation){writes++}
        assertEquals(2,writes)
    }
}
