#include "EngineCore.h"

#include <cstdlib>
#include <iostream>
#include <string>

namespace {

int failures = 0;

void check(bool condition, const char* name) {
    if (!condition) {
        std::cerr << "[FAIL] " << name << '\n';
        ++failures;
    } else {
        std::cout << "[PASS] " << name << '\n';
    }
}

void testViewportLetterboxing() {
    mir2::Viewport viewport;
    viewport.resize(1600, 900, 800.0f, 600.0f);

    const mir2::Vec2 offset = viewport.offset();
    check(viewport.scale() == 1.5f, "viewport uses uniform scale");
    check(offset.x == 200.0f && offset.y == 0.0f, "viewport centers logical surface");
    check(!viewport.containsScreenPoint({100.0f, 450.0f}), "viewport rejects letterbox input");
    check(viewport.containsScreenPoint({200.0f, 450.0f}), "viewport accepts content input");

    const mir2::Vec2 logical = viewport.screenToLogical({500.0f, 300.0f});
    check(logical.x == 200.0f && logical.y == 200.0f,
          "screen coordinates map back to logical coordinates");
}

void testControlTreeHitOrderAndClipping() {
    mir2::Window root("root");
    root.setBounds({0, 0, 800, 600});

    auto back = std::make_unique<mir2::Control>("back");
    back->setBounds({10, 10, 100, 100});
    back->setFocusable(true);
    mir2::Control* backPtr = back.get();
    root.addChild(std::move(back));

    auto front = std::make_unique<mir2::Control>("front");
    front->setBounds({10, 10, 100, 100});
    front->setFocusable(true);
    mir2::Control* frontPtr = front.get();
    root.addChild(std::move(front));

    check(root.hitTest({30, 30}) == frontPtr,
          "hit testing visits overlapping siblings in reverse painter order");
    check(root.bringChildToFront(backPtr), "bringChildToFront finds a child");
    check(root.hitTest({30, 30}) == backPtr,
          "bringChildToFront changes hit priority");

    mir2::Window clipped("clipped");
    clipped.setBounds({0, 0, 50, 50});
    auto outside = std::make_unique<mir2::Control>("outside");
    outside->setBounds({40, 40, 30, 30});
    outside->setFocusable(true);
    mir2::Control* outsidePtr = outside.get();
    clipped.addChild(std::move(outside));

    check(clipped.hitTest({45, 45}) == outsidePtr,
          "child remains hittable inside parent clip");
    check(clipped.hitTest({55, 55}) == nullptr,
          "child outside parent clip is not hittable");
}

void testSceneRenderCoordinatesAndOrder() {
    mir2::Scene scene();
    auto panel = std::make_unique<mir2::Window>("panel");
    panel->setBounds({10, 20, 100, 100});
    panel->setSolidColor({0.1f, 0.2f, 0.3f, 1.0f});

    auto icon = std::make_unique<mir2::Control>("icon");
    icon->setBounds({5, 6, 20, 20});
    icon->setSpriteFrame("Prguse", 60);
    panel->addChild(std::move(icon));
    scene.root().addChild(std::move(panel));

    const auto commands = scene.renderCommands();
    check(commands.size() == 2, "scene emits parent and child render commands");
    if (commands.size() == 2) {
        check(commands[0].controlId == "panel" && commands[1].controlId == "icon",
              "scene preserves parent-before-child painter order");
        check(commands[1].bounds.x == 15.0f && commands[1].bounds.y == 26.0f,
              "child render bounds accumulate parent-local coordinates");
        check(commands[1].assetLibrary == "Prguse" && commands[1].assetIndex == 60,
              "sprite command preserves original library and frame identity");
    }
}

} // namespace

int main() {
    testViewportLetterboxing();
    testControlTreeHitOrderAndClipping();
    testSceneRenderCoordinatesAndOrder();

    if (failures != 0) {
        std::cerr << failures << " test(s) failed\n";
        return EXIT_FAILURE;
    }
    std::cout << "All Mir2 engine core tests passed\n";
    return EXIT_SUCCESS;
}
