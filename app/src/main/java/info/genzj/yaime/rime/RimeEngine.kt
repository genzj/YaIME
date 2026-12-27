package info.genzj.yaime.rime

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.withContext

/**
 * Thread-safe manager around librime. All native calls run sequentially on a single
 * dedicated dispatcher thread because librime sessions are not thread-safe.
 */
@OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
class RimeEngine(context: Context) {

    private val appContext = context.applicationContext
    private val assetManager = RimeAssetManager(appContext)
    private val rimeDispatcher = newSingleThreadContext("yaime-rime-engine")
    private val scope = CoroutineScope(SupervisorJob() + rimeDispatcher)

    private var sessionId: Long = 0L
    private var currentSchema: RimeSchema = RimeSchema.LUANXU_17
    private var initialized = false

    private val _uiState = MutableStateFlow(RimeUiState())
    val uiState: StateFlow<RimeUiState> = _uiState.asStateFlow()

    suspend fun initialize(): Boolean = withContext(rimeDispatcher) {
        if (initialized && sessionId != 0L) return@withContext true
        _uiState.value = _uiState.value.copy(isDeploying = true, errorMessage = null)
        try {
            val dirs = assetManager.ensureExtracted(forceExtract = false)
            val ok = RimeNative.nativeStartup(
                sharedDataDir = dirs.sharedDir.absolutePath,
                userDataDir = dirs.userDir.absolutePath,
                logDir = dirs.logDir.absolutePath,
                fullCheck = dirs.assetsUpdated
            )
            if (!ok) {
                _uiState.value = _uiState.value.copy(
                    isReady = false,
                    isDeploying = false,
                    errorMessage = "Failed to start RIME engine"
                )
                return@withContext false
            }
            if (assetManager.pruneDeployedDictionarySources(dirs.sharedDir, dirs.userDir)) {
                Log.i(TAG, "Pruned raw dictionary sources after successful deployment")
            }
            sessionId = RimeNative.nativeCreateSession()
            if (sessionId == 0L) {
                _uiState.value = _uiState.value.copy(
                    isReady = false,
                    isDeploying = false,
                    errorMessage = "Failed to create RIME session"
                )
                return@withContext false
            }
            RimeNative.nativeSelectSchema(sessionId, currentSchema.schemaId)
            initialized = true
            _uiState.value = RimeUiState(
                isReady = true,
                isDeploying = false,
                activeSchema = currentSchema
            )
            Log.i(TAG, "RIME initialized (librime ${RimeNative.nativeGetVersion()})")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "RIME initialization error", t)
            _uiState.value = _uiState.value.copy(
                isReady = false,
                isDeploying = false,
                errorMessage = t.message ?: "RIME error"
            )
            false
        }
    }

    suspend fun redeploy(): Boolean = withContext(rimeDispatcher) {
        _uiState.value = _uiState.value.copy(isDeploying = true, errorMessage = null)
        try {
            if (sessionId != 0L) {
                RimeNative.nativeDestroySession(sessionId)
                sessionId = 0L
            }
            val dirs = assetManager.ensureExtracted(forceExtract = true)
            val ok = RimeNative.nativeDeploy(
                sharedDataDir = dirs.sharedDir.absolutePath,
                userDataDir = dirs.userDir.absolutePath,
                logDir = dirs.logDir.absolutePath
            )
            if (ok) {
                if (assetManager.pruneDeployedDictionarySources(dirs.sharedDir, dirs.userDir)) {
                    Log.i(TAG, "Pruned raw dictionary sources after successful redeploy")
                }
                sessionId = RimeNative.nativeCreateSession()
                if (sessionId != 0L) {
                    RimeNative.nativeSelectSchema(sessionId, currentSchema.schemaId)
                }
            }
            initialized = ok && sessionId != 0L
            _uiState.value = RimeUiState(
                isReady = initialized,
                isDeploying = false,
                activeSchema = currentSchema,
                errorMessage = if (initialized) null else "RIME deploy failed"
            )
            initialized
        } catch (t: Throwable) {
            Log.e(TAG, "RIME redeploy error", t)
            _uiState.value = _uiState.value.copy(
                isDeploying = false,
                errorMessage = t.message ?: "Redeploy error"
            )
            false
        }
    }

    suspend fun selectSchema(schema: RimeSchema): RimeUiState = withContext(rimeDispatcher) {
        currentSchema = schema
        if (!initialized || sessionId == 0L) {
            initialize()
        }
        if (sessionId != 0L) {
            RimeNative.nativeClearComposition(sessionId)
            RimeNative.nativeSelectSchema(sessionId, schema.schemaId)
        }
        publishSnapshot()
    }

    suspend fun processKey(keyCode: Int, mask: Int = 0): RimeActionResult = withContext(rimeDispatcher) {
        if (!initialized || sessionId == 0L) {
            if (!initialize()) {
                return@withContext RimeActionResult(false, null, _uiState.value)
            }
        }
        val handled = RimeNative.nativeProcessKey(sessionId, keyCode, mask)
        val committed = RimeNative.nativeGetCommitText(sessionId)
        val resetHighlight = keyCode == KEY_BACKSPACE && currentSchema == RimeSchema.LUANXU_17
        val state = publishSnapshot(resetHighlightAfterBackspace = resetHighlight)
        RimeActionResult(handled = handled, committedText = committed, uiState = state)
    }

    suspend fun selectCandidate(index: Int): RimeActionResult = withContext(rimeDispatcher) {
        if (!initialized || sessionId == 0L) {
            return@withContext RimeActionResult(false, null, _uiState.value)
        }
        val ok = RimeNative.nativeSelectCandidate(sessionId, index)
        val committed = RimeNative.nativeGetCommitText(sessionId)
        val state = publishSnapshot()
        RimeActionResult(handled = ok, committedText = committed, uiState = state)
    }

    suspend fun deleteCandidate(index: Int): RimeDeleteCandidateResult = withContext(rimeDispatcher) {
        val beforeState = _uiState.value
        if (!initialized || sessionId == 0L || index !in beforeState.candidates.indices) {
            return@withContext RimeDeleteCandidateResult(
                deletedText = "",
                outcome = CandidateDeleteOutcome.FAILED,
                uiState = beforeState
            )
        }
        val beforeTexts = beforeState.candidates.map { it.text }
        val targetText = beforeTexts[index]
        val ok = RimeNative.nativeDeleteCandidate(sessionId, index)
        val fetchLimit = beforeTexts.size.coerceAtLeast(DEFAULT_CANDIDATE_LIMIT)
        val afterState = publishSnapshot(maxCandidates = fetchLimit)
        val afterTexts = afterState.candidates.map { it.text }
        val outcome = classifyDeleteOutcome(
            nativeSucceeded = ok,
            targetText = targetText,
            targetIndex = index,
            beforeTexts = beforeTexts,
            afterTexts = afterTexts
        )
        Log.i(TAG, "deleteCandidate(idx=$index, text=$targetText) -> $outcome")
        RimeDeleteCandidateResult(
            deletedText = targetText,
            outcome = outcome,
            uiState = afterState
        )
    }

    suspend fun commitCurrentComposition(): String? = withContext(rimeDispatcher) {
        if (!initialized || sessionId == 0L) return@withContext null
        val committed = if (RimeNative.nativeCommitComposition(sessionId)) {
            RimeNative.nativeGetCommitText(sessionId)
        } else {
            null
        }
        publishSnapshot()
        committed
    }

    suspend fun clearComposition(): RimeUiState = withContext(rimeDispatcher) {
        if (initialized && sessionId != 0L) {
            RimeNative.nativeClearComposition(sessionId)
        }
        publishSnapshot()
    }

    /**
     * Finalizes the active RIME composition purely inside the engine after the host editor has
     * already auto-committed the inline preview (via `finishComposingText()` or focus loss).
     * Records user-dictionary frequency for [candidateIndex] when [commitToLearn] is true,
     * discards any commit text (never writes back to InputConnection), and leaves RIME idle.
     */
    suspend fun finalizeCompositionForAutoCommit(
        candidateIndex: Int? = null,
        commitToLearn: Boolean = true
    ): RimeUiState = withContext(rimeDispatcher) {
        if (!initialized || sessionId == 0L) {
            return@withContext publishSnapshot()
        }
        if (commitToLearn) {
            if (candidateIndex != null) {
                RimeNative.nativeSelectCandidate(sessionId, candidateIndex)
                RimeNative.nativeGetCommitText(sessionId)
            } else if (RimeNative.nativeCommitComposition(sessionId)) {
                RimeNative.nativeGetCommitText(sessionId)
            }
        }
        RimeNative.nativeClearComposition(sessionId)
        publishSnapshot()
    }

    suspend fun loadMoreCandidates(currentCount: Int): RimeUiState = withContext(rimeDispatcher) {
        publishSnapshot(maxCandidates = (currentCount + 60).coerceAtMost(300))
    }

    suspend fun getEngineVersion(): String = withContext(rimeDispatcher) {
        runCatching { RimeNative.nativeGetVersion() }.getOrDefault("unknown")
    }

    fun getBundledRimeIceRevision(): String = assetManager.readBundledRimeIceRevision()

    suspend fun shutdown() = withContext(rimeDispatcher) {
        if (sessionId != 0L) {
            RimeNative.nativeDestroySession(sessionId)
            sessionId = 0L
        }
        if (initialized) {
            RimeNative.nativeShutdown()
            initialized = false
        }
        _uiState.value = RimeUiState()
    }

    private fun publishSnapshot(
        maxCandidates: Int = DEFAULT_CANDIDATE_LIMIT,
        resetHighlightAfterBackspace: Boolean = false
    ): RimeUiState {
        if (!initialized || sessionId == 0L) {
            val empty = RimeUiState(isReady = false, activeSchema = currentSchema)
            _uiState.value = empty
            return empty
        }
        var snap = RimeNative.nativeGetContext(sessionId, maxCandidates)
        // When Backspace undoes a partial candidate selection in Luanxu 17 (e.g. "听sm" -> BS),
        // librime leaves the previously selected single-char candidate highlighted (index > 0),
        // which causes commit_text_preview to leak raw ASCII remainder like "听sm" and highlights
        // a non-first candidate. Reset highlight back to 0 so the full composition is cleanly restored.
        if (resetHighlightAfterBackspace && snap.isComposing && snap.highlightedIndex > 0) {
            if (RimeNative.nativeHighlightCandidate(sessionId, 0)) {
                snap = RimeNative.nativeGetContext(sessionId, maxCandidates)
            }
        }
        val realPinyin = RealPinyinFormatter.format(currentSchema, snap)
        val state = RimeUiState(
            isReady = true,
            isDeploying = false,
            activeSchema = currentSchema,
            rawInput = snap.rawInput,
            preedit = snap.preedit,
            realPinyinHint = realPinyin,
            commitPreview = snap.commitPreview,
            highlightedIndex = snap.highlightedIndex,
            candidates = snap.candidates.toList(),
            hasMoreCandidates = snap.hasMoreCandidates,
            errorMessage = null
        )
        _uiState.value = state
        return state
    }

    companion object {
        private const val TAG = "YaIME-RimeEngine"
        private const val DEFAULT_CANDIDATE_LIMIT = 150

        // X11 / RIME keysym constants
        const val KEY_BACKSPACE = 0xff08
        const val KEY_RETURN = 0xff0d
        const val KEY_ESCAPE = 0xff1b
        const val KEY_SPACE = 0x0020

        internal fun classifyDeleteOutcome(
            nativeSucceeded: Boolean,
            targetText: String,
            targetIndex: Int,
            beforeTexts: List<String>,
            afterTexts: List<String>
        ): CandidateDeleteOutcome {
            if (!nativeSucceeded || targetText.isEmpty()) return CandidateDeleteOutcome.FAILED
            val newIndex = afterTexts.indexOf(targetText)
            return when {
                newIndex < 0 -> CandidateDeleteOutcome.REMOVED
                newIndex != targetIndex || beforeTexts != afterTexts -> CandidateDeleteOutcome.DEMOTED
                else -> CandidateDeleteOutcome.BUILTIN_UNCHANGED
            }
        }
    }
}
