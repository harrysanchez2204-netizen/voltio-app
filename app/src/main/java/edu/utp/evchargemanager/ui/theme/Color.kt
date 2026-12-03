package edu.utp.evchargemanager.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// Paleta de Voltio tomada del logotipo oficial:
//   anillo  → lima #C5FB20 · verde #14D75F · verde azulado #009172 · petróleo #028695
//   rayo    → amarillo #FACB05 · ámbar #FCBF07 · naranja #FD6703
// Los colores puros del logo son muy luminosos; para texto y botones se usan
// versiones más profundas del mismo tono para cumplir contraste (WCAG AA).
// ---------------------------------------------------------------------------

// Colores de marca (tal como aparecen en el logo)
val BrandLime = Color(0xFFC5FB20)
val BrandGreen = Color(0xFF14D75F)
val BrandTeal = Color(0xFF009172)
val BrandPetrol = Color(0xFF028695)
val BrandYellow = Color(0xFFFACB05)
val BrandAmber = Color(0xFFFCBF07)
val BrandOrange = Color(0xFFFD6703)

/**
 * Degradado del anillo del logo (verde → verde azulado → petróleo), en tonos profundos para que
 * el texto blanco encima cumpla contraste ≥ 4,5:1. Se usa en la tarjeta principal y en el login.
 */
val BrandRingGradient = Brush.linearGradient(listOf(Color(0xFF07804F), Color(0xFF00715C), Color(0xFF025E6B)))

/** Degradado del rayo: acentos puntuales (insignias, indicador de energía). */
val BrandBoltGradient = Brush.linearGradient(listOf(BrandYellow, BrandOrange))

// Tema claro
val EvGreen = Color(0xFF007A62)            // primario: verde azulado del anillo, oscurecido (5,4:1 sobre blanco)
val EvGreenDark = Color(0xFF00382C)
val EvGreenLight = Color(0xFFC6F4E4)
val EvBlue = Color(0xFF036A78)             // secundario: petróleo del logo
val EvBlueLight = Color(0xFFCDEEF2)
val EvBlueDark = Color(0xFF00363E)
val EvAmber = BrandAmber                   // terciario: el rayo
val EvOnAmber = Color(0xFF3A2800)
val EvBackground = Color(0xFFF6F8F7)
val EvSurface = Color(0xFFFFFFFF)
val EvSurfaceVariant = Color(0xFFE6EEEA)
val EvText = Color(0xFF101815)
val EvTextVariant = Color(0xFF4A5751)
val EvOutline = Color(0xFF75847D)
val EvOutlineVariant = Color(0xFFDCE5E0)
val EvError = Color(0xFFB3261E)

// Tema oscuro
val EvGreenOnDark = Color(0xFF4BE39A)      // verde brillante del anillo, legible sobre fondo oscuro
val EvOnGreenOnDark = Color(0xFF00391F)
val EvGreenContainerDark = Color(0xFF00513F)
val EvBlueOnDark = Color(0xFF7FD6E3)
val EvBackgroundDark = Color(0xFF0A0F0D)
val EvSurfaceDark = Color(0xFF121A17)
val EvSurfaceVariantDark = Color(0xFF26322D)
val EvTextDark = Color(0xFFE3ECE7)
val EvTextVariantDark = Color(0xFFB0C0B8)
val EvOutlineVariantDark = Color(0xFF2E3A35)
val EvErrorDark = Color(0xFFFFB4AB)

// Colores de los estados de un cargador (fondo y texto). Cada estado también
// se identifica con texto, así que el color nunca es la única señal.
val StatusAvailableBackground = Color(0xFFD3F5E3)
val StatusAvailableContent = Color(0xFF0B5B30)
val StatusOccupiedBackground = Color(0xFFFFE9B3)
val StatusOccupiedContent = Color(0xFF6B4300)
val StatusMaintenanceBackground = Color(0xFFDCE7EC)
val StatusMaintenanceContent = Color(0xFF33474F)
val StatusReservedBackground = Color(0xFFE0E4FF)
val StatusReservedContent = Color(0xFF2E3A8C)
val StatusOutOfServiceBackground = Color(0xFFF9D6D3)
val StatusOutOfServiceContent = Color(0xFF8C1D18)
