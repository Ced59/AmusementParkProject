package apf.mobile.android

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import apf.mobile.presentation.app.ApfApp
import apf.mobile.presentation.app.rememberAndroidPilotDownloads
import apf.mobile.application.LocalPreferences
import apf.mobile.application.DiagnosticContext
import apf.mobile.application.DiagnosticPlatform
import apf.mobile.infrastructure.AndroidDiagnosticProbe
import java.util.UUID

class MainActivity : ComponentActivity() {
    // IMP-026: the latest VIEW intent URL awaiting consumption by the shell
    // (cold start via onCreate, warm start via onNewIntent with singleTop).
    private var pendingDeepLink by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW) pendingDeepLink = intent.dataString
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only a genuinely fresh start may adopt the VIEW intent: after a
        // recreation (rotation, process restore) the activity is rebuilt
        // with the original intent, and replaying it would reopen a park
        // the user has already left.
        if (savedInstanceState == null && intent?.action == Intent.ACTION_VIEW) {
            pendingDeepLink = intent.dataString
        }
        val store = getSharedPreferences("apf_local_settings_" + BuildConfig.APF_ENVIRONMENT, MODE_PRIVATE)
        val preferences = object : LocalPreferences {
            override fun readAppearance(): String? = store.getString("appearance", null)
            override fun writeAppearance(value: String) { store.edit().putString("appearance", value).apply() }
            override fun readNavigation(): String? = store.getString("navigation", null)
            override fun writeNavigation(value: String) { store.edit().putString("navigation", value).apply() }
            override fun readAnonymousId(): String? = store.getString("anonymous_id", null)
            override fun writeAnonymousId(value: String) { store.edit().putString("anonymous_id", value).apply() }
            override fun newAnonymousId(): String = UUID.randomUUID().toString()
            override fun onboardingDismissed(): Boolean = store.getBoolean("onboarding_dismissed", false)
            override fun dismissOnboarding() { store.edit().putBoolean("onboarding_dismissed", true).apply() }
        }
        val diagnosticContext = if (BuildConfig.APF_ENVIRONMENT == "dev") DiagnosticContext(
            platform = DiagnosticPlatform.ANDROID,
            build = BuildConfig.VERSION_CODE,
            osMajor = Build.VERSION.RELEASE.substringBefore('.').toIntOrNull(),
            androidSdk = Build.VERSION.SDK_INT,
        ) else DiagnosticContext()
        val diagnosticProbe = if (BuildConfig.APF_ENVIRONMENT == "dev") AndroidDiagnosticProbe(this) else null
        val packRecipeProbe = createPackRecipeProbe(this)
        setContent {
            val pilot = rememberAndroidPilotDownloads(this, BuildConfig.APF_ENVIRONMENT, BuildConfig.VERSION_NAME)
            ApfApp(BuildConfig.APF_ENVIRONMENT, BuildConfig.VERSION_NAME, preferences, onAppearanceChanged = { dark ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }, diagnosticContext = diagnosticContext, diagnosticProbe = diagnosticProbe, packRecipeProbe = packRecipeProbe, offlineDownloads = pilot,
                deepLinkUrl = pendingDeepLink,
                onDeepLinkConsumed = {
                    pendingDeepLink = null
                    // Drop the deep-link payload from the activity intent so
                    // no later recreation can replay it.
                    setIntent(Intent(Intent.ACTION_MAIN).setPackage(packageName))
                },
                onOpenWebUrl = { url -> openInBrowser(url) }) { enabled, onBack ->
                BackHandler(enabled, onBack)
            }
        }
    }

    /** IMP-026 Web fallback: hand the URL to a real browser, never back to
     * this app. APF itself claims these park URLs, so an unrestricted VIEW
     * intent would resolve to MainActivity and loop onto the unavailable
     * screen. The intent is pinned to the first external handler package;
     * when no external handler exists, nothing is opened. */
    private fun openInBrowser(url: String) {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://amusement-parks.fun/"))
        val external = packageManager.queryIntentActivities(probe, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
            .firstOrNull { it != packageName }
            ?: return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(external))
        } catch (e: ActivityNotFoundException) {
            // The resolved handler vanished between query and start: stay put.
        }
    }
}
