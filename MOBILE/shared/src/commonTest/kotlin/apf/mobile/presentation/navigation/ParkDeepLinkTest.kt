package apf.mobile.presentation.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ParkDeepLinkTest {
    @Test
    fun canonicalParkLinkWithSlugOpens() {
        assertEquals(
            ParkDeepLinkResult.OpenPark("le-fleury", "fr"),
            ParkDeepLink.parse("https://amusement-parks.fun/fr/park/le-fleury/le-fleury"),
        )
    }

    @Test
    fun parkLinkWithoutSlugTrailingSlashQueryAndFragmentOpens() {
        assertEquals(
            ParkDeepLinkResult.OpenPark("abc_123", "en"),
            ParkDeepLink.parse("https://amusement-parks.fun/en/park/abc_123/"),
        )
        assertEquals(
            ParkDeepLinkResult.OpenPark("abc_123", "de"),
            ParkDeepLink.parse("https://amusement-parks.fun/de/park/abc_123?utm_source=share#top"),
        )
    }

    @Test
    fun everySupportedLanguageOpens() {
        for (language in listOf("en", "fr", "de", "es", "it", "nl", "pl", "pt")) {
            assertEquals(
                ParkDeepLinkResult.OpenPark("p1", language),
                ParkDeepLink.parse("https://amusement-parks.fun/$language/park/p1"),
            )
        }
    }

    @Test
    fun nonHttpsAndNonExactHostAreUnavailable() {
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("http://amusement-parks.fun/fr/park/p1"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://www.amusement-parks.fun/fr/park/p1"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun.evil.example/fr/park/p1"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://user@amusement-parks.fun/fr/park/p1"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun:8443/fr/park/p1"))
    }

    @Test
    fun unsupportedLanguageAndWrongRouteTypeAreUnavailable() {
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/xx/park/p1"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/FR/park/p1"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/fr/admin/p1"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/fr/park-item/p1"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/fr/account/p1"))
    }

    @Test
    fun malformedIdsAndShapesAreUnavailable() {
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse(null))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse(""))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/fr/park/"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/fr/park/p%201"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/fr/park/p.1"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/fr/park/p1/slug/extra"))
        assertEquals(ParkDeepLinkResult.Unavailable, ParkDeepLink.parse("https://amusement-parks.fun/fr/park//p1"))
    }

    @Test
    fun webFallbackUrlIsCanonicalAndBounded() {
        assertEquals(
            "https://amusement-parks.fun/fr/park/le-fleury",
            ParkDeepLink.webUrl("le-fleury", "fr"),
        )
        assertEquals(
            "https://amusement-parks.fun/en/park/p1",
            ParkDeepLink.webUrl("p1", "xx"),
        )
        assertEquals("https://amusement-parks.fun/en", ParkDeepLink.webUrl("bad id", "en"))
    }

    @Test
    fun publicHostCheckGatesTheWebFallback() {
        assertTrue(ParkDeepLink.isPublicHostUrl("https://amusement-parks.fun/fr/park/p1"))
        assertFalse(ParkDeepLink.isPublicHostUrl("https://www.amusement-parks.fun/fr/park/p1"))
        assertFalse(ParkDeepLink.isPublicHostUrl("http://amusement-parks.fun/fr/park/p1"))
        assertFalse(ParkDeepLink.isPublicHostUrl(null))
    }
}
