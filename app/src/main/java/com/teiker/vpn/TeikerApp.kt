package com.teiker.vpn

import android.app.Application
import com.teiker.vpn.data.ProfileStore

class TeikerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ProfileStore.init(this)
    }
}
