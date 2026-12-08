package apf.mobile.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import apf.mobile.presentation.ApfApp
import apf.mobile.application.LocalPreferences
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
        setContent {
            ApfApp(BuildConfig.APF_ENVIRONMENT, BuildConfig.VERSION_NAME, preferences, onAppearanceChanged = { dark ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }) { enabled, onBack ->
                BackHandler(enabled, onBack)
            }
        }
    }
}
