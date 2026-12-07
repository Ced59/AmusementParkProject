package apf.mobile.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import apf.mobile.presentation.ApfApp
import apf.mobile.application.LocalPreferences

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = getSharedPreferences("apf_local_settings", MODE_PRIVATE)
        val preferences = object : LocalPreferences {
            override fun readAppearance(): String? = store.getString("appearance", null)
            override fun writeAppearance(value: String) { store.edit().putString("appearance", value).apply() }
        }
        setContent { ApfApp(BuildConfig.APF_ENVIRONMENT, BuildConfig.VERSION_NAME, preferences) }
    }
}
