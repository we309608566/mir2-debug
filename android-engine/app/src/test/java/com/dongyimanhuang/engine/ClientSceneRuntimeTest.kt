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
    fun focusCannotBeAssignedBelowHiddenOrDisabledAncestor() {
        val scene = TestScene()
        val hiddenParent = ClientUiNode("hidden-parent", UiRect(0f, 0f, 100f, 100f), visible = false)
        val hiddenChild = ClientUiNode("hidden-child", UiRect(0f, 0f, 50f, 50f)).apply { focusable = true }
        hiddenParent.add(hiddenChild)
        val disabledParent = ClientUiNode("disabled-parent", UiRect(100f, 0f, 100f, 100f), enabled = false)
        val disabledChild = ClientUiNode("disabled-child", UiRect(0f, 0f, 50f, 50f)).apply { focusable = true }
        disabledParent.add(disabledChild)
        scene.controls.add(hiddenParent)
        scene.controls.add(disabledParent)
        val runtime = ClientSceneRuntime(mapOf(ClientSceneId.LOGIN to scene))
        runtime.changeScene(ClientSceneId.LOGIN)
        assertEquals(false, runtime.setFocus(hiddenChild))
        assertEquals(false, runtime.setFocus(disabledChild))
    }

    @Test
    fun keyUpDoesNotDispatchToDetachedFocusedControl() {
        val scene = TestScene()
        var keyUps = 0
        val child = ClientUiNode("detachable", UiRect(0f, 0f, 50f, 50f)).apply {
            focusable = true
            onKeyUp = { keyUps++; true }
        }
        scene.controls.add(child)
        val runtime = ClientSceneRuntime(mapOf(ClientSceneId.LOGIN to scene))
        runtime.changeScene(ClientSceneId.LOGIN)
        assertTrue(runtime.setFocus(child))
        scene.controls.remove(child)
        assertEquals(false, runtime.keyUp(13))
        assertEquals(0, keyUps)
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
    fun detachedControlInvalidatesPointerCaptureAndCoordinates() {
        val scene = TestScene()
        var cancelled = false
        val detached = ClientUiNode("self-removing", UiRect(10f, 10f, 80f, 40f)).apply {
            onPointerDown = {
                scene.controls.remove(this)
                true
            }
            onPointerCancel = { cancelled = true; true }
        }
        scene.controls.add(detached)
        val runtime = ClientSceneRuntime(mapOf(ClientSceneId.LOGIN to scene))
        runtime.changeScene(ClientSceneId.LOGIN)

        assertTrue(runtime.pointerDown(UiPoint(20f, 20f)))
        assertEquals(false, runtime.pointerMove(UiPoint(30f, 30f)))
        runtime.pointerCancel()
        assertEquals(false, cancelled)
    }

    @Test
    fun hiddenAncestorDoesNotExposeItsModalChildToInput() {
        val scene = TestScene()
        var backgroundActivated = false
        scene.controls.add(
            ClientUiNode("background-button", UiRect(10f, 10f, 80f, 40f)).apply {
                onActivate = { backgroundActivated = true }
            }
        )
        val hiddenParent = ClientUiWindow(
            "hidden-parent",
            UiRect(0f, 0f, 200f, 200f),
            visible = false
        )
        hiddenParent.add(
            ClientUiWindow("modal-child", UiRect(0f, 0f, 100f, 100f), modal = true).apply {
                onActivate = { throw AssertionError("Hidden modal must not receive input") }
            }
        )
        scene.controls.add(hiddenParent)

        val runtime = ClientSceneRuntime(mapOf(ClientSceneId.LOGIN to scene))
        runtime.changeScene(ClientSceneId.LOGIN)

        assertTrue(runtime.pointerDown(UiPoint(20f, 20f)))
        assertTrue(runtime.pointerUp(UiPoint(20f, 20f)))
        assertTrue(backgroundActivated)
    }

    @Test
    fun secondPointerDownCancelsPreviousCaptureBeforeCapturingNewControl() {
        val scene = TestScene()
        var firstCancelled = 0
        var secondCancelled = 0
        scene.controls.add(ClientUiNode("first", UiRect(0f, 0f, 40f, 40f)).apply {
            onPointerDown = { true }
            onPointerCancel = { firstCancelled++; true }
        })
        scene.controls.add(ClientUiNode("second", UiRect(60f, 0f, 40f, 40f)).apply {
            onPointerDown = { true }
            onPointerCancel = { secondCancelled++; true }
        })
        val runtime = ClientSceneRuntime(mapOf(ClientSceneId.LOGIN to scene))
        runtime.changeScene(ClientSceneId.LOGIN)

        assertTrue(runtime.pointerDown(UiPoint(10f, 10f)))
        assertTrue(runtime.pointerDown(UiPoint(70f, 10f)))
        assertEquals(1, firstCancelled)
        runtime.pointerCancel()
        assertEquals(1, secondCancelled)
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
