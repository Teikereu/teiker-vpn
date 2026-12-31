package com.teiker.vpn.ui.theme

import androidx.compose.ui.graphics.Color

// Палитра TeikerVPN — «северное сияние»: глубокий midnight-фон, стеклянные карточки,
// электрический циан → индиго → фиолет как бренд-градиент.
val Bg = Color(0xFF050812)
val BgDeep = Color(0xFF03050C)
val BgElevated = Color(0xFF0A1022)
val CardBg = Color(0xFF0E1730)
val CardBgHigh = Color(0xFF152242)
val StrokeColor = Color(0xFF223252)
val StrokeSoft = Color(0xFF334A78)
val TextPrimary = Color(0xFFF4F8FF)
val TextSecondary = Color(0xFF93A6C8)
val TextMuted = Color(0xFF5E7092)
val Accent = Color(0xFF5B8CFF)
val AccentViolet = Color(0xFF8B5CFF)
val AccentCyan = Color(0xFF22D3EE)
val Emerald = Color(0xFF2DD4A7)
val Success = Color(0xFF34D399)
val Danger = Color(0xFFF87171)
val Warning = Color(0xFFFBBF24)

// Градиенты бренда — те же, что в иконке приложения.
val BrandGradient = listOf(Color(0xFF22D3EE), Color(0xFF5B8CFF), Color(0xFF8B5CFF))
val OnlineGradient = listOf(Color(0xFF22D3EE), Color(0xFF34D399))
val IdleGradient = listOf(Color(0xFF8B5CFF), Color(0xFF5B8CFF))
val WarmGradient = listOf(Color(0xFFFBBF24), Color(0xFFF87171))

// Новогодние акценты (зимний сезон): золото, снег, гирлянда.
val Gold = Color(0xFFFFD166)
val GoldDeep = Color(0xFFF5A524)
val Flare = Color(0xFFFF9AA2)
val Snow = Color(0xFFEAF4FF)
val FestiveGradient = listOf(Color(0xFFFFE9A8), Gold, Flare)
val HolidayBackgroundGradient = listOf(Color(0xFFFFE9A8), Gold, Color(0xFFFF9AA2), AccentCyan)
