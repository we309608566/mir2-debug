package com.mir2.android

/**
 * Owns the lifetime of each original-client screen.
 *
 * A scene is independent from the renderer: screens may share the renderer and
 * resource cache, but entering/leaving a screen has one explicit lifecycle.
 * This prevents one screen's controls/state from being treated as a global layout.
 */
internal enum class SceneId {
    LOGIN,
    SERVER_SELECTION,
    CHARACTER_SELECTION,
    CHARACTER_CREATION,
    DELETE_CONFIRMATION,
    ANNOUNCEMENT,
    WORLD
}

internal interface GameScene {
    val id: SceneId
    fun onEnter(previous: SceneId?) {}
    fun onExit(next: SceneId?) {}
    fun onPause() {}
    fun onResume() {}
}

/** Minimal scene instance; screen-specific state belongs to its own instance. */
internal class ManagedGameScene(override val id: SceneId) : GameScene

/**
 * Single owner for scene transitions. Re-entering the active scene is a no-op;
 * transitions always exit the old scene before entering the new one.
 */
internal class SceneManager(
    scenes: Collection<GameScene> = SceneId.values().map(::ManagedGameScene)
) {
    private val scenesById: Map<SceneId, GameScene> = scenes.associateBy { it.id }.also {
        require(it.size == SceneId.values().size) {
            "Every SceneId must have exactly one scene instance"
        }
    }

    var activeScene: SceneId? = null
        private set
    var isPaused: Boolean = false
        private set

    fun activate(next: SceneId) {
        require(scenesById.containsKey(next)) { "Scene is not registered: $next" }
        val previous = activeScene
        if (previous == next) return
        previous?.let { scenesById.getValue(it).onExit(next) }
        activeScene = next
        if (!isPaused) scenesById.getValue(next).onEnter(previous)
    }

    fun pause() {
        if (isPaused) return
        isPaused = true
        activeScene?.let { scenesById.getValue(it).onPause() }
    }

    fun resume() {
        if (!isPaused) return
        isPaused = false
        activeScene?.let { scenesById.getValue(it).onResume() }
    }

    fun release() {
        activeScene?.let { scenesById.getValue(it).onExit(null) }
        activeScene = null
        isPaused = false
    }
}
