package apf.mobile

import androidx.compose.ui.window.ComposeUIViewController
import apf.mobile.presentation.ApfApp
import apf.mobile.application.LocalPreferences
import platform.Foundation.NSUserDefaults

fun MainViewController(environment: String, version: String): platform.UIKit.UIViewController {
    val store = NSUserDefaults.standardUserDefaults
    val preferences = object : LocalPreferences {
        override fun readAppearance(): String? = store.stringForKey("apf.appearance")
        override fun writeAppearance(value: String) { store.setObject(value, forKey = "apf.appearance") }
    }
    return ComposeUIViewController { ApfApp(environment, version, preferences) }
}
