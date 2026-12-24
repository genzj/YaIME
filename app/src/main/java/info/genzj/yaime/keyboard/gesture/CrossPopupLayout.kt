package info.genzj.yaime.keyboard.gesture

import info.genzj.yaime.keyboard.model.CrossPopupColumn
import info.genzj.yaime.keyboard.model.CrossPopupSpec
import info.genzj.yaime.keyboard.model.PopupOption
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin 2D rectangle in KeyboardView pixel coordinates, shared by both
 * [KeyGestureDetector] hit-testing and [info.genzj.yaime.ui.KeyPopupOverlayView] rendering.
 */
data class PopupRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(x: Float, y: Float): Boolean {
        return x >= left && x <= right && y >= top && y <= bottom
    }

    fun distanceTo(x: Float, y: Float): Float {
        val dx = when {
            x < left -> left - x
            x > right -> x - right
            else -> 0f
        }
        val dy = when {
            y < top -> top - y
            y > bottom -> y - bottom
            else -> 0f
        }
        return hypot(dx, dy)
    }

    fun offset(dx: Float, dy: Float): PopupRect {
        return PopupRect(left + dx, top + dy, right + dx, bottom + dy)
    }
}

enum class CrossArmDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT
}

data class CrossPopupCell(
    val index: Int,
    val option: PopupOption,
    val rect: PopupRect,
    val arm: CrossArmDirection
)

data class CrossPopupArmPanel(
    val arm: CrossArmDirection,
    val bounds: PopupRect
)

data class CrossPopupMetrics(
    val cellWidthPx: Float,
    val minCellWidthPx: Float,
    val oneRowCellHeightPx: Float,
    val twoRowCellHeightPx: Float,
    val minVertCellHeightPx: Float,
    val armGapPx: Float,
    val cellGapPx: Float,
    val panelPaddingPx: Float,
    val edgeMarginPx: Float,
    val cancelDistancePx: Float
) {
    companion object {
        fun fromDensity(density: Float): CrossPopupMetrics {
            val d = density.coerceAtLeast(0.75f)
            return CrossPopupMetrics(
                cellWidthPx = 42f * d,
                minCellWidthPx = 34f * d,
                oneRowCellHeightPx = 42f * d,
                twoRowCellHeightPx = 38f * d,
                minVertCellHeightPx = 32f * d,
                armGapPx = 4f * d,
                cellGapPx = 2f * d,
                panelPaddingPx = 3f * d,
                edgeMarginPx = 6f * d,
                cancelDistancePx = 92f * d
            )
        }
    }
}

/**
 * Fully solved 2D cross popup geometry in KeyboardView pixel coordinates.
 */
data class CrossPopupGeometry(
    val anchorRect: PopupRect,
    val cells: List<CrossPopupCell>,
    val panels: List<CrossPopupArmPanel>,
    val outerBounds: PopupRect,
    val defaultSelectedIndex: Int,
    val cancelDistancePx: Float
) {
    /**
     * Maps a touch coordinate in KeyboardView space to a cell index, or -1 if dragged far outside
     * the cross bounds (canceling commit).
     *
     * Staying inside [anchorRect] (without sliding onto another cell) keeps [defaultSelectedIndex]
     * active so hold-and-release commits the top symbol by default.
     */
    fun hitTest(x: Float, y: Float): Int {
        if (cells.isEmpty()) return -1

        // 1. Far drag outside popup bounding box cancels selection
        val dxOut = when {
            x < outerBounds.left -> outerBounds.left - x
            x > outerBounds.right -> x - outerBounds.right
            else -> 0f
        }
        val dyOut = when {
            y < outerBounds.top -> outerBounds.top - y
            y > outerBounds.bottom -> y - outerBounds.bottom
            else -> 0f
        }
        if (dxOut > cancelDistancePx || dyOut > cancelDistancePx) {
            return -1
        }

        // 2. Direct cell hit
        cells.firstOrNull { it.rect.contains(x, y) }?.let { return it.index }

        // 3. Center deadzone keeps the default (UP) option selected
        if (anchorRect.contains(x, y)) {
            return defaultSelectedIndex
        }

        // 4. Magnetic snap to the nearest cell for gaps and slight arm overshoots
        return cells.minByOrNull { it.rect.distanceTo(x, y) }?.index ?: defaultSelectedIndex
    }
}

/**
 * Pure-Kotlin geometry solver for the 2D four-way cross long-press popup.
 *
 * Invariants:
 * - Centered on [anchorRect] with Up, Down, Left, Right arms.
 * - Default selection targets the primary Up option (or first available if Up is empty).
 * - Side wings with >2 items wrap into compact 2-row grids while keeping uppercase/lowercase
 *   pairs in the same column; side wings with 2 items stay 1-row when width allows, or compact
 *   into 1x2 when only 1 column fits.
 * - When a screen edge leaves insufficient space on one side (horizontal or vertical), that side's
 *   options automatically flip to the opposite arm.
 */
object CrossPopupLayoutSolver {

    private data class PackedColumn(
        val top: PopupOption,
        val bottom: PopupOption? = null
    )

    private data class SideLayoutPlan(
        val isTwoRow: Boolean,
        val columns: List<PackedColumn>,
        val singleRowOptions: List<PopupOption>
    ) {
        val colCount: Int
            get() = if (isTwoRow) columns.size else singleRowOptions.size

        val isEmpty: Boolean
            get() = if (isTwoRow) columns.isEmpty() else singleRowOptions.isEmpty()
    }

    fun solve(
        spec: CrossPopupSpec,
        anchorRect: PopupRect,
        usableBounds: PopupRect,
        metrics: CrossPopupMetrics,
        labelWidthProvider: ((String) -> Float)? = null
    ): CrossPopupGeometry {
        if (spec.isEmpty) {
            return CrossPopupGeometry(
                anchorRect = anchorRect,
                cells = emptyList(),
                panels = emptyList(),
                outerBounds = anchorRect,
                defaultSelectedIndex = -1,
                cancelDistancePx = metrics.cancelDistancePx
            )
        }

        val pad = metrics.panelPaddingPx
        val gap = metrics.armGapPx
        val cellGap = metrics.cellGapPx
        val safeLeft = usableBounds.left + metrics.edgeMarginPx
        val safeRight = usableBounds.right - metrics.edgeMarginPx
        val safeTop = usableBounds.top + metrics.edgeMarginPx
        val safeBottom = usableBounds.bottom - metrics.edgeMarginPx

        // --- 1. Resolve UP / DOWN arms & vertical edge flips ---
        val availTop = (anchorRect.top - gap - pad * 2f - safeTop).coerceAtLeast(0f)
        val availBottom = (safeBottom - (anchorRect.bottom + gap + pad * 2f)).coerceAtLeast(0f)
        val canFitUp = availTop >= metrics.minVertCellHeightPx
        val canFitDown = availBottom >= metrics.minVertCellHeightPx

        var upOptions = spec.up
        var downOptions = spec.down
        val preferredDefaultOption: PopupOption? = spec.up.firstOrNull()
            ?: spec.down.firstOrNull()
            ?: spec.left.firstOrNull()?.primary
            ?: spec.right.firstOrNull()?.primary

        if (downOptions.isNotEmpty() && !canFitDown && canFitUp) {
            upOptions = upOptions + downOptions
            downOptions = emptyList()
        } else if (upOptions.isNotEmpty() && !canFitUp && canFitDown) {
            downOptions = downOptions + upOptions
            upOptions = emptyList()
        }

        val vertCellW = computeArmCellWidth(
            options = upOptions + downOptions,
            baseWidth = max(metrics.cellWidthPx, min(anchorRect.width * 0.88f, metrics.cellWidthPx * 1.25f)),
            maxWidth = (safeRight - safeLeft - pad * 2f).coerceAtLeast(metrics.minCellWidthPx),
            labelWidthProvider = labelWidthProvider,
            metrics = metrics
        )

        val vertCenterX = anchorRect.centerX.coerceIn(
            safeLeft + pad + vertCellW * 0.5f,
            (safeRight - pad - vertCellW * 0.5f).coerceAtLeast(safeLeft + pad + vertCellW * 0.5f)
        )
        val vertPanelLeft = vertCenterX - vertCellW * 0.5f - pad
        val vertPanelRight = vertCenterX + vertCellW * 0.5f + pad

        val cells = mutableListOf<CrossPopupCell>()
        val panels = mutableListOf<CrossPopupArmPanel>()

        // Place UP arm (index 0 closest to key, growing upward)
        if (upOptions.isNotEmpty()) {
            val count = upOptions.size
            val maxPerCellH = if (count > 0) {
                (availTop - cellGap * (count - 1)) / count
            } else {
                metrics.oneRowCellHeightPx
            }
            val cellH = min(metrics.oneRowCellHeightPx, maxPerCellH.coerceAtLeast(metrics.minVertCellHeightPx))
            val totalH = count * cellH + (count - 1) * cellGap
            val bottomEdge = (anchorRect.top - gap - pad).coerceAtMost(safeBottom - pad)
            val topEdge = (bottomEdge - totalH).coerceAtLeast(safeTop + pad)
            val actualBottom = topEdge + totalH

            val cellLeft = vertCenterX - vertCellW * 0.5f
            val cellRight = vertCenterX + vertCellW * 0.5f
            upOptions.forEachIndexed { idx, opt ->
                val cBottom = actualBottom - idx * (cellH + cellGap)
                val cTop = cBottom - cellH
                cells.add(
                    CrossPopupCell(
                        index = cells.size,
                        option = opt,
                        rect = PopupRect(cellLeft, cTop, cellRight, cBottom),
                        arm = CrossArmDirection.UP
                    )
                )
            }
            panels.add(
                CrossPopupArmPanel(
                    arm = CrossArmDirection.UP,
                    bounds = PopupRect(cellLeft - pad, topEdge - pad, cellRight + pad, actualBottom + pad)
                )
            )
        }

        // Place DOWN arm (index 0 closest to key, growing downward)
        if (downOptions.isNotEmpty()) {
            val count = downOptions.size
            val maxPerCellH = if (count > 0) {
                (availBottom - cellGap * (count - 1)) / count
            } else {
                metrics.oneRowCellHeightPx
            }
            val cellH = min(metrics.oneRowCellHeightPx, maxPerCellH.coerceAtLeast(metrics.minVertCellHeightPx))
            val totalH = count * cellH + (count - 1) * cellGap
            val topEdge = (anchorRect.bottom + gap + pad).coerceAtLeast(safeTop + pad)
            val bottomEdge = (topEdge + totalH).coerceAtMost(safeBottom - pad)
            val actualTop = bottomEdge - totalH

            val cellLeft = vertCenterX - vertCellW * 0.5f
            val cellRight = vertCenterX + vertCellW * 0.5f
            downOptions.forEachIndexed { idx, opt ->
                val cTop = actualTop + idx * (cellH + cellGap)
                val cBottom = cTop + cellH
                cells.add(
                    CrossPopupCell(
                        index = cells.size,
                        option = opt,
                        rect = PopupRect(cellLeft, cTop, cellRight, cBottom),
                        arm = CrossArmDirection.DOWN
                    )
                )
            }
            panels.add(
                CrossPopupArmPanel(
                    arm = CrossArmDirection.DOWN,
                    bounds = PopupRect(cellLeft - pad, actualTop - pad, cellRight + pad, bottomEdge + pad)
                )
            )
        }

        // --- 2. Resolve LEFT / RIGHT wings & horizontal edge flips ---
        val hasVertArm = upOptions.isNotEmpty() || downOptions.isNotEmpty()
        val exclusionLeft = if (hasVertArm) min(anchorRect.left, vertPanelLeft) else anchorRect.left
        val exclusionRight = if (hasVertArm) max(anchorRect.right, vertPanelRight) else anchorRect.right

        val availLeftInner = (exclusionLeft - gap - pad * 2f - safeLeft).coerceAtLeast(0f)
        val availRightInner = (safeRight - (exclusionRight + gap + pad * 2f)).coerceAtLeast(0f)

        val maxLeftCols = computeMaxCols(availLeftInner, metrics.minCellWidthPx, cellGap)
        val maxRightCols = computeMaxCols(availRightInner, metrics.minCellWidthPx, cellGap)

        var leftCols = spec.left
        var rightCols = spec.right

        // Screen edge with zero room on one side -> move all of that side to the opposite side
        if (leftCols.isNotEmpty() && maxLeftCols == 0 && maxRightCols > 0) {
            rightCols = leftCols + rightCols
            leftCols = emptyList()
        } else if (rightCols.isNotEmpty() && maxRightCols == 0 && maxLeftCols > 0) {
            leftCols = leftCols + rightCols
            rightCols = emptyList()
        } else {
            // Near-edge overflow: if a wing even in 2-row form exceeds available columns while the
            // opposite side has spare capacity, swap sides if both then fit cleanly, or spill
            // columns across until the cramped side fits.
            val leftMinCols = minTwoRowCols(leftCols)
            val rightMinCols = minTwoRowCols(rightCols)
            if (leftMinCols > maxLeftCols && rightMinCols <= maxRightCols && maxRightCols > maxLeftCols) {
                if (rightMinCols <= maxLeftCols && leftMinCols <= maxRightCols) {
                    val tmp = leftCols
                    leftCols = rightCols
                    rightCols = tmp
                } else {
                    val moved = mutableListOf<CrossPopupColumn>()
                    val remaining = leftCols.toMutableList()
                    while (minTwoRowCols(remaining) > maxLeftCols && remaining.isNotEmpty()) {
                        moved.add(0, remaining.removeAt(remaining.lastIndex))
                    }
                    leftCols = remaining
                    rightCols = moved + rightCols
                }
            } else if (rightMinCols > maxRightCols && leftMinCols <= maxLeftCols && maxLeftCols > maxRightCols) {
                if (leftMinCols <= maxRightCols && rightMinCols <= maxLeftCols) {
                    val tmp = leftCols
                    leftCols = rightCols
                    rightCols = tmp
                } else {
                    val moved = mutableListOf<CrossPopupColumn>()
                    val remaining = rightCols.toMutableList()
                    while (minTwoRowCols(remaining) > maxRightCols && remaining.isNotEmpty()) {
                        moved.add(0, remaining.removeAt(remaining.lastIndex))
                    }
                    rightCols = remaining
                    leftCols = leftCols + moved
                }
            }
        }

        // Build side plans (1-row when <=2 items and fits; 2-row when >2 items or 2 items in 1 col)
        val leftPlan = buildSidePlan(leftCols, availLeftInner, metrics)
        val rightPlan = buildSidePlan(rightCols, availRightInner, metrics)

        // Place LEFT wing
        if (!leftPlan.isEmpty) {
            placeSideWing(
                arm = CrossArmDirection.LEFT,
                plan = leftPlan,
                anchorRect = anchorRect,
                edgeAnchorX = exclusionLeft - gap,
                availInnerWidth = availLeftInner,
                safeLeft = safeLeft,
                safeRight = safeRight,
                safeTop = safeTop,
                safeBottom = safeBottom,
                metrics = metrics,
                labelWidthProvider = labelWidthProvider,
                cellsOut = cells,
                panelsOut = panels
            )
        }

        // Place RIGHT wing
        if (!rightPlan.isEmpty) {
            placeSideWing(
                arm = CrossArmDirection.RIGHT,
                plan = rightPlan,
                anchorRect = anchorRect,
                edgeAnchorX = exclusionRight + gap,
                availInnerWidth = availRightInner,
                safeLeft = safeLeft,
                safeRight = safeRight,
                safeTop = safeTop,
                safeBottom = safeBottom,
                metrics = metrics,
                labelWidthProvider = labelWidthProvider,
                cellsOut = cells,
                panelsOut = panels
            )
        }

        // Compute outer bounds and default selection index
        var outL = anchorRect.left
        var outT = anchorRect.top
        var outR = anchorRect.right
        var outB = anchorRect.bottom
        for (p in panels) {
            outL = min(outL, p.bounds.left)
            outT = min(outT, p.bounds.top)
            outR = max(outR, p.bounds.right)
            outB = max(outB, p.bounds.bottom)
        }

        val defaultIdx = if (preferredDefaultOption != null) {
            cells.indexOfFirst { it.option == preferredDefaultOption }.takeIf { it >= 0 }
                ?: if (cells.isNotEmpty()) 0 else -1
        } else {
            if (cells.isNotEmpty()) 0 else -1
        }

        return CrossPopupGeometry(
            anchorRect = anchorRect,
            cells = cells,
            panels = panels,
            outerBounds = PopupRect(outL, outT, outR, outB),
            defaultSelectedIndex = defaultIdx,
            cancelDistancePx = metrics.cancelDistancePx
        )
    }

    private fun computeMaxCols(availInner: Float, minCellW: Float, cellGap: Float): Int {
        if (availInner < minCellW) return 0
        return floor((availInner + cellGap) / (minCellW + cellGap)).toInt().coerceAtLeast(0)
    }

    private fun minTwoRowCols(cols: List<CrossPopupColumn>): Int {
        if (cols.isEmpty()) return 0
        return packIntoTwoRows(cols).size
    }

    private fun buildSidePlan(
        cols: List<CrossPopupColumn>,
        availInnerWidth: Float,
        metrics: CrossPopupMetrics
    ): SideLayoutPlan {
        if (cols.isEmpty()) {
            return SideLayoutPlan(isTwoRow = false, columns = emptyList(), singleRowOptions = emptyList())
        }
        val flat = cols.flatMap { it.options }
        val total = flat.size

        if (total == 1) {
            return SideLayoutPlan(isTwoRow = false, columns = emptyList(), singleRowOptions = flat)
        }
        if (total == 2) {
            val twoColOneRowWidth = 2f * metrics.cellWidthPx + metrics.cellGapPx
            val minTwoColWidth = 2f * metrics.minCellWidthPx + metrics.cellGapPx
            return if (availInnerWidth >= minTwoColWidth || availInnerWidth >= twoColOneRowWidth) {
                SideLayoutPlan(isTwoRow = false, columns = emptyList(), singleRowOptions = flat)
            } else {
                // Only 1 column fits horizontally (e.g. near-edge Col 1 / Col 4): compact into 1x2
                SideLayoutPlan(
                    isTwoRow = true,
                    columns = listOf(PackedColumn(flat[0], flat[1])),
                    singleRowOptions = emptyList()
                )
            }
        }

        // >2 items -> compact 2-row wing
        return SideLayoutPlan(
            isTwoRow = true,
            columns = packIntoTwoRows(cols),
            singleRowOptions = emptyList()
        )
    }

    /**
     * Packs columns into a compact 2-row layout while strictly preserving paired columns
     * (e.g. lowercase/uppercase pairs stay vertically aligned in the same column).
     * Contiguous runs of singletons (e.g. accented letters) fill top row left-to-right, then bottom row.
     */
    private fun packIntoTwoRows(cols: List<CrossPopupColumn>): List<PackedColumn> {
        val result = mutableListOf<PackedColumn>()
        val pendingSingletons = mutableListOf<PopupOption>()

        fun flushSingletons() {
            if (pendingSingletons.isEmpty()) return
            val count = pendingSingletons.size
            val colCount = ceil(count / 2.0).toInt()
            for (c in 0 until colCount) {
                val top = pendingSingletons[c]
                val bottomIdx = colCount + c
                val bottom = if (bottomIdx < count) pendingSingletons[bottomIdx] else null
                result.add(PackedColumn(top = top, bottom = bottom))
            }
            pendingSingletons.clear()
        }

        for (col in cols) {
            if (col.secondary != null) {
                flushSingletons()
                result.add(PackedColumn(top = col.primary, bottom = col.secondary))
            } else {
                pendingSingletons.add(col.primary)
            }
        }
        flushSingletons()
        return result
    }

    private fun computeArmCellWidth(
        options: List<PopupOption>,
        baseWidth: Float,
        maxWidth: Float,
        labelWidthProvider: ((String) -> Float)?,
        metrics: CrossPopupMetrics
    ): Float {
        var desired = baseWidth
        if (options.any { it.label.length > 2 }) {
            val extra = metrics.cellWidthPx * 0.45f
            val measured = if (labelWidthProvider != null) {
                options.maxOfOrNull { labelWidthProvider(it.label) } ?: 0f
            } else {
                options.maxOfOrNull { it.label.length * metrics.cellWidthPx * 0.34f } ?: 0f
            }
            desired = max(desired, measured + extra)
        }
        return desired.coerceIn(metrics.minCellWidthPx, max(metrics.minCellWidthPx, maxWidth))
    }

    private fun placeSideWing(
        arm: CrossArmDirection,
        plan: SideLayoutPlan,
        anchorRect: PopupRect,
        edgeAnchorX: Float,
        availInnerWidth: Float,
        safeLeft: Float,
        safeRight: Float,
        safeTop: Float,
        safeBottom: Float,
        metrics: CrossPopupMetrics,
        labelWidthProvider: ((String) -> Float)?,
        cellsOut: MutableList<CrossPopupCell>,
        panelsOut: MutableList<CrossPopupArmPanel>
    ) {
        val pad = metrics.panelPaddingPx
        val cellGap = metrics.cellGapPx
        val colCount = plan.colCount.coerceAtLeast(1)
        val allOpts = if (plan.isTwoRow) {
            plan.columns.flatMap { col -> listOfNotNull(col.top, col.bottom) }
        } else {
            plan.singleRowOptions
        }

        val maxCellWForAvail = if (availInnerWidth > 0f) {
            (availInnerWidth - cellGap * (colCount - 1)) / colCount
        } else {
            metrics.minCellWidthPx
        }
        val desiredCellW = computeArmCellWidth(
            options = allOpts,
            baseWidth = metrics.cellWidthPx,
            maxWidth = (safeRight - safeLeft - pad * 2f) / colCount,
            labelWidthProvider = labelWidthProvider,
            metrics = metrics
        )
        val cellW = min(desiredCellW, maxCellWForAvail.coerceAtLeast(metrics.minCellWidthPx * 0.85f))
            .coerceAtLeast(metrics.minCellWidthPx * 0.85f)
        val totalW = colCount * cellW + (colCount - 1) * cellGap

        val cellH = if (plan.isTwoRow) metrics.twoRowCellHeightPx else metrics.oneRowCellHeightPx
        val totalH = if (plan.isTwoRow) 2f * cellH + cellGap else cellH

        val panelLeft: Float
        val panelRight: Float
        if (arm == CrossArmDirection.LEFT) {
            val idealRight = edgeAnchorX
            val clampedLeft = (idealRight - (totalW + pad * 2f)).coerceAtLeast(safeLeft)
            panelLeft = clampedLeft
            panelRight = clampedLeft + totalW + pad * 2f
        } else {
            val idealLeft = edgeAnchorX
            val maxPanelLeft = (safeRight - (totalW + pad * 2f)).coerceAtLeast(safeLeft)
            panelLeft = idealLeft.coerceAtMost(maxPanelLeft)
            panelRight = panelLeft + totalW + pad * 2f
        }

        val idealTop = anchorRect.centerY - (totalH + pad * 2f) * 0.5f
        val maxPanelTop = (safeBottom - (totalH + pad * 2f)).coerceAtLeast(safeTop)
        val panelTop = idealTop.coerceIn(safeTop, maxPanelTop)
        val panelBottom = panelTop + totalH + pad * 2f

        val contentLeft = panelLeft + pad
        val contentTop = panelTop + pad

        if (plan.isTwoRow) {
            plan.columns.forEachIndexed { c, col ->
                val l = contentLeft + c * (cellW + cellGap)
                val r = l + cellW
                cellsOut.add(
                    CrossPopupCell(
                        index = cellsOut.size,
                        option = col.top,
                        rect = PopupRect(l, contentTop, r, contentTop + cellH),
                        arm = arm
                    )
                )
                if (col.bottom != null) {
                    val bTop = contentTop + cellH + cellGap
                    cellsOut.add(
                        CrossPopupCell(
                            index = cellsOut.size,
                            option = col.bottom,
                            rect = PopupRect(l, bTop, r, bTop + cellH),
                            arm = arm
                        )
                    )
                }
            }
        } else {
            plan.singleRowOptions.forEachIndexed { c, opt ->
                val l = contentLeft + c * (cellW + cellGap)
                val r = l + cellW
                cellsOut.add(
                    CrossPopupCell(
                        index = cellsOut.size,
                        option = opt,
                        rect = PopupRect(l, contentTop, r, contentTop + cellH),
                        arm = arm
                    )
                )
            }
        }

        panelsOut.add(
            CrossPopupArmPanel(
                arm = arm,
                bounds = PopupRect(panelLeft, panelTop, panelRight, panelBottom)
            )
        )
    }
}
