package com.teiker.vpn.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teiker.vpn.R
import com.teiker.vpn.ui.theme.Accent
import com.teiker.vpn.ui.theme.AccentCyan
import com.teiker.vpn.ui.theme.AccentViolet
import com.teiker.vpn.ui.theme.Bg
import com.teiker.vpn.ui.theme.BgDeep
import com.teiker.vpn.ui.theme.BgElevated
import com.teiker.vpn.ui.theme.BrandGradient
import com.teiker.vpn.ui.theme.CardBg
import com.teiker.vpn.ui.theme.FestiveGradient
import com.teiker.vpn.ui.theme.Flare
import com.teiker.vpn.ui.theme.Gold
import com.teiker.vpn.ui.theme.GoldDeep
import com.teiker.vpn.ui.theme.Snow
import com.teiker.vpn.ui.theme.StrokeColor
import com.teiker.vpn.ui.theme.TextMuted
import com.teiker.vpn.ui.theme.TextPrimary
import java.util.Calendar
import kotlin.math.sin

/**
 * Новогодний сезон: с 15 декабря по 15 января по локальному времени устройства.
 * В этот период включаются снегопад, гирляндные акценты и праздничная иконка.
 */
fun isNewYearSeason(now: Calendar = Calendar.getInstance()): Boolean {
    val month = now.get(Calendar.MONTH)
    val day = now.get(Calendar.DAY_OF_MONTH)
    return (month == Calendar.DECEMBER && day >= 15) || (month == Calendar.JANUARY && day <= 15)
}

/** Фон приложения: глубокий midnight + мягкие «северные сияния» по углам; в новогодний сезон — снегопад и золотое свечение. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val holiday = isNewYearSeason()
    val transition = rememberInfiniteTransition(label = "aurora")
    val snowProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Restart),
        label = "snow"
    )

    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg, BgDeep, Bg)))
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(AccentViolet.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.04f),
                        radius = size.width * 1.15f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(AccentCyan.copy(alpha = 0.11f), Color.Transparent),
                        center = Offset(size.width * 0.02f, size.height * 0.32f),
                        radius = size.width * 0.9f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Accent.copy(alpha = 0.13f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 1.02f),
                        radius = size.width * 1.05f
                    )
                )
                if (holiday) {
                    // Тёплое золотое свечение у нижнего края
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(GoldDeep.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.9f, size.height * 0.98f),
                            radius = size.width * 0.95f
                        )
                    )
                }
            }
    ) {
        if (holiday) {
            // Снегопад: детерминированные «случайные» снежинки, плавно падающие и покачивающиеся.
            Canvas(Modifier.fillMaxSize()) {
                val flakes = 44
                val fallHeight = size.height + 48.dp.toPx()
                for (i in 0 until flakes) {
                    val baseX = ((i * 37) % 100) / 100f
                    val speed = 0.55f + ((i * 13) % 7) / 10f
                    val phase = ((i * 29) % 100) / 100f
                    val radius = (1.3f + (i % 4) * 0.7f).dp.toPx()
                    val alpha = 0.30f + (i % 4) * 0.14f
                    val yFrac = ((phase + snowProgress * speed) % 1f + 1f) % 1f
                    val sway = sin(snowProgress * 12.566f * speed + i * 1.7f) * 16.dp.toPx()
                    val cx = baseX * size.width + sway
                    val cy = yFrac * fallHeight - 24.dp.toPx()
                    drawCircle(Snow.copy(alpha = alpha), radius = radius, center = Offset(cx, cy))
                }
            }
        }
        content()
    }
}

/** Праздничная плашка «С Новым годом!» с золотой звездой и градиентной рамкой. */
@Composable
fun NewYearBanner(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Gold.copy(alpha = 0.18f),
                        Flare.copy(alpha = 0.12f),
                        AccentViolet.copy(alpha = 0.16f)
                    )
                )
            )
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(Gold.copy(alpha = 0.75f), Flare.copy(alpha = 0.5f), AccentViolet.copy(alpha = 0.6f))
                ),
                shape
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            "С Новым годом!",
            style = TextStyle(
                brush = Brush.horizontalGradient(FestiveGradient),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp
            )
        )
        Spacer(Modifier.width(7.dp))
        Icon(Icons.Rounded.Star, contentDescription = null, tint = Flare, modifier = Modifier.size(11.dp))
    }
}

/** Стеклянная карточка: мягкий градиент заливки + светящаяся тонкая рамка. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    onClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val borderBrush = if (highlighted) {
        Brush.linearGradient(BrandGradient.map { it.copy(alpha = 0.9f) })
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f)))
    }
    Column(
        modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(CardBg.copy(alpha = 0.94f), BgElevated.copy(alpha = 0.86f))
                )
            )
            .border(1.dp, borderBrush, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

/** Главная градиентная кнопка бренда. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    gradient: List<Color> = BrandGradient,
    height: Dp = 54.dp
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .height(height)
            .clip(shape)
            .background(
                if (enabled) Brush.horizontalGradient(gradient)
                else Brush.horizontalGradient(listOf(StrokeColor, StrokeColor))
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (enabled) Color(0xFF041024) else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text,
                color = if (enabled) Color(0xFF041024) else TextMuted,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                maxLines = 1
            )
        }
    }
}

/** Маленькая стеклянная «пилюля» со статусом/меткой. */
@Composable
fun Pill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.32f), shape)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text,
            color = color,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Разреженная подпись-«капс» над секцией. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = TextMuted,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.3.sp
    )
}

/** Знак бренда TeikerVPN (вектор ic_brand). */
@Composable
fun BrandMark(size: Dp = 38.dp) {
    Image(
        painter = painterResource(R.drawable.ic_brand),
        contentDescription = "TeikerVPN",
        modifier = Modifier.size(size)
    )
}

/** Квадратный бейдж с иконкой в тоне. */
@Composable
fun IconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.28f), tint.copy(alpha = 0.08f))))
            .border(1.dp, tint.copy(alpha = 0.32f), shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}
