/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/09 08:58:28.315424
+ Revised: 	2026/12/09 09:14:15.896495
*/

package com.breren.renar.admin.app

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.breren.renar.admin.ui.shared.AdminTheme
import java.util.Locale

/** A language and a light or dark scheme. */
data class Look(
    val language: String,
    val dark: Boolean,
)

/** The four looks every screen is captured in: English and Spanish, light and dark. */
val LOOKS = listOf(Look("en", false), Look("en", true), Look("es", false), Look("es", true))

/** [content] as the phone would draw it in [look]. */
@Composable
fun InLook(
    look: Look,
    content: @Composable () -> Unit,
) {
    val base = LocalContext.current
    val configuration =
        Configuration(LocalConfiguration.current).apply {
            setLocale(Locale.forLanguageTag(look.language))
            val night = if (look.dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        }
    val context = base.createConfigurationContext(configuration)
    CompositionLocalProvider(
        LocalContext provides context,
        LocalConfiguration provides configuration,
        LocalResources provides context.resources,
    ) {
        AdminTheme(dark = look.dark) {
            // The app draws every screen on this (AdminScreen); drawn alone, they need it too.
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) { content() }
        }
    }
}
