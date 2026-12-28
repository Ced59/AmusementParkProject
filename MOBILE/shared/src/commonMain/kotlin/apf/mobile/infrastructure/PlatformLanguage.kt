package apf.mobile.infrastructure

/**
 * The device language tag (for example `fr` or `fr-CA`) used to ask the
 * public API for localized content and to select localized contract
 * fields. Null when the platform cannot report one.
 */
internal expect fun platformLanguageTag(): String?
