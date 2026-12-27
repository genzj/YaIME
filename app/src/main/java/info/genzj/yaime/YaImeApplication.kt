package info.genzj.yaime

import android.app.Application
import info.genzj.yaime.rime.RimeEngine

class YaImeApplication : Application() {
    /**
     * Process-wide [RimeEngine] owned by the [Application] instance so every component
     * shares a single librime session and serializes JNI calls on one dispatcher thread.
     */
    val rimeEngine: RimeEngine by lazy { RimeEngine(this) }
}
