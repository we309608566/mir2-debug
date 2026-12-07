package com.dongyimanhuang.engine

/**
 * Android-side scene lifecycle model matching the original Delphi TDrawScreen contract.
 *
 * Scene definitions must be populated from the original client's initialization routines.
 * This runtime deliberately contains no guessed WIL indices, layout coordinates, or screen
 * ordering. A scene owns its controls; controls keep parent-relative coordinates.
 */
enum class ClientSceneId {
    INTRO,
    LOGIN,
    SELECT_COUNTRY,
    SELECT_CHARACTER,
    CREATE_CHARACTER,
    LOADING,
    LOGIN_NOTICE,
    GAME,
    MAIN_MENU,
    RESOURCE_PREVIEW,
    REGISTER,
    LOGIN_GATE
}

data class UiPoint(val x: Float, val y: Float)
data class UiSize(val width: Float, val height: Float)
data class UiRect(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun contains(point: UiPoint): Boolean =
        point.x >= x && point.y >= y && point.x < x + width && point.y < y + height
}

/** A reference to an image discovered from original initialization code, never a guessed ID. */
data class UiArtworkRef(val library: String, val imageIndex: Int)

/**
 * Parent/child UI node. Bounds are parent-local just like TDControl.Left/Top.
 * Child draw order is insertion order; reverse order is used for hit testing.
 */
class ClientUiNode(
    val name: String,
    var bounds: UiRect = UiRect(0f, 0f, 0f, 0f),
    var visible: Boolean = true,
    var enabled: Boolean = true,
    var artwork: UiArtworkRef? = null,
    var onActivate: (() -> Unit)? = null
) {
    private val mutableChildren = mutableListOf<ClientUiNode>()
    val children: List<ClientUiNode> get() = mutableChildren

    fun add(child: ClientUiNode): ClientUiNode {
        require(child !== this) { "A UI node cannot parent itself" }
        require(!child.hasAncestor(this)) { "Adding this node would create a UI cycle" }
        mutableChildren += child
        return child
    }

    fun remove(child: ClientUiNode): Boolean = mutableChildren.remove(child)

    fun clearChildren() { mutableChildren.clear() }

    fun absoluteBounds(parentOrigin: UiPoint = UiPoint(0f, 0f)): UiRect =
        UiRect(parentOrigin.x + bounds.x, parentOrigin.y + bounds.y, bounds.width, bounds.height)

    fun hitTest(pointInParent: UiPoint, parentOrigin: UiPoint = UiPoint(0f, 0f)): ClientUiNode? {
        if (!visible || !enabled) return null
        val origin = UiPoint(parentOrigin.x + bounds.x, parentOrigin.y + bounds.y)
        val localRect = UiRect(origin.x, origin.y, bounds.width, bounds.height)
        if (!localRect.contains(pointInParent)) return null
        for (child in mutableChildren.asReversed()) {
            child.hitTest(pointInParent, origin)?.let { return it }
        }
        return this.takeIf { onActivate != null }
    }

    /** Flatten in original manager order: parent first, then children in insertion order. */
    fun drawOrder(output: MutableList<ClientUiNode>) {
        if (!visible) return
        output += this
        mutableChildren.forEach { it.drawOrder(output) }
    }

    private fun hasAncestor(candidate: ClientUiNode): Boolean {
        fun contains(node: ClientUiNode): Boolean =
            node === candidate || node.mutableChildren.any(::contains)
        return contains(this)
    }
}

/** Scene lifecycle corresponding to TScene.OpenScene/CloseScene/PlayScene. */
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
    fun pointerDown(point: UiPoint): Boolean {
        val target = controls.hitTest(point) ?: return false
        target.onActivate?.invoke()
        return true
    }
}

/**
 * Scene transition coordinator matching TDrawScreen.ChangeScene:
 * close old scene -> assign new scene -> open new scene.
 */
class ClientSceneRuntime(
    private val scenes: Map<ClientSceneId, ClientScene>,
    private val onTransition: (ClientSceneId?) -> Unit = {}
) {
    var current: ClientScene? = null
        private set
    private var lastUpdateMillis: Long? = null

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
        val destination = scenes[next]
            ?: error("No scene registered for $next")
        if (current === destination) return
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

    @Synchronized
    fun pointerDown(point: UiPoint): Boolean = current?.pointerDown(point) ?: false

    @Synchronized
    fun close() {
        current?.close()
        current = null
        lastUpdateMillis = null
        onTransition(null)
    }
}

/** Resource bridge implemented by the WIL/WIX loader; the runtime owns no hard-coded IDs. */
fun interface ClientUiArtworkResolver {
    fun resolve(reference: UiArtworkRef): Any?
}
