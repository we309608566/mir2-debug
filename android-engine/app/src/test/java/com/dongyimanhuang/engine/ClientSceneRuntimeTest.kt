package com.dongyimanhuang.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientSceneRuntimeTest {
    private class TestScene(
        override val controls: ClientUiNode = ClientUiNode(
            "root", UiRect(0f, 0f, 800f, 600f)
        )
    ) : ClientScene {
        override val id = ClientSceneId.LOGIN
    }

    @Test
    fun focusableOnlyControlCanBeHit() {
        val scene = TestScene()
        scene.controls.add(
            ClientUiNode("focus-only", UiRect(10f, 10f, 80f, 40f)).apply {
                focusable = true
            }
        )
        val runtime = ClientSceneRuntime(mapOf(ClientSceneId.LOGIN to scene))
        runtime.changeScene(ClientSceneId.LOGIN)

        assertTrue(runtime.pointerDown(UiPoint(20f, 20f)))
    }

    @Test
    fun moveOnlyControlCanBeCaptured() {
        val scene = TestScene()
        var moved: UiPoint? = null
        scene.controls.add(
            ClientUiNode("move-only", UiRect(10f, 10f, 80f, 40f)).apply {
                onPointerMove = { moved = it; true }
            }
        )
        val runtime = ClientSceneRuntime(mapOf(ClientSceneId.LOGIN to scene))
        runtime.changeScene(ClientSceneId.LOGIN)

        assertTrue(runtime.pointerDown(UiPoint(20f, 20f)))
        assertTrue(runtime.pointerMove(UiPoint(35f, 45f)))
        assertEquals(UiPoint(25f, 35f), moved)
    }

    @Test
    fun pointerCancelUsesLastCapturedPointerPosition() {
        val scene = TestScene()
        var cancelled: UiPoint? = null
        scene.controls.add(
            ClientUiNode("drag-control", UiRect(10f, 20f, 100f, 100f)).apply {
                onPointerDown = { true }
                onPointerCancel = { cancelled = it; true }
            }
        )
        val runtime = ClientSceneRuntime(mapOf(ClientSceneId.LOGIN to scene))
        runtime.changeScene(ClientSceneId.LOGIN)

        assertTrue(runtime.pointerDown(UiPoint(15f, 25f)))
        assertTrue(runtime.pointerMove(UiPoint(37f, 49f)))
        runtime.pointerCancel()

        assertEquals(UiPoint(27f, 29f), cancelled)
    }
}
