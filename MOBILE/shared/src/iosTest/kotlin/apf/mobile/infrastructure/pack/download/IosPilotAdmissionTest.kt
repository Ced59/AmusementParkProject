package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.pack.local.PackNetwork
import kotlin.test.Test
import kotlin.test.assertEquals

class IosPilotAdmissionTest {
    @Test fun onlySatisfiedUnrestrictedInexpensivePathIsUnmetered() {
        assertEquals(PackNetwork.UNMETERED, classifyIosPilotNetwork(true, false, false, false))
        for (expensive in listOf(false, true)) {
            for (constrained in listOf(false, true)) {
                if (expensive || constrained)
                    assertEquals(PackNetwork.METERED, classifyIosPilotNetwork(true, false, expensive, constrained))
                assertEquals(PackNetwork.UNKNOWN, classifyIosPilotNetwork(false, false, expensive, constrained))
                assertEquals(PackNetwork.OFFLINE, classifyIosPilotNetwork(false, true, expensive, constrained))
                assertEquals(PackNetwork.UNKNOWN, classifyIosPilotNetwork(true, true, expensive, constrained))
            }
        }
    }
}
