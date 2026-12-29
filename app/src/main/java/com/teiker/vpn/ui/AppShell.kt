package com.teiker.vpn.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.teiker.vpn.ui.theme.Bg
import com.teiker.vpn.ui.theme.BgElevated
import com.teiker.vpn.ui.theme.Accent
import com.teiker.vpn.ui.theme.TextSecondary
import com.teiker.vpn.update.UpdateManager

enum class Tab(val title: String, val icon: ImageVector) {
    Home("Главная", Icons.Rounded.Bolt),
    Keys("Ключи", Icons.Rounded.VpnKey),
    Traffic("Трафик", Icons.Rounded.Tune)
}

@Composable
fun AppShell() {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val context = LocalContext.current

    // Тихая проверка обновлений на GitHub при запуске (не чаще раза в 6 часов).
    LaunchedEffect(Unit) { UpdateManager.checkIfDue(context) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg, Color(0xFF0A1222), Bg)))
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = { TeikerBottomBar(tab) { tab = it } }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    Tab.Home -> HomeScreen(onOpenKeys = { tab = Tab.Keys })
                    Tab.Keys -> KeysScreen()
                    Tab.Traffic -> SplitTunnelScreen()
                }
            }
        }

        // Диалоги обновлений поверх любого экрана.
        UpdateDialogs()
    }
}

@Composable
private fun TeikerBottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Surface(
        color = BgElevated.copy(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Tab.entries.forEach { t ->
                val selected = t == current
                val bg by animateColorAsState(
                    targetValue = if (selected) Accent.copy(alpha = 0.18f) else Color.Transparent,
                    label = "tabBg"
                )
                val iconColor = if (selected) Accent else TextSecondary
                val textColor = if (selected) Accent else TextSecondary

                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(bg)
                        .clickable { onSelect(t) }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(t.icon, contentDescription = t.title, tint = iconColor, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        t.title,
                        color = textColor,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
