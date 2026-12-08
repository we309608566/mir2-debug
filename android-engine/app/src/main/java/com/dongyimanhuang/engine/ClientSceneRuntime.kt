package com.dongyimanhuang.engine

/**
 * Android scene/control model mirrors the original Delphi TDrawScreen/TControl
 * ownership contract. Layout is parent-local; drawing is parent-first and hit
 * testing is reverse draw order. Android Views are render/input adapters only.
 */
enum class ClientSceneId {
    INTRO, LOGIN, SELECT_COUNTRY, SELECT_CHARACTER, CREATE_CHARACTER,
    LOADING, LOGIN_NOTICE, GAME, MAIN_MENU, RESOURCE_PREVIEW, REGISTER, LOGIN_GATE
}

data class UiPoint(val x: Float, val y: Float)
data class UiSize(val width: Float, val height: Float)
data class UiRect(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun contains(point: UiPoint): Boolean =
        point.x >= x && point.y >= y && point.x < x + width && point.y < y + height
}

data class UiArtworkRef(val library: String, val imageIndex: Int)

open class ClientUiNode(
    val name: String,
    var bounds: UiRect = UiRect(0f, 0f, 0f, 0f),
    var visible: Boolean = true,
    var enabled: Boolean = true,
    var clipChildren: Boolean = true,
    var artwork: UiArtworkRef? = null,
    var onActivate: (() -> Unit)? = null
) {
    var parent: ClientUiNode? = null
        private set

    var onPointerDown: ((UiPoint) -> Boolean)? = null
    var onPointerMove: ((UiPoint) -> Boolean)? = null
    var onPointerUp: ((UiPoint) -> Boolean)? = null
    var onPointerCancel: ((UiPoint) -> Boolean)? = null
    var hitTestFilter: ((UiPoint) -> Boolean)? = null
    var focusable: Boolean = false
    var onKeyDown: ((Int) -> Boolean)? = null
    var onKeyUp: ((Int) -> Boolean)? = null

    private val mutableChildren = mutableListOf<ClientUiNode>()
    val children: List<ClientUiNode> get() = mutableChildren

    fun add(child: ClientUiNode): ClientUiNode {
        require(child !== this) { "A UI node cannot parent itself" }
        require(child.parent == null) { "A UI node cannot have multiple parents" }
        var ancestor: ClientUiNode? = this
        while (ancestor != null) {
            require(ancestor !== child) { "Adding this node would create a UI cycle" }
            ancestor = ancestor.parent
        }
        child.parent = this
        mutableChildren += child
        return child
    }

    fun remove(child: ClientUiNode): Boolean {
        val removed = mutableChildren.remove(child)
        if (removed) child.parent = null
        return removed
    }

    fun bringChildToFront(child: ClientUiNode): Boolean {
        if (!mutableChildren.remove(child)) return false
        mutableChildren += child
        return true
    }

    fun clearChildren() {
        mutableChildren.forEach { it.parent = null }
        mutableChildren.clear()
    }

    fun absoluteOrigin(): UiPoint {
        var x = 0f
        var y = 0f
        var node: ClientUiNode? = this
        while (node != null) {
            x += node.bounds.x
            y += node.bounds.y
            node = node.parent
        }
        return UiPoint(x, y)
    }

    fun absoluteBounds(parentOrigin: UiPoint = UiPoint(0f, 0f)): UiRect =
        UiRect(parentOrigin.x + bounds.x, parentOrigin.y + bounds.y, bounds.width, bounds.height)

    fun hitTest(pointInScene: UiPoint, parentOrigin: UiPoint = UiPoint(0f, 0f)): ClientUiNode? {
        if (!visible || !enabled) return null
        val origin = UiPoint(parentOrigin.x + bounds.x, parentOrigin.y + bounds.y)
        val inside = UiRect(origin.x, origin.y, bounds.width, bounds.height).contains(pointInScene)
        if (clipChildren && !inside) return null
        for (child in mutableChildren.asReversed()) {
            child.hitTest(pointInScene, origin)?.let { return it }
        }
        val localPoint = UiPoint(pointInScene.x - origin.x, pointInScene.y - origin.y)
        return this.takeIf {
            inside &&
                (focusable || onActivate != null || onPointerDown != null ||
                    onPointerMove != null || onPointerUp != null || onPointerCancel != null) &&
                (hitTestFilter?.invoke(localPoint) ?: true)
        }
    }

    /** Flatten in Delphi manager order: parent first, children in insertion order. */
    fun drawOrder(output: MutableList<ClientUiNode>) {
        if (!visible) return
        output += this
        mutableChildren.forEach { it.drawOrder(output) }
    }

    internal fun topModalWindow(): ClientUiWindow? {
        // A descendant modal is not active when any ancestor is hidden or disabled.
        // Modal lookup bypasses ordinary hitTest traversal, so enforce the same
        // ancestor eligibility here before considering child windows.
        if (!visible || !enabled) return null
        for (child in mutableChildren.asReversed()) {
            child.topModalWindow()?.let { return it }
        }
        return (this as? ClientUiWindow)?.takeIf { it.visible && it.modal }
    }
}

class ClientUiWindow(
    name: String,
    bounds: UiRect = UiRect(0f, 0f, 0f, 0f),
    visible: Boolean = true,
    enabled: Boolean = true,
    artwork: UiArtworkRef? = null,
    onActivate: (() -> Unit)? = null,
    var modal: Boolean = false,
    var floating: Boolean = false
) : ClientUiNode(name, bounds, visible, enabled, true, artwork, onActivate) {
    fun show() {
        visible = true
        if (floating) parent?.bringChildToFront(this)
    }
}

interface ClientScene {
    val id: ClientSceneId
    val controls: ClientUiNode
    fun open() {}
    fun close() {}
    fun update(deltaMillis: Long) {}
    fun draw(): List<ClientUiNode> {
        val ordered = mutableListOf<ClientUiNode>()
        controls.drawOrder(ordered)
        return ordered
    }
}

class ClientSceneRuntime(
    private val scenes: Map<ClientSceneId, ClientScene>,
    private val onTransition: (ClientSceneId?) -> Unit = {}
) {
    var current: ClientScene? = null
        private set
    private var lastUpdateMillis: Long? = null
    private var capturedNode: ClientUiNode? = null
    private var capturedPointerPoint: UiPoint? = null
    private var focusedNode: ClientUiNode? = null
    private var sceneGeneration: Long = 0

    init {
        require(scenes.keys == scenes.values.map { it.id }.toSet()) {
            "Scene registry keys must match each scene's declared id"
        }
    }

    @Synchronized
    fun registeredScenes(): Set<ClientSceneId> = scenes.keys.toSet()

    @Synchronized
    fun currentControls(): ClientUiNode? = current?.controls

    @Synchronized
    fun changeScene(next: ClientSceneId) {
        val destination = scenes[next] ?: error("No scene registered for $next")
        if (current === destination) return
        capturedNode = null
        capturedPointerPoint = null
        focusedNode = null
        sceneGeneration++
        current?.close()
        current = destination
        lastUpdateMillis = null
        onTransition(next)
        destination.open()
    }

    @Synchronized
    fun update(nowMillis: Long) {
        val scene = current ?: return
        val previous = lastUpdateMillis
        lastUpdateMillis = nowMillis
        scene.update(if (previous == null) 0L else (nowMillis - previous).coerceAtLeast(0L))
    }

    @Synchronized
    fun drawOrder(): List<ClientUiNode> = current?.draw().orEmpty()

    private fun dispatchBubbling(target: ClientUiNode, point: UiPoint, phase: Int, generation: Long) {
        val root = current?.controls ?: return
        var node: ClientUiNode? = target
        while (node != null && generation == sceneGeneration && isWithin(root, node)) {
            val origin = node.absoluteOrigin()
            val local = UiPoint(point.x - origin.x, point.y - origin.y)
            val consumed = when (phase) {
                0 -> node.onPointerDown?.invoke(local)
                1 -> node.onPointerMove?.invoke(local)
                2 -> node.onPointerUp?.invoke(local)
                else -> node.onPointerCancel?.invoke(local)
            } ?: false
            if (consumed) return
            node = node.parent
        }
    }

    @Synchronized
    fun pointerDown(point: UiPoint): Boolean {
        // A new down event must not silently replace an earlier captured gesture.
        // Cancel it first so drag controls (including the virtual joystick) can
        // release pressed state and stop continuous actions deterministically.
        if (capturedNode != null) pointerCancel()
        val scene = current ?: return false
        val modal = scene.controls.topModalWindow()
        val target = if (modal != null) {
            val parentOrigin = modal.parent?.absoluteOrigin() ?: UiPoint(0f, 0f)
            modal.hitTest(point, parentOrigin) ?: return true // modal window blocks the scene behind it
        } else {
            scene.controls.hitTest(point) ?: return false
        }
        capturedNode = target
        capturedPointerPoint = point
        if (target.focusable) setFocus(target)
        val generation = sceneGeneration
        dispatchBubbling(target, point, 0, generation)
        // A pointer handler may detach its own control without transitioning scenes.
        if (generation != sceneGeneration || current?.controls?.let { isWithin(it, target) } != true) {
            capturedNode = null
            capturedPointerPoint = null
        }
        return true
    }

    @Synchronized
    fun pointerMove(point: UiPoint): Boolean {
        val target = capturedNode ?: return false
        val root = current?.controls
        if (root == null || !isWithin(root, target)) {
            capturedNode = null
            capturedPointerPoint = null
            return false
        }
        capturedPointerPoint = point
        dispatchBubbling(target, point, 1, sceneGeneration)
        return true
    }

    @Synchronized
    fun pointerUp(point: UiPoint): Boolean {
        val target = capturedNode ?: return false
        val scene = current
        if (scene == null || !isWithin(scene.controls, target)) {
            capturedNode = null
            capturedPointerPoint = null
            return false
        }
        val modal = scene?.controls?.topModalWindow()
        val releaseTarget = if (scene == null) null else if (modal != null) {
            val parentOrigin = modal.parent?.absoluteOrigin() ?: UiPoint(0f, 0f)
            modal.hitTest(point, parentOrigin)
        } else {
            scene.controls.hitTest(point)
        }
        val shouldActivate = releaseTarget === target
        capturedNode = null
        capturedPointerPoint = null
        val generation = sceneGeneration
        dispatchBubbling(target, point, 2, generation)
        // Match the native manager: only activate a control that still belongs
        // to the active scene after its pointer-up handlers have run.
        val activeRoot = current?.controls
        if (generation == sceneGeneration && shouldActivate &&
            activeRoot != null && isWithin(activeRoot, target)) target.onActivate?.invoke()
        return true
    }

    @Synchronized
    fun pointerCancel() {
        val target = capturedNode ?: return
        val point = capturedPointerPoint ?: target.absoluteOrigin()
        capturedNode = null
        capturedPointerPoint = null
        val root = current?.controls ?: return
        if (isWithin(root, target)) {
            dispatchBubbling(target, point, 3, sceneGeneration)
        }
    }

    @Synchronized
    fun setFocus(node: ClientUiNode?): Boolean {
        if (node == null) {
            focusedNode = null
            return true
        }
        val scene = current ?: return false
        if (!node.focusable) return false
        // Focus eligibility follows the full Delphi control ancestry, not just
        // the leaf control's own flags.
        var ancestor: ClientUiNode? = node
        while (ancestor != null) {
            if (!ancestor.visible || !ancestor.enabled) return false
            ancestor = ancestor.parent
        }
        fun contains(root: ClientUiNode, candidate: ClientUiNode): Boolean =
            root === candidate || root.children.any { contains(it, candidate) }
        if (!contains(scene.controls, node)) return false
        val modal = scene.controls.topModalWindow()
        if (modal != null && !contains(modal, node)) return false
        focusedNode = node
        return true
    }

    private fun dispatchKey(target: ClientUiNode, keyCode: Int, down: Boolean, generation: Long): Boolean {
        if (generation != sceneGeneration || !target.focusable) return false
        var ancestor: ClientUiNode? = target
        while (ancestor != null) {
            if (!ancestor.visible || !ancestor.enabled) return false
            ancestor = ancestor.parent
        }
        // Match TDWinManager: key messages are delivered to the focused control itself.
        val handler = if (down) target.onKeyDown else target.onKeyUp
        return handler?.invoke(keyCode) ?: false
    }

    private fun isWithin(root: ClientUiNode, candidate: ClientUiNode): Boolean =
        root === candidate || root.children.any { isWithin(it, candidate) }

    @Synchronized
    fun keyDown(keyCode: Int): Boolean {
        val target = focusedNode ?: return false
        val scene = current ?: return false
        if (!isWithin(scene.controls, target)) {
            focusedNode = null
            return false
        }
        val modal = scene.controls.topModalWindow()
        if (modal != null && !isWithin(modal, target)) return false
        return dispatchKey(target, keyCode, true, sceneGeneration)
    }

    @Synchronized
    fun keyUp(keyCode: Int): Boolean {
        val target = focusedNode ?: return false
        val scene = current ?: return false
        if (!isWithin(scene.controls, target)) {
            focusedNode = null
            return false
        }
        val modal = scene.controls.topModalWindow()
        if (modal != null && !isWithin(modal, target)) return false
        return dispatchKey(target, keyCode, false, sceneGeneration)
    }

    @Synchronized
    fun close() {
        capturedNode = null
        capturedPointerPoint = null
        focusedNode = null
        sceneGeneration++
        current?.close()
        current = null
        lastUpdateMillis = null
        onTransition(null)
    }
}

fun interface ClientUiArtworkResolver {
    fun resolve(reference: UiArtworkRef): Any?
}
