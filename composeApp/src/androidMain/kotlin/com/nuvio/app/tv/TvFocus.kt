package com.nuvio.app.tv

import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.nuvio.app.tv.link.Field

/**
 * Takes the remote to the nearest thing in a direction when the pages can't: Compose doesn't get from a header that
 * floats over a list into that list, nor out of some text fields. With nothing left to go to, the page scrolls.
 */
internal object TvFocus {
    enum class Way { UP, DOWN, LEFT, RIGHT }

    private class Spot(val node: SemanticsNode, val at: Rect)

    /** True when the remote moved, or the page under it did. */
    fun move(root: ViewGroup, way: Way): Boolean {
        val spots = spots(root)
        val from = spots.firstOrNull { it.focused }
        if (from == null) return first(root)
        // Left leads into the menu, and only Left.
        val upright = way == Way.UP || way == Way.DOWN
        val others = spots.filter { it !== from && !it.at.holds(from.at) && !(upright && it.inMenu(root) != from.inMenu(root)) }
        val ahead = others.mapNotNull { spot -> cost(from.at, spot.at, way)?.let { it to spot } }.sortedBy { it.first }
        return ahead.any { (_, spot) -> spot.take() } || scroll(root, from.at, way)
    }

    /** The first button of a window that just opened. A text field would bring up the keyboard, so those come last. */
    fun first(root: ViewGroup): Boolean {
        val spots = spots(root)
        if (spots.any { it.node.config.getOrNull(SemanticsProperties.Focused) == true }) return true
        return spots.sortedWith(compareBy({ it.node.config.contains(SemanticsActions.SetText) }, { it.at.top }, { it.at.left })).any { it.take() }
    }

    /** Where the remote is, and whether that is in the menu. */
    class Here(val at: Rect, val inMenu: Boolean)

    fun here(root: ViewGroup): Here? = Seen(root).here

    /** The remote is still on a button of a page that something else now covers. */
    fun lost(root: ViewGroup): Boolean = Seen(root).lost

    /**
     * What has the remote at this moment, looked up once for all that asks while a button is handled. Going through a
     * page is most of the work of a press, and measuring everything on it was nearly all of that.
     */
    class Seen(private val root: ViewGroup) {
        private val focused by lazy { nodes(root).filter { (node, _) -> node.config.getOrNull(SemanticsProperties.Focused) == true } }
        val here: Here? by lazy { focused.firstNotNullOfOrNull(::spotOf)?.let { Here(it.at, it.inMenu(root)) } }
        /** Out of sight is only looked through when nothing in sight has the remote, which is rare. */
        val lost: Boolean by lazy { here == null && nodes(root, unseen = true).any { (node, _) -> !node.layoutInfo.isPlaced && node.config.getOrNull(SemanticsProperties.Focused) == true } }
        val onField: Boolean get() = root.findFocus()?.onCheckIsTextEditor() == true || focused.any { (node, _) -> node.config.contains(SemanticsActions.SetText) }
    }

    /**
     * Compose measures to the middle of a whole row, so from a small button at the side it jumps over a wide row of
     * tabs. Up or down from [from] stops at what it jumped over, as long as that is above or below where it started or ended.
     */
    fun stopBetween(root: ViewGroup, from: Here, way: Way) {
        // Where the remote went is known without going through the page, and mostly it is right next to where it was.
        val now = FocusRing.focusedSpot(root)
        if (now.isEmpty) return
        val upper = if (way == Way.DOWN) from.at.bottom else now.bottom.toFloat()
        val lower = if (way == Way.DOWN) now.top.toFloat() else from.at.top
        if (lower - upper < 12f * root.resources.displayMetrics.density) return
        val nodes = nodes(root, between = upper to lower)
        val to = Rect(now.left.toFloat(), now.top.toFloat(), now.right.toFloat(), now.bottom.toFloat())
        if (from.inMenu || to.right <= TvRailWidth.value * root.resources.displayMetrics.density) return
        nodes.mapNotNull(::spotOf).filter { it.node.config.getOrNull(SemanticsProperties.Focused) != true && !it.inMenu(root) && between(from.at, it.at, to, way) }
            .sortedBy { cost(from.at, it.at, way) ?: Float.MAX_VALUE }.any { it.take() }
    }

    fun between(from: Rect, it: Rect, to: Rect, way: Way): Boolean {
        val (upper, lower) = if (way == Way.DOWN) from to to else to to from
        fun over(other: Rect) = it.left < other.right && it.right > other.left
        return it.top >= upper.bottom - 1f && it.bottom <= lower.top + 1f && (over(from) || over(to))
    }

    /** The page under the remote was replaced by another: to what it was on before, or else the first thing in the same column. */
    fun intoPage(root: ViewGroup, before: Rect, known: Offset?) {
        if (known != null && at(root, known.x, known.y)) return
        val spots = spots(root).filter { !it.inMenu(root) && it.at.left < before.right && it.at.right > before.left }
        // Something about as wide as what was pressed, rather than the back arrow above it.
        spots.sortedWith(compareBy({ it.at.width < before.width / 2 }, { it.node.config.contains(SemanticsActions.SetText) }, { it.at.top })).any { it.take() }
    }

    private val Spot.focused get() = node.config.getOrNull(SemanticsProperties.Focused) == true

    private fun Spot.inMenu(root: ViewGroup) =
        at.right <= TvRailWidth.value * root.resources.displayMetrics.density && node.config.getOrNull(SemanticsProperties.Role) == Role.Tab

    /** The remote is on a text field. */
    fun onField(root: ViewGroup): Boolean = Seen(root).onField

    /** The middle of each list handle on the page, and of the one the remote is on. */
    class Handles(val here: Offset?, val all: List<Offset>)

    fun handles(root: ViewGroup): Handles {
        val found = nodes(root).filter { (node, _) -> node.layoutInfo.isPlaced && node.config.any { it.key.name == "TvHandle" } }
        fun middle(seen: Pair<SemanticsNode, Offset>) = seen.first.boundsInRoot.translate(seen.second).center
        return Handles(found.firstOrNull { (node, _) -> node.config.getOrNull(SemanticsProperties.Focused) == true }?.let(::middle), found.map(::middle))
    }

    /** The text field the remote is on, with what it holds. What a password field holds stays on the TV. */
    fun field(root: ViewGroup): Field? = typed(root)?.let { node ->
        val secret = node.config.contains(SemanticsProperties.Password)
        Field(if (secret) "" else node.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty(), secret)
    }

    fun type(root: ViewGroup, text: String, done: Boolean) {
        val node = typed(root) ?: return
        node.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString(text))
        if (done) node.config.getOrNull(SemanticsActions.OnImeAction)?.action?.invoke()
    }

    private fun typed(root: ViewGroup): SemanticsNode? = nodes(root)
        .firstOrNull { (node, _) -> node.config.getOrNull(SemanticsProperties.Focused) == true && node.config.contains(SemanticsActions.SetText) }?.first

    /** What is at the place the remote was at before. */
    fun at(root: ViewGroup, x: Float, y: Float): Boolean =
        spots(root).filter { it.at.contains(Offset(x, y)) }.minByOrNull { it.at.width * it.at.height }?.take() == true

    /** How far [to] is from [from] going [way], or null when it isn't that way. Straight ahead beats nearby. */
    fun cost(from: Rect, to: Rect, way: Way): Float? {
        val ahead = when (way) {
            Way.DOWN -> to.center.y - from.center.y
            Way.UP -> from.center.y - to.center.y
            Way.RIGHT -> to.center.x - from.center.x
            Way.LEFT -> from.center.x - to.center.x
        }
        val upright = way == Way.UP || way == Way.DOWN
        val gap = when (way) {
            Way.DOWN -> to.top - from.bottom
            Way.UP -> from.top - to.bottom
            Way.RIGHT -> to.left - from.right
            Way.LEFT -> from.left - to.right
        }
        val reach = if (upright) minOf(from.height, to.height) else minOf(from.width, to.width)
        // Beside each other isn't above or below each other.
        if (ahead <= 0f || gap < -reach / 2) return null
        val aside = if (upright) maxOf(to.left - from.right, from.left - to.right, 0f) else maxOf(to.top - from.bottom, from.top - to.bottom, 0f)
        return gap.coerceAtLeast(0f) + aside * 2f
    }

    private fun Spot.take(): Boolean = node.config.getOrNull(SemanticsActions.RequestFocus)?.action?.invoke() == true

    private fun Rect.holds(other: Rect) = left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    private fun spots(root: ViewGroup): List<Spot> = nodes(root).mapNotNull(::spotOf)

    private fun spotOf(seen: Pair<SemanticsNode, Offset>): Spot? {
        val (node, shift) = seen
        // The other pages of the menu are still there, out of sight.
        if (!node.layoutInfo.isPlaced || !node.config.contains(SemanticsActions.RequestFocus)) return null
        val at = node.boundsInRoot.translate(shift)
        return if (at.width < 1f || at.height < 1f) null else Spot(node, at)
    }

    private fun scroll(root: ViewGroup, from: Rect, way: Way): Boolean {
        if (way == Way.LEFT || way == Way.RIGHT) return false
        val step = root.height * 0.4f * if (way == Way.DOWN) 1f else -1f
        return nodes(root).mapNotNull { (node, shift) ->
            val range = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.takeIf { node.layoutInfo.isPlaced } ?: return@mapNotNull null
            val more = if ((way == Way.DOWN) != range.reverseScrolling) range.value() < range.maxValue() else range.value() > 0f
            val at = node.boundsInRoot.translate(shift)
            // Only what the remote is in or over, so the menu at the side doesn't move the page next to it.
            if (more && at.overlaps(from)) node to at.width * at.height else null
        }.sortedByDescending { it.second }.any { (node, _) -> node.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, step) == true }
    }

    /**
     * Everything on the page in [root]. Pages that are kept but not shown are left out unless [unseen]: after a while
     * that is most of what there is. With [between], so is what's in rows that don't reach in between those heights.
     */
    private fun nodes(root: ViewGroup, unseen: Boolean = false, between: Pair<Float, Float>? = null): List<Pair<SemanticsNode, Offset>> = buildList {
        fun inside(node: SemanticsNode, shift: Offset) {
            if (!unseen && !node.layoutInfo.isPlaced) return
            add(node to shift)
            if (between != null && node.config.contains(SemanticsProperties.HorizontalScrollAxisRange)) {
                val at = node.boundsInRoot.translate(shift)
                if (at.bottom <= between.first || at.top >= between.second) return
            }
            node.children.forEach { inside(it, shift) }
        }
        val base = IntArray(2).also(root::getLocationInWindow)
        fun look(view: View) {
            if (view.visibility != View.VISIBLE) return
            if (view is RootForTest) {
                val at = IntArray(2).also(view::getLocationInWindow)
                val shift = Offset((at[0] - base[0]).toFloat(), (at[1] - base[1]).toFloat())
                inside(view.semanticsOwner.unmergedRootSemanticsNode, shift)
            }
            if (view is ViewGroup) for (i in 0 until view.childCount) look(view.getChildAt(i))
        }
        look(root)
    }
}
