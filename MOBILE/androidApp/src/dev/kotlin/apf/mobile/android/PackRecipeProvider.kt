package apf.mobile.android

import android.content.Context
import apf.mobile.application.PackRecipeProbe
import apf.mobile.infrastructure.pack.local.AndroidLocalPackRecipeProbe

internal fun createPackRecipeProbe(context: Context): PackRecipeProbe = AndroidLocalPackRecipeProbe(context)
