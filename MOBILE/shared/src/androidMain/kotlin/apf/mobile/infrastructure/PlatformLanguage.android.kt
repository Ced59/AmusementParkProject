package apf.mobile.infrastructure

import java.util.Locale

internal actual fun platformLanguageTag(): String? =
    Locale.getDefault().toLanguageTag()
        .takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
