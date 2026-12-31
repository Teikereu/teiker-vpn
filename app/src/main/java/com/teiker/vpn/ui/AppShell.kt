package com.teiker.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teiker.vpn.ui.theme.Accent
import com.teiker.vpn.ui.theme.AccentCyan
import com.teiker.vpn.ui.theme.AccentViolet
import com.teiker.vpn.ui.theme.BgElevated
import com.teiker.vpn.ui.theme.CardBg
import com.teiker.vpn.ui.theme.Flare
import com.teiker.vpn.ui.theme.Gold
import com.teiker.vpn.ui.theme.TextMuted
import com.teiker.vpn.ui.theme.TextPrimary
import com.teiker.vpn.ui.theme.TextSecondary
import com.teiker.vpn.update.UpdateManager

enum class Tab(val title: String, val icon: ImageVector) {
    Home("Главная", Icons.Rounded.Bolt),
    Keys("Ключи", Icons.Rounded.VpnKey),
    Traffic("Трафик", Icons.Rounded.Tune),
    Settings("Настройки", Icons.Rounded.Settings)
}

@Composable
fun AppShell() {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val context = LocalContext.current

    // Тихая проверка обновлений на GitHub при запуске (не чаще раза в 6 часов).
    LaunchedEffect(Unit) { UpdateManager.checkIfDue(context) }

    AuroraBackground {
        Column(Modifier.fillMaxSize()) {
            // Контент начинается ниже системного статус-бара (edge-to-edge окно).
            Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
                when (tab) {
                    Tab.Home -> HomeScreen(onOpenKeys = { tab = Tab.Keys })
                    Tab.Keys -> KeysScreen()
                    Tab.Traffic -> SplitTunnelScreen()
                    Tab.Settings -> SettingsScreen()
                }
            }
            TeikerBottomBar(tab) { tab = it }
        }

        // Компактная плашка «Вышло новое обновление» — появляется при фоновой проверке над нижней панелью.
        UpdateBanner(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 96.dp)
        )

        // Диалоги обновлений поверх любого экрана.
        UpdateDialogs()
    }
}

@Composable
private fun TeikerBottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val holiday = isNewYearSeason()
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(CardBg.copy(alpha = 0.96f), BgElevated.copy(alpha = 0.98f))
                    )
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f))
                    ),
                    shape
                )
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Tab.entries.forEach { t ->
                val selected = t == current
                Box(
                    Modifier
                        .weight(1f)
                        .height(58.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .then(
                            if (selected) Modifier.background(
                                Brush.horizontalGradient(
                                    if (holiday) listOf(Gold.copy(alpha = 0.26f), Flare.copy(alpha = 0.16f), AccentViolet.copy(alpha = 0.22f))
                                    else listOf(Accent.copy(alpha = 0.34f), AccentViolet.copy(alpha = 0.22f))
                                )
                            ) else Modifier
                        )
                        .clickable { onSelect(t) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            t.icon,
                            contentDescription = t.title,
                            tint = if (selected) (if (holiday) Gold else AccentCyan) else TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            t.title,
                            color = if (selected) TextPrimary else TextSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
