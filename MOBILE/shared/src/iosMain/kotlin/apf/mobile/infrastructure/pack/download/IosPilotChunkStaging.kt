package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.pack.local.IosPilotPrivateFile
import apf.mobile.infrastructure.pack.local.PackChoiceScope

internal class IosPilotChunkStaging(scope: PackChoiceScope) :
    PilotChunkStaging by DurablePilotChunkStaging(IosPilotPrivateFile.devBase(), scope)
