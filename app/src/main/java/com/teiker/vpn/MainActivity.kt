package com.teiker.vpn

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.teiker.vpn.ui.AppShell
import com.teiker.vpn.ui.theme.TeikerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TeikerTheme {
                AppShell()
            }
        }
    }
}
