#include "EngineCore.h"

#include <cassert>
#include <memory>
#include <string>
#include <vector>

namespace {
class TestScene final : public mir2::Scene {
public:
    TestScene(int& enterCount, int& exitCount) : enters(enterCount), exits(exitCount) {}
    void onEnter() override { ++enters; }
    void onExit() override { ++exits; }
private:
    int& enters;
    int& exits;
};
}

int main() {
    using namespace mir2;

    Viewport viewport;
    viewport.resize(1600, 900);
    assert(viewport.containsScreenPoint({800.0f, 450.0f}));
    assert(!viewport.containsScreenPoint({10.0f, 450.0f}));
    const Vec2 logical = viewport.screenToLogical({800.0f, 450.0f});
    assert(logical.x == 400.0f && logical.y == 300.0f);

    SceneManager manager;
    int sceneEnters = 0, sceneExits = 0, nextSceneEnters = 0, nextSceneExits = 0;
    auto scene = std::make_unique<TestScene>(sceneEnters, sceneExits);
    auto parent = std::make_unique<Control>("window");
    parent->setBounds({100.0f, 100.0f, 300.0f, 200.0f});
    int keyDownCount = 0;
    int keyUpCount = 0;
    int parentDown = 0, childDown = 0, childUp = 0, childClicks = 0;
    parent->setOnPointerDown([&](Vec2 p) {
        assert(p.x == 25.0f && p.y == 30.0f);
        ++parentDown;
        return false; // let the event bubble to the scene root
    });
    auto child = std::make_unique<Control>("button");
    child->setBounds({20.0f, 20.0f, 80.0f, 50.0f});
    child->setFocusable(true);
    child->setOnKeyDown([&](int keyCode) { if (keyCode == 13) ++keyDownCount; return keyCode == 13; });
    child->setOnKeyUp([&](int keyCode) { if (keyCode == 13) ++keyUpCount; return keyCode == 13; });
    child->setOnPointerDown([&](Vec2 p) {
        assert(p.x == 5.0f && p.y == 10.0f);
        ++childDown;
        return true;
    });
    child->setOnPointerUp([&](Vec2) { ++childUp; return true; });
    child->setOnClick([&]() { ++childClicks; });
    parent->addChild(std::move(child));
    scene->root().addChild(std::move(parent));
    manager.change(std::move(scene));

    assert(sceneEnters == 1);
    assert(manager.pointerDown({125.0f, 130.0f}));
    assert(parentDown == 0); // child consumed pointer-down
    assert(childDown == 1);
    assert(manager.focused() != nullptr && manager.focused()->id() == "button");
    assert(manager.keyDown(13) && keyDownCount == 1);
    assert(manager.keyUp(13) && keyUpCount == 1);
    assert(manager.pointerMove({600.0f, 500.0f})); // captured outside bounds
    assert(manager.pointerUp({125.0f, 130.0f}));
    assert(childUp == 1 && childClicks == 1);

    assert(manager.pointerDown({125.0f, 130.0f}));
    manager.pointerCancel();
    auto next = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    manager.change(std::move(next));
    assert(sceneExits == 1);
    assert(nextSceneEnters == 1);
    assert(!manager.pointerMove({125.0f, 130.0f}));
    assert(manager.focused() == nullptr);
    assert(!manager.keyDown(13));

    // A second pointer-down cancels the prior capture before taking ownership.
    auto recaptureScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    int firstCancelCount = 0, secondCancelCount = 0;
    auto firstCapture = std::make_unique<Control>("first-capture");
    firstCapture->setBounds({0, 0, 40, 40});
    firstCapture->setOnPointerDown([](Vec2) { return true; });
    firstCapture->setOnPointerCancel([&](Vec2) { ++firstCancelCount; return true; });
    auto secondCapture = std::make_unique<Control>("second-capture");
    secondCapture->setBounds({60, 0, 40, 40});
    secondCapture->setOnPointerDown([](Vec2) { return true; });
    secondCapture->setOnPointerCancel([&](Vec2) { ++secondCancelCount; return true; });
    recaptureScene->root().addChild(std::move(firstCapture));
    recaptureScene->root().addChild(std::move(secondCapture));
    manager.change(std::move(recaptureScene));
    assert(manager.pointerDown({10, 10}));
    assert(manager.pointerDown({70, 10}));
    assert(firstCancelCount == 1);
    manager.pointerCancel();
    assert(secondCancelCount == 1);

    Control stack("stack");
    stack.setBounds({0, 0, 100, 100});
    auto lower = std::make_unique<Control>("lower");
    lower->setBounds({0, 0, 100, 100});
    auto upper = std::make_unique<Control>("upper");
    upper->setBounds({0, 0, 100, 100});
    Control* upperPtr = upper.get();
    stack.addChild(std::move(lower));
    stack.addChild(std::move(upper));
    assert(stack.hitTest({10, 10}) == nullptr); // passive containers are not input targets
    upperPtr->setOnClick([]() {});
    assert(stack.hitTest({10, 10}) == upperPtr); // reverse draw order among interactive controls


    // Passive layout containers must not swallow taps outside their children.
    auto passiveScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    auto passivePanel = std::make_unique<Control>("passive-panel");
    passivePanel->setBounds({100, 100, 200, 200});
    auto passiveButton = std::make_unique<Control>("passive-button");
    passiveButton->setBounds({20, 20, 40, 40});
    passiveButton->setOnClick([]() {});
    passivePanel->addChild(std::move(passiveButton));
    passiveScene->root().addChild(std::move(passivePanel));
    manager.change(std::move(passiveScene));
    assert(manager.hitTest({110, 110}) == nullptr); // inside panel, outside button
    assert(manager.hitTest({125, 125}) != nullptr); // child remains targetable

    auto windowScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    int backgroundKeys = 0, modalKeys = 0;
    auto backgroundControl = std::make_unique<Control>("background-control");
    backgroundControl->setBounds({0, 0, 800, 600});
    backgroundControl->setFocusable(true);
    backgroundControl->setOnKeyDown([&](int) { ++backgroundKeys; return true; });
    Control* backgroundControlPtr = backgroundControl.get();
    windowScene->root().addChild(std::move(backgroundControl));
    Window* modalWindow = nullptr;
    auto modal = std::make_unique<Window>("modal-window");
    modalWindow = modal.get();
    modal->setBounds({100, 100, 200, 200});
    modal->setModal(true);
    modal->setFloating(true);
    modal->setVisible(false);
    int modalClicks = 0;
    auto modalButton = std::make_unique<Control>("modal-button");
    modalButton->setBounds({20, 20, 60, 60});
    modalButton->setFocusable(true);
    modalButton->setOnClick([&]() { ++modalClicks; });
    modalButton->setOnKeyDown([&](int) { ++modalKeys; return true; });
    modal->addChild(std::move(modalButton));
    windowScene->rootWindow().addChild(std::move(modal));
    manager.change(std::move(windowScene));
    assert(manager.setFocus(backgroundControlPtr));
    assert(manager.keyDown(13) && backgroundKeys == 1);
    modalWindow->show();
    assert(!manager.keyDown(13) && backgroundKeys == 1); // modal blocks background keyboard focus
    assert(manager.pointerDown({20, 20})); // modal blocks the scene behind it
    assert(!manager.pointerMove({20, 20})); // outside modal: no target captured
    assert(manager.pointerDown({130, 130}));
    assert(manager.focused() != nullptr && manager.focused()->id() == "modal-button");
    assert(manager.keyDown(13) && modalKeys == 1);
    assert(manager.pointerUp({130, 130}));
    assert(modalClicks == 1);
    modalWindow->setVisible(false);

    // Focus cannot be assigned to descendants of inactive ancestors.
    auto ancestorFocusScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    auto hiddenFocusParent = std::make_unique<Window>("hidden-focus-parent");
    hiddenFocusParent->setVisible(false);
    auto hiddenFocusChild = std::make_unique<Control>("hidden-focus-child");
    hiddenFocusChild->setFocusable(true);
    Control* hiddenFocusChildPtr = hiddenFocusChild.get();
    hiddenFocusParent->addChild(std::move(hiddenFocusChild));
    ancestorFocusScene->rootWindow().addChild(std::move(hiddenFocusParent));
    auto disabledFocusParent = std::make_unique<Window>("disabled-focus-parent");
    disabledFocusParent->setEnabled(false);
    auto disabledFocusChild = std::make_unique<Control>("disabled-focus-child");
    disabledFocusChild->setFocusable(true);
    Control* disabledFocusChildPtr = disabledFocusChild.get();
    disabledFocusParent->addChild(std::move(disabledFocusChild));
    ancestorFocusScene->rootWindow().addChild(std::move(disabledFocusParent));
    manager.change(std::move(ancestorFocusScene));
    assert(!manager.setFocus(hiddenFocusChildPtr));
    assert(!manager.setFocus(disabledFocusChildPtr));

    auto floatingA = std::make_unique<Window>("floating-a");
    auto floatingB = std::make_unique<Window>("floating-b");
    floatingA->setBounds({0, 0, 20, 20});
    floatingB->setBounds({0, 0, 20, 20});
    floatingA->setFloating(true);
    Window* floatingAPtr = floatingA.get();
    Control orderRoot("order-root");
    orderRoot.setBounds({0, 0, 100, 100});
    orderRoot.addChild(std::move(floatingA));
    orderRoot.addChild(std::move(floatingB));
    floatingAPtr->show();
    std::vector<Control*> ordered;
    orderRoot.collectDrawOrder(ordered);
    assert(ordered.back() == floatingAPtr); // floating window moves to top

    // Render packets carry absolute bounds, nested clip and stable painter order.
    auto renderScene=std::make_unique<TestScene>(nextSceneEnters,nextSceneExits);
    auto panel=std::make_unique<Control>("panel"); panel->setBounds({100,80,120,90});
    auto a=std::make_unique<Control>("button-a"); a->setBounds({90,20,80,40}); a->setSolidColor({1,0,0,1});
    auto b=std::make_unique<Control>("button-b"); b->setBounds({10,50,40,20}); b->setSolidColor({0,1,0,1});
    panel->addChild(std::move(a)); panel->addChild(std::move(b)); renderScene->root().addChild(std::move(panel));
    manager.change(std::move(renderScene));
    const auto packets=manager.renderCommands();
    assert(packets.size()==2 && packets[0].controlId=="button-a");
    assert(packets[0].bounds.x==190 && packets[0].bounds.y==100);
    assert(packets[0].clip.x==190 && packets[0].clip.width==30 && packets[0].painterOrder==0);
    assert(packets[1].controlId=="button-b" && packets[1].clip.x==110 && packets[1].clip.y==130 && packets[1].painterOrder==1);
    auto colored = std::make_unique<Control>("solid-panel");
    colored->setBounds({300, 200, 100, 60});
    colored->setSolidColor({0.2f, 0.4f, 0.6f, 0.8f});
    auto visualScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    visualScene->root().addChild(std::move(colored));
    manager.change(std::move(visualScene));
    const auto visualPackets = manager.renderCommands();
    assert(visualPackets.size() == 1);
    assert(visualPackets[0].visual == UiVisualType::SolidRect);
    assert(visualPackets[0].color.r == 0.2f && visualPackets[0].color.a == 0.8f);
    auto sprite = std::make_unique<Control>("login-submit-sprite");
    sprite->setBounds({420, 480, 72, 30});
    sprite->setSpriteFrame("Prguse", 62);
    sprite->setOnClick([]() {}); // mark this sprite as an interactive button
    Control* spritePtr = sprite.get();
    auto spriteScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    spriteScene->root().addChild(std::move(sprite));
    manager.change(std::move(spriteScene));
    assert(manager.renderCommands()[0].state == ControlState::Normal);
    assert(manager.pointerDown({430, 490}));
    auto spritePackets = manager.renderCommands();
    assert(spritePackets.size() == 1);
    assert(spritePackets[0].visual == UiVisualType::SpriteFrame);
    assert(spritePackets[0].assetLibrary == "Prguse" && spritePackets[0].assetIndex == 62);
    assert(spritePackets[0].state == ControlState::Pressed);
    assert(spritePtr->state() == ControlState::Pressed);
    assert(manager.pointerUp({430, 490}));
    assert(spritePtr->state() == ControlState::Normal);

    // Removing a captured/focused control must invalidate routing without dereferencing it.
    auto detachScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    auto transient = std::make_unique<Control>("transient");
    transient->setBounds({0, 0, 100, 100});
    transient->setFocusable(true);
    transient->setOnKeyDown([](int) { return true; });
    Control* transientPtr = transient.get();
    detachScene->root().addChild(std::move(transient));
    manager.change(std::move(detachScene));
    assert(manager.pointerDown({20, 20}));
    assert(manager.focused() == transientPtr);
    assert(manager.active()->root().removeChild(transientPtr));
    assert(!manager.pointerMove({25, 25}));
    assert(!manager.pointerUp({25, 25}));
    assert(!manager.keyDown(13));
    assert(manager.focused() == nullptr); // Detached focus is invalidated, not retained as a stale raw pointer.

    // A release handler is allowed to remove itself. The click phase must not
    // dereference the destroyed target or invoke its click callback afterward.
    auto selfRemovingScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    auto selfRemovingParent = std::make_unique<Control>("self-removing-parent");
    selfRemovingParent->setBounds({0, 0, 100, 100});
    auto selfRemoving = std::make_unique<Control>("self-removing-button");
    selfRemoving->setBounds({10, 10, 40, 40});
    int selfRemovingClicks = 0;
    Control* selfRemovingParentPtr = selfRemovingParent.get();
    Control* selfRemovingPtr = selfRemoving.get();
    selfRemoving->setOnPointerUp([&](Vec2) {
        assert(selfRemovingParentPtr->removeChild(selfRemovingPtr));
        return true;
    });
    selfRemoving->setOnClick([&]() { ++selfRemovingClicks; });
    selfRemovingParent->addChild(std::move(selfRemoving));
    selfRemovingScene->root().addChild(std::move(selfRemovingParent));
    manager.change(std::move(selfRemovingScene));
    assert(manager.pointerDown({20, 20}));
    assert(manager.pointerUp({20, 20}));
    assert(selfRemovingClicks == 0);
    assert(!manager.pointerMove({20, 20}));

    auto hiddenParentScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    auto hiddenParent = std::make_unique<Control>("hidden-parent");
    hiddenParent->setBounds({0, 0, 100, 100});
    auto hiddenChild = std::make_unique<Control>("hidden-child");
    hiddenChild->setBounds({0, 0, 50, 50});
    hiddenChild->setFocusable(true);
    hiddenChild->setOnKeyDown([](int) { return true; });
    Control* hiddenChildPtr = hiddenChild.get();
    hiddenParent->addChild(std::move(hiddenChild));
    Control* hiddenParentPtr = hiddenParent.get();
    hiddenParentScene->root().addChild(std::move(hiddenParent));
    manager.change(std::move(hiddenParentScene));
    assert(manager.setFocus(hiddenChildPtr));
    hiddenParentPtr->setVisible(false);
    assert(!manager.keyDown(13));

    // A modal descendant under a disabled ancestor is inactive and must
    // not block the enabled controls behind that ancestor.
    auto disabledAncestorScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    int backgroundClicks = 0;
    auto backgroundButton = std::make_unique<Control>("background-button");
    backgroundButton->setBounds({10, 10, 80, 40});
    backgroundButton->setOnClick([&]() { ++backgroundClicks; });
    disabledAncestorScene->root().addChild(std::move(backgroundButton));
    auto disabledParent = std::make_unique<Window>("disabled-parent");
    disabledParent->setBounds({0, 0, 200, 200});
    disabledParent->setEnabled(false);
    auto nestedModal = std::make_unique<Window>("nested-modal");
    nestedModal->setBounds({0, 0, 100, 100});
    nestedModal->setModal(true);
    auto nestedModalButton = std::make_unique<Control>("nested-modal-button");
    nestedModalButton->setBounds({0, 0, 100, 100});
    nestedModalButton->setOnClick([]() { assert(false && "disabled ancestor modal received click"); });
    nestedModal->addChild(std::move(nestedModalButton));
    disabledParent->addChild(std::move(nestedModal));
    disabledAncestorScene->root().addChild(std::move(disabledParent));
    manager.change(std::move(disabledAncestorScene));
    assert(manager.pointerDown({20, 20}));
    assert(manager.pointerUp({20, 20}));
    assert(backgroundClicks == 1);

    // Native pointer cancellation reports the last captured pointer
    // coordinate (converted to the target's local space), not the control origin.
    auto cancelPointScene = std::make_unique<TestScene>(nextSceneEnters, nextSceneExits);
    auto cancelParent = std::make_unique<Control>("cancel-parent");
    cancelParent->setBounds({100, 50, 200, 200});
    auto cancelTarget = std::make_unique<Control>("cancel-target");
    cancelTarget->setBounds({10, 20, 100, 100});
    Vec2 receivedCancelPoint{-1, -1};
    cancelTarget->setOnPointerDown([](Vec2) { return true; });
    cancelTarget->setOnPointerMove([](Vec2) { return true; });
    cancelTarget->setOnPointerCancel([&](Vec2 point) {
        receivedCancelPoint = point;
        return true;
    });
    cancelParent->addChild(std::move(cancelTarget));
    cancelPointScene->root().addChild(std::move(cancelParent));
    manager.change(std::move(cancelPointScene));
    assert(manager.pointerDown({115, 75}));
    assert(manager.pointerMove({140, 100}));
    manager.pointerCancel();
    assert(receivedCancelPoint.x == 30 && receivedCancelPoint.y == 30);

    return 0;
}
