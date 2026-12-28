package com.dailykids

import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin

@CloudstreamPlugin
class DailyKidsPlugin : BasePlugin() {
    override fun load() {
        registerMainAPI(DailyKidsProvider())
    }
}
