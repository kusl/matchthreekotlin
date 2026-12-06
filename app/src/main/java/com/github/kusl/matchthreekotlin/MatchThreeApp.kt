package com.github.kusl.matchthreekotlin

import android.app.Application
import android.os.StrictMode
import com.github.kusl.matchthreekotlin.data.ProgressRepository
import com.github.kusl.matchthreekotlin.ui.SoundPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The app's singletons. Plain constructor wiring, no DI framework. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val progress = ProgressRepository(app, scope)
    val sound = SoundPlayer(app, scope)
}

class MatchThreeApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            // Logs disk access on the main thread, so a jank regression shows up in logcat.
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
        }
        container = AppContainer(this)
    }
}
