package com.goreecloud.spaces

import android.app.Application
import com.goreecloud.ui.material3.GoreeScreenshots

/** Personal and Work each run their own copy, so each has its own screenshot choice. */
class SpacesApp : Application() {
    /** Starts blocked, because the lists show which apps someone uses. */
    lateinit var screenshots: GoreeScreenshots
        private set
    override fun onCreate() {
        super.onCreate()
        screenshots = GoreeScreenshots.install(this)
    }
}
