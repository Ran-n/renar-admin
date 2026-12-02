/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.352206
+ Revised: 	2026/12/01 11:18:09.352206
*/

/*
 * The app's look: Material 3 colour schemes for light and dark, chosen by
 * the phone's setting, plus the two server-kind colours of the switch at
 * the top (production green, development amber), each with its own text
 * colour; every text colour reads at 4.5:1 or more on what it is drawn on
 * (ui/src/test/.../ContrastTest.kt).
 */
package com.breren.renar.admin.ui.shared

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.breren.renar.admin.model.servers.ServerKind

/** The colours of one look. */
@Immutable
data class AdminPalette(
    val isDark: Boolean,
    val scheme: ColorScheme,
    val production: Color,
    val onProduction: Color,
    val development: Color,
    val onDevelopment: Color,
) {
    fun kindColor(kind: ServerKind): Color = if (kind == ServerKind.PRODUCTION) production else development

    fun onKindColor(kind: ServerKind): Color = if (kind == ServerKind.PRODUCTION) onProduction else onDevelopment
}

/** Both looks. */
object AdminPalettes {
    val light =
        AdminPalette(
            isDark = false,
            scheme =
                lightColorScheme(
                    primary = Color(0xFF3E5F8A),
                    onPrimary = Color(0xFFFFFFFF),
                    primaryContainer = Color(0xFFD5E3FF),
                    onPrimaryContainer = Color(0xFF001C3B),
                    background = Color(0xFFF8F9FF),
                    onBackground = Color(0xFF191C20),
                    surface = Color(0xFFF8F9FF),
                    onSurface = Color(0xFF191C20),
                    surfaceVariant = Color(0xFFE0E2EC),
                    onSurfaceVariant = Color(0xFF43474E),
                    error = Color(0xFFBA1A1A),
                    onError = Color(0xFFFFFFFF),
                    errorContainer = Color(0xFFFFDAD6),
                    onErrorContainer = Color(0xFF410002),
                ),
            production = Color(0xFF1B6B3A),
            onProduction = Color(0xFFFFFFFF),
            development = Color(0xFFFFB74D),
            onDevelopment = Color(0xFF2B1700),
        )

    val dark =
        AdminPalette(
            isDark = true,
            scheme =
                darkColorScheme(
                    primary = Color(0xFFA7C8FF),
                    onPrimary = Color(0xFF07305F),
                    primaryContainer = Color(0xFF254777),
                    onPrimaryContainer = Color(0xFFD5E3FF),
                    background = Color(0xFF111318),
                    onBackground = Color(0xFFE1E2E9),
                    surface = Color(0xFF111318),
                    onSurface = Color(0xFFE1E2E9),
                    surfaceVariant = Color(0xFF43474E),
                    onSurfaceVariant = Color(0xFFC4C6D0),
                    error = Color(0xFFFFB4AB),
                    onError = Color(0xFF690005),
                    errorContainer = Color(0xFF93000A),
                    onErrorContainer = Color(0xFFFFDAD6),
                ),
            production = Color(0xFF7FDA9B),
            onProduction = Color(0xFF00391A),
            development = Color(0xFFFFB74D),
            onDevelopment = Color(0xFF2B1700),
        )
}

/** The palette in use. */
val LocalAdminPalette = staticCompositionLocalOf { AdminPalettes.light }

/** Draws [content] in the look that follows the phone ([dark] overrides it, for tests and previews). */
@Composable
fun AdminTheme(
    dark: Boolean = isSystemInDarkTheme(), // flag-ok: the phone's light/dark setting, Compose's own convention
    content: @Composable () -> Unit,
) {
    val palette = if (dark) AdminPalettes.dark else AdminPalettes.light
    CompositionLocalProvider(LocalAdminPalette provides palette) {
        MaterialTheme(colorScheme = palette.scheme, content = content)
    }
}
