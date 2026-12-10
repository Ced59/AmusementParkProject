package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.pack.local.PackNetwork
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidPilotAdmissionTest {
    @Test fun onlyStableValidatedUnmeteredNetworkIsUnmetered() {
        assertEquals(PackNetwork.UNMETERED, classifyPilotNetwork(true, true, true, true))
        assertEquals(PackNetwork.METERED, classifyPilotNetwork(true, true, false, true))
        assertEquals(PackNetwork.OFFLINE, classifyPilotNetwork(false, false, null, true))
        for (metered in listOf(null, false, true)) {
            assertEquals(PackNetwork.UNKNOWN, classifyPilotNetwork(true, false, metered, true))
            assertEquals(PackNetwork.UNKNOWN, classifyPilotNetwork(true, true, metered, false))
        }
        assertEquals(PackNetwork.UNKNOWN, classifyPilotNetwork(true, true, null, true))
        assertEquals(PackNetwork.UNKNOWN, classifyPilotNetwork(false, false, null, false))
    }
}
