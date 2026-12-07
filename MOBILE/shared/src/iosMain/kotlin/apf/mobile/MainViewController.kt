package apf.mobile

import androidx.compose.ui.window.ComposeUIViewController
import apf.mobile.presentation.ApfApp
import apf.mobile.application.LocalPreferences
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUUID

fun MainViewController(environment: String, version: String): platform.UIKit.UIViewController {
    val store = NSUserDefaults.standardUserDefaults
    val prefix = "apf.$environment."
    val preferences = object : LocalPreferences {
        override fun readAppearance(): String? = store.stringForKey(prefix + "appearance")
        override fun writeAppearance(value: String) { store.setObject(value, forKey = prefix + "appearance") }
        override fun readNavigation(): String? = store.stringForKey(prefix + "navigation")
        override fun writeNavigation(value: String) { store.setObject(value, forKey = prefix + "navigation") }
        override fun readAnonymousId(): String? = store.stringForKey(prefix + "anonymous_id")
        override fun writeAnonymousId(value: String) { store.setObject(value, forKey = prefix + "anonymous_id") }
        override fun newAnonymousId(): String = NSUUID().UUIDString
        override fun onboardingDismissed(): Boolean = store.boolForKey(prefix + "onboarding_dismissed")
        override fun dismissOnboarding() { store.setBool(true, forKey = prefix + "onboarding_dismissed") }
    }
    return ComposeUIViewController { ApfApp(environment, version, preferences) }
}
