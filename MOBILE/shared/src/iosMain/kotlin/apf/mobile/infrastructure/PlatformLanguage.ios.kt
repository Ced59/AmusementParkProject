package apf.mobile.infrastructure

import platform.Foundation.NSLocale

internal actual fun platformLanguageTag(): String? =
    NSLocale.currentLocale.languageCode?.takeIf { it.isNotBlank() }
