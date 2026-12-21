package info.genzj.yaime.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import info.genzj.yaime.rime.IndexedCandidate

/**
 * Full-keyboard-area scrollable candidate grid opened when the user taps expand (⌄).
 */
class ExpandedCandidateView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var onCandidateSelected: ((Int) -> Unit)? = null
    var onLoadMoreRequested: ((Int) -> Unit)? = null

    private var palette = KeyboardThemePalette.forContext(context)
    private val recycler: RecyclerView
    private val adapter = GridAdapter { idx -> onCandidateSelected?.invoke(idx) }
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

    fun applyPalette(newPalette: KeyboardThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.keyboardBackground)
        adapter.palette = palette
        adapter.notifyDataSetChanged()
    }

    fun submit(candidates: List<IndexedCandidate>, moreAvailable: Boolean) {
        hasMore = moreAvailable
        adapter.submit(candidates)
    }

    private class GridAdapter(
        private val onClick: (Int) -> Unit
    ) : RecyclerView.Adapter<GridAdapter.VH>() {
        var palette: KeyboardThemePalette = KeyboardThemePalette.LIGHT
        private var items: List<IndexedCandidate> = emptyList()

        fun submit(newItems: List<IndexedCandidate>) {
            items = newItems
            notifyDataSetChanged()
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

        override fun onBindViewHolder(holder: VH, position: Int) {
            val d = holder.textView.resources.displayMetrics.density
            val item = items[position]
            holder.textView.text = item.candidate.text
            holder.textView.setTextColor(palette.primaryText)
            holder.textView.background = GradientDrawable().apply {
                cornerRadius = 8f * d
                setColor(palette.normalKeyFill)
            }
            holder.textView.setOnClickListener { onClick(item.originalIndex) }
        }

        override fun getItemCount(): Int = items.size

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)
    }
}
