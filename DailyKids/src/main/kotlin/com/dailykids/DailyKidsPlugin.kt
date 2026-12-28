package com.dailykids

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class DailyKidsPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(DailyKidsProvider())
    }
}
