package dev.droidflow

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo as Node
import dev.droidflow.core.*
import kotlinx.coroutines.*

/** Handles live for a single traversal only. No tree cache across authorizations. */
class Perception(private val service: AccessibilityService, private val pkg: String) {
    private val lock = service.getSystemService(KeyguardManager::class.java)
    private val screenBounds get() = service.resources.displayMetrics.let { Rect(0,0,it.widthPixels,it.heightPixels) }

    @Suppress("DEPRECATION")
    private fun release(n: Node) { if (Build.VERSION.SDK_INT < 33) n.recycle() }

    @Suppress("DEPRECATION")
    suspend fun collect(expected: Screen? = null, step: Step? = null, authorized: () -> Boolean = { false }): Pair<Screen, Boolean> =
        withContext(Dispatchers.IO) {
            val blocked = Screen(pkg, -1, emptyList(), blocked=true)
            if (lock.isDeviceLocked) return@withContext blocked to false
            val root = service.rootInActiveWindow ?: return@withContext Screen("",-1,emptyList(),blocked=true) to false
            val held = mutableListOf<Node>()
            val nodes = mutableListOf<Element>()
            val bounds = screenBounds
            val window = root.windowId
            var target: Node? = null
            var restricted = false
            val job = coroutineContext.job
            fun walk(node: Node, path: String, depth: Int) {
                held += node
                job.ensureActive()
                if (node.packageName?.toString() != pkg) return
                if (node.isPassword || (Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive)) {
                    restricted = true
                    return
                }
                if (restricted || !node.isVisibleToUser) return
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (!rect.intersect(bounds)) return
                val editable = node.isEditable && node.isEnabled
                val raw = node.text?.toString().orEmpty().take(200)
                val name = Safety.label((node.contentDescription ?: node.hintText ?: if (editable) "" else raw)
                    .toString().take(100))
                val clickable = node.isClickable && node.isEnabled
                if (name.isNotEmpty() || editable || clickable || node.isScrollable) {
                    val id = nodes.size + 1
                    nodes += Element(id, name, if (editable && !node.isShowingHintText) raw else "",
                        clickable, editable, node.isScrollable, if (node.isCheckable) node.isChecked else null,
                        node.isSelected, rect.flattenToString(), node.viewIdResourceName.orEmpty(), path)
                    if (step?.id == id) target = node
                }
                if (depth >= 22) return
                for (i in 0 until node.childCount.coerceAtMost(160)) {
                    if (restricted || held.size >= 260 || nodes.size >= 160) break
                    node.getChild(i)?.let { walk(it,"$path/$i",depth+1) }
                }
            }
            try {
                walk(root,"0",0)
                val snapshot = Screen(root.packageName?.toString().orEmpty(),window,nodes,restricted)
                val node = target
                if (expected == null || step == null || node == null || snapshot != expected ||
                    !Safety.accepts(snapshot,pkg) || !node.refresh() || !node.isVisibleToUser ||
                    node.windowId != window || node.isPassword || lock.isDeviceLocked)
                    return@withContext snapshot to false
                val active = service.rootInActiveWindow ?: return@withContext blocked to false
                val currentBounds = Rect()
                node.getBoundsInScreen(currentBounds)
                val inBounds=currentBounds.intersect(bounds)
                val currentName = Safety.label((node.contentDescription ?: node.hintText ?:
                    if (node.isEditable) "" else node.text?.toString().orEmpty()).toString().take(100))
                val original = expected.nodes.singleOrNull { it.id == step.id }
                val same = inBounds && active.windowId == window && active.packageName?.toString() == pkg &&
                    node.packageName?.toString() == pkg && node.isEnabled &&
                    currentName == original?.name && currentBounds.flattenToString() == original.bounds
                release(active)
                job.ensureActive()
                val accepted = same && authorized() && when (step.action) {
                    Verb.tap -> node.performAction(Node.ACTION_CLICK)
                    Verb.scroll -> node.performAction(Node.ACTION_SCROLL_FORWARD)
                    Verb.type -> node.performAction(Node.ACTION_SET_TEXT, Bundle().apply {
                        putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, step.text)
                    })
                    else -> false
                }
                snapshot to accepted
            } finally {
                held.forEach(::release)
            }
        }
}
