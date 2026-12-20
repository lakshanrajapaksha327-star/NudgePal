package com.nudgepal.app

import android.app.Application
import com.nudgepal.app.domain.taper.WeeklyTaperWorker
import com.nudgepal.app.domain.usage.DailyStatWorker

class NudgePalApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
        DailyStatWorker.schedule(this)
        WeeklyTaperWorker.schedule(this)
    }
}
