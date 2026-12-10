package ai.storyteller.filmcraft

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import java.io.File

@HiltAndroidApp
class FilmCraftApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val logFile = File(filesDir, "crash_log.txt")
                logFile.writeText(
                    "Thread: ${thread.name}\n${throwable.stackTraceToString()}"
                )
            }
            prevHandler?.uncaughtException(thread, throwable)
        }
    }
}
