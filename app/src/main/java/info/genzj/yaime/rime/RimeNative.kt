package info.genzj.yaime.rime

object RimeNative {
    init {
        System.loadLibrary("yaime_rime")
    }

    external fun nativeStartup(
        sharedDataDir: String,
        userDataDir: String,
        logDir: String,
        fullCheck: Boolean
    ): Boolean

    external fun nativeDeploy(
        sharedDataDir: String,
        userDataDir: String,
        logDir: String
    ): Boolean

    external fun nativeShutdown()

    external fun nativeCreateSession(): Long
    external fun nativeDestroySession(sessionId: Long)
    external fun nativeSelectSchema(sessionId: Long, schemaId: String): Boolean
    external fun nativeProcessKey(sessionId: Long, keyCode: Int, mask: Int): Boolean
    external fun nativeCommitComposition(sessionId: Long): Boolean
    external fun nativeClearComposition(sessionId: Long)
    external fun nativeGetCommitText(sessionId: Long): String?
    external fun nativeSelectCandidate(sessionId: Long, index: Int): Boolean
    external fun nativeHighlightCandidate(sessionId: Long, index: Int): Boolean
    external fun nativeDeleteCandidate(sessionId: Long, index: Int): Boolean
    external fun nativeSetOption(sessionId: Long, option: String, value: Boolean)
    external fun nativeGetOption(sessionId: Long, option: String): Boolean
    external fun nativeGetVersion(): String
    external fun nativeGetContext(sessionId: Long, maxCandidates: Int): RimeContextSnapshot
}
