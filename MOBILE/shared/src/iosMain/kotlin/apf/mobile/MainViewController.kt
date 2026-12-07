package apf.mobile

import androidx.compose.ui.window.ComposeUIViewController
import apf.mobile.presentation.ApfApp

fun MainViewController(environment: String) = ComposeUIViewController { ApfApp(environment) }
