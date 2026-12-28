package info.genzj.yaime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import info.genzj.yaime.keyboard.gesture.CandidateDeleteGestureConfig
import info.genzj.yaime.keyboard.gesture.CandidateDeleteGestureTracker
import info.genzj.yaime.keyboard.gesture.CandidateDragAction
import info.genzj.yaime.rime.IndexedCandidate
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette

/**
 * Full-keyboard-area scrollable candidate grid opened when the user taps expand (⌄).
 */
class ExpandedCandidateView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var onCandidateSelected: ((Int) -> Unit)? = null
    var onCandidateDragDeleteListener: CandidateDragDeleteListener? = null
    var onLoadMoreRequested: ((Int) -> Unit)? = null

    private var palette = ThemeCatalog.resolveForContext(context)
    private val recycler: RecyclerView
    private val adapter = GridAdapter(
        onClick = { idx -> onCandidateSelected?.invoke(idx) },
        dragDeleteListenerProvider = { onCandidateDragDeleteListener }
    )
    private var hasMore = false

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.keyboardBackground)

        val gridLayoutManager = GridLayoutManager(context, 4)
        recycler = RecyclerView(context).apply {
            layoutManager = gridLayoutManager
            adapter = this@ExpandedCandidateView.adapter
            itemAnimator = null
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    if (hasMore && !rv.canScrollVertically(1)) {
                        onLoadMoreRequested?.invoke(this@ExpandedCandidateView.adapter.itemCount)
                    }
                }
            })
        }
        addView(recycler, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun applyPalette(newPalette: ThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.keyboardBackground)
        adapter.palette = palette
        adapter.notifyDataSetChanged()
    }

    fun submit(
        candidates: List<IndexedCandidate>,
        moreAvailable: Boolean,
        uppercaseCandidates: Boolean = false
    ) {
        hasMore = moreAvailable
        adapter.submit(candidates, uppercaseCandidates)
    }

    fun cancelActiveCandidateDrag() {
        adapter.cancelActiveDrag()
    }

    private class GridAdapter(
        private val onClick: (Int) -> Unit,
        private val dragDeleteListenerProvider: () -> CandidateDragDeleteListener?
    ) : RecyclerView.Adapter<GridAdapter.VH>() {
        var palette: ThemePalette = ThemeCatalog.DEFAULT.light
        private var items: List<IndexedCandidate> = emptyList()
        private var uppercaseLabels: Boolean = false
        private var activeView: View? = null
        private var activeTracker: CandidateDeleteGestureTracker? = null
        private var activeLongPressRunnable: Runnable? = null

        fun submit(newItems: List<IndexedCandidate>, uppercaseLabels: Boolean = false) {
            cancelActiveDrag()
            items = newItems
            this.uppercaseLabels = uppercaseLabels
            notifyDataSetChanged()
        }

        fun cancelActiveDrag() {
            val view = activeView
            val runnable = activeLongPressRunnable
            if (view != null && runnable != null) {
                view.removeCallbacks(runnable)
            }
            view?.alpha = 1f
            view?.parent?.requestDisallowInterceptTouchEvent(false)
            val action = activeTracker?.onCancel()
            activeView = null
            activeTracker = null
            activeLongPressRunnable = null
            if (action is CandidateDragAction.DragCancelled) {
                dragDeleteListenerProvider()?.onCandidateDragCancelled()
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val d = parent.resources.displayMetrics.density
            val tv = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (46 * d).toInt()
                ).apply {
                    val m = (3 * d).toInt()
                    setMargins(m, m, m, m)
                }
            }
            return VH(tv)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onBindViewHolder(holder: VH, position: Int) {
            val tv = holder.textView
            val d = tv.resources.displayMetrics.density
            val item = items[position]
            tv.alpha = 1f
            tv.text = if (uppercaseLabels) item.candidate.text.uppercase() else item.candidate.text
            tv.setTextColor(palette.primaryText)
            tv.background = GradientDrawable().apply {
                cornerRadius = 8f * d
                setColor(palette.normalKeyFill)
            }

            val touchSlop = ViewConfiguration.get(tv.context).scaledTouchSlop.toFloat().coerceAtLeast(6f * d)
            // Expanded grid scrolls vertically, so drag-to-delete engages via long-press then drag up.
            val tracker = CandidateDeleteGestureTracker(
                CandidateDeleteGestureConfig(
                    touchSlopPx = touchSlop,
                    immediateDragUpThresholdPx = touchSlop * 1.1f,
                    verticalDominanceRatio = 1.25f,
                    dropZoneDisarmHysteresisPx = 10f * d,
                    allowImmediateUpDrag = false
                )
            )
            val longPressRunnable = Runnable {
                val listener = dragDeleteListenerProvider() ?: return@Runnable
                val action = tracker.onLongPressTimeout(listener.getDropZoneArmRawY())
                if (action is CandidateDragAction.DragStarted) {
                    tv.parent?.requestDisallowInterceptTouchEvent(true)
                    tv.alpha = 0.32f
                    listener.onCandidateDragStarted(
                        originalIndex = action.candidateIndex,
                        candidateText = action.candidateText,
                        rawX = action.rawX,
                        rawY = action.rawY,
                        isArmed = action.isArmed
                    )
                }
            }

            tv.setOnTouchListener { v, event ->
                val listener = dragDeleteListenerProvider()
                if (listener == null) {
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        onClick(item.originalIndex)
                    }
                    return@setOnTouchListener true
                }
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        cancelActiveDrag()
                        activeView = v
                        activeTracker = tracker
                        activeLongPressRunnable = longPressRunnable
                        tracker.onDown(item.originalIndex, item.candidate.text, event.rawX, event.rawY)
                        v.postDelayed(longPressRunnable, LONG_PRESS_DRAG_TIMEOUT_MS)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        when (val action = tracker.onMove(event.rawX, event.rawY, listener.getDropZoneArmRawY())) {
                            CandidateDragAction.CancelPending -> {
                                v.removeCallbacks(longPressRunnable)
                            }
                            is CandidateDragAction.DragMoved -> {
                                listener.onCandidateDragMoved(
                                    rawX = action.rawX,
                                    rawY = action.rawY,
                                    isArmed = action.isArmed,
                                    armedChanged = action.armedChanged
                                )
                            }
                            else -> Unit
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        v.removeCallbacks(longPressRunnable)
                        v.alpha = 1f
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        if (activeView === v) {
                            activeView = null
                            activeTracker = null
                            activeLongPressRunnable = null
                        }
                        when (val action = tracker.onUp(event.rawX, event.rawY, listener.getDropZoneArmRawY())) {
                            is CandidateDragAction.Tap -> onClick(action.candidateIndex)
                            is CandidateDragAction.ConfirmDelete -> {
                                listener.onCandidateDeleteConfirmed(action.candidateIndex, action.candidateText)
                            }
                            CandidateDragAction.DragCancelled -> listener.onCandidateDragCancelled()
                            else -> Unit
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        v.removeCallbacks(longPressRunnable)
                        v.alpha = 1f
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        if (activeView === v) {
                            activeView = null
                            activeTracker = null
                            activeLongPressRunnable = null
                        }
                        if (tracker.onCancel() is CandidateDragAction.DragCancelled) {
                            listener.onCandidateDragCancelled()
                        }
                        true
                    }
                    else -> false
                }
            }
        }

        override fun getItemCount(): Int = items.size

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)

        companion object {
            private const val LONG_PRESS_DRAG_TIMEOUT_MS = 280L
        }
    }
}
