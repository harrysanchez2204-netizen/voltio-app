package edu.utp.evchargemanager.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Se definen también los niveles "surfaceContainer*" porque Card, NavigationBar y otros
// componentes de Material 3 los usan; si no se indican, aparecerían con el tono morado
// por defecto y romperían la identidad visual.
private val LightColorScheme = lightColorScheme(
    primary = EvGreen,
    onPrimary = Color.White,
    primaryContainer = EvGreenLight,
    onPrimaryContainer = EvGreenDark,
    secondary = EvBlue,
    onSecondary = Color.White,
    secondaryContainer = EvBlueLight,
    onSecondaryContainer = EvBlueDark,
    tertiary = EvAmber,
    onTertiary = EvOnAmber,
    tertiaryContainer = Color(0xFFFFEDB8),
    onTertiaryContainer = Color(0xFF3A2800),
    background = EvBackground,
    onBackground = EvText,
    surface = EvSurface,
    onSurface = EvText,
    surfaceVariant = EvSurfaceVariant,
    onSurfaceVariant = EvTextVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEFF4F1),
    surfaceContainerHigh = Color(0xFFE8EFEB),
    surfaceContainerHighest = Color(0xFFE1E9E5),
    outline = EvOutline,
    outlineVariant = EvOutlineVariant,
    error = EvError
)

private val DarkColorScheme = darkColorScheme(
    primary = EvGreenOnDark,
    onPrimary = EvOnGreenOnDark,
    primaryContainer = EvGreenContainerDark,
    onPrimaryContainer = EvGreenLight,
    secondary = EvBlueOnDark,
    onSecondary = EvBlueDark,
    secondaryContainer = Color(0xFF0A4D57),
    onSecondaryContainer = EvBlueLight,
    tertiary = EvAmber,
    onTertiary = EvOnAmber,
    tertiaryContainer = Color(0xFF4A3600),
    onTertiaryContainer = Color(0xFFFFE08A),
    background = EvBackgroundDark,
    onBackground = EvTextDark,
    surface = EvSurfaceDark,
    onSurface = EvTextDark,
    surfaceVariant = EvSurfaceVariantDark,
    onSurfaceVariant = EvTextVariantDark,
    surfaceContainerLowest = Color(0xFF070B09),
    surfaceContainerLow = EvSurfaceDark,
    surfaceContainer = Color(0xFF17211D),
    surfaceContainerHigh = Color(0xFF1E2925),
    surfaceContainerHighest = EvSurfaceVariantDark,
    outline = Color(0xFF8A9B93),
    outlineVariant = EvOutlineVariantDark,
    error = EvErrorDark
)

/** Esquinas generosas y consistentes: tarjetas de 20 dp, campos y botones de 14 dp. */
val VoltioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * Tema de la aplicación. No se usa el color dinámico del sistema a propósito:
 * la paleta propia (tomada del logotipo) es parte de la identidad visual de Voltio.
 */
@Composable
fun EvChargeManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // El tema puede cambiar por el sensor de luz (no solo por el sistema): se ajusta también el
    // color de los íconos de la barra de estado para que nunca queden oscuros sobre fondo oscuro.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        shapes = VoltioShapes,
        content = content
    )
}
