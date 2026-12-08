#pragma once

#include <cstdint>
#include <functional>
#include <memory>
#include <string>
#include <utility>
#include <vector>

namespace mir2 {

struct Vec2 { float x = 0.0f; float y = 0.0f; };
struct Rect { float x = 0.0f; float y = 0.0f; float width = 0.0f; float height = 0.0f; };

class Viewport {
public:
    void resize(int pixelWidth, int pixelHeight, float logicalWidth = 800.0f, float logicalHeight = 600.0f);
    Vec2 screenToLogical(Vec2 pixel) const;
    Vec2 logicalToScreen(Vec2 logical) const;
    Rect logicalBounds() const { return {0.0f, 0.0f, logicalWidth_, logicalHeight_}; }
    float scale() const { return scale_; }
    Vec2 offset() const { return offset_; }
    bool containsScreenPoint(Vec2 pixel) const;
private:
    int pixelWidth_ = 1;
    int pixelHeight_ = 1;
    float logicalWidth_ = 800.0f;
    float logicalHeight_ = 600.0f;
    float scale_ = 1.0f;
    Vec2 offset_{};
};

enum class ControlState : std::uint8_t { Normal, Pressed, Disabled };
enum class UiVisualType : std::uint8_t { None, SolidRect, SpriteFrame };
struct UiColor { float r=1.0f, g=1.0f, b=1.0f, a=1.0f; };
struct UiRenderCommand { std::string controlId; Rect bounds; Rect clip; UiColor color; UiVisualType visual=UiVisualType::None; ControlState state=ControlState::Normal; std::string assetLibrary; std::int32_t assetIndex=-1; std::uint32_t painterOrder=0; };

class Control {
public:
    using PointerHandler = std::function<bool(Vec2 localPoint)>;
    using KeyHandler = std::function<bool(int keyCode)>;

    explicit Control(std::string id = {});
    virtual ~Control() = default;
    Control(const Control&) = delete;
    Control& operator=(const Control&) = delete;

    const std::string& id() const { return id_; }
    Control* parent() const { return parent_; }
    void setBounds(Rect bounds) { bounds_ = bounds; }
    Rect bounds() const { return bounds_; }
    void setVisible(bool value) { visible_ = value; }
    bool visible() const { return visible_; }
    void setEnabled(bool value) { enabled_ = value; state_ = value ? ControlState::Normal : ControlState::Disabled; }
    ControlState state() const { return state_; }
    bool enabled() const { return enabled_; }
    void setFocusable(bool value) { focusable_ = value; }
    bool focusable() const { return focusable_; }
    void setClipChildren(bool value) { clipChildren_ = value; }
    void setSolidColor(UiColor color) { color_ = color; visual_ = UiVisualType::SolidRect; }
    void setSpriteFrame(std::string library, std::int32_t index) { assetLibrary_ = std::move(library); assetIndex_ = index; visual_ = UiVisualType::SpriteFrame; }
    void clearVisual() { visual_ = UiVisualType::None; assetLibrary_.clear(); assetIndex_ = -1; }
    void setOnClick(std::function<void()> callback) { onClick_ = std::move(callback); }
    void setOnPointerDown(PointerHandler callback) { onPointerDown_ = std::move(callback); }
    void setOnPointerMove(PointerHandler callback) { onPointerMove_ = std::move(callback); }
    void setOnPointerUp(PointerHandler callback) { onPointerUp_ = std::move(callback); }
    void setOnPointerCancel(PointerHandler callback) { onPointerCancel_ = std::move(callback); }
    void setOnKeyDown(KeyHandler callback) { onKeyDown_ = std::move(callback); }
    void setOnKeyUp(KeyHandler callback) { onKeyUp_ = std::move(callback); }
    void addChild(std::unique_ptr<Control> child);
    bool removeChild(Control* child);
    void clearChildren();
    bool bringChildToFront(Control* child);
    bool sendChildToBack(Control* child);
    void collectDrawOrder(std::vector<Control*>& output);
    void collectRenderCommands(std::vector<UiRenderCommand>& output, Vec2 parentOrigin, Rect inheritedClip, std::uint32_t& painterOrder, bool includeSelf = true);
    const std::vector<std::unique_ptr<Control>>& children() const { return children_; }

    // Bounds are parent-local. Children draw in insertion order and hit-test in reverse order.
    Control* hitTest(Vec2 parentLocalPoint);
    virtual void update(double deltaSeconds);
    virtual void onClick();

protected:
    virtual bool hitSelf(Vec2 localPoint) const;
private:
    friend class SceneManager;
    Vec2 originInScene() const;
    std::string id_;
    Rect bounds_{};
    bool visible_ = true;
    bool enabled_ = true;
    bool focusable_ = false;
    bool clipChildren_ = true;
    UiColor color_{};
    UiVisualType visual_ = UiVisualType::None;
    ControlState state_ = ControlState::Normal;
    std::string assetLibrary_;
    std::int32_t assetIndex_ = -1;
    Control* parent_ = nullptr;
    std::function<void()> onClick_;
    PointerHandler onPointerDown_;
    PointerHandler onPointerMove_;
    PointerHandler onPointerUp_;
    PointerHandler onPointerCancel_;
    KeyHandler onKeyDown_;
    KeyHandler onKeyUp_;
    std::vector<std::unique_ptr<Control>> children_;
};

class Window : public Control {
public:
    explicit Window(std::string id = {});
    void setModal(bool value) { modal_ = value; }
    bool modal() const { return modal_; }
    void setFloating(bool value) { floating_ = value; }
    bool floating() const { return floating_; }
    void show();
private:
    bool modal_ = false;
    bool floating_ = false;
};

class Scene {
public:
    Scene();
    virtual ~Scene() = default;
    virtual void onEnter() {}
    virtual void onExit() {}
    virtual void update(double) {}
    virtual Control* hitTest(Vec2 logicalPoint);
    std::vector<Control*> drawOrder();
    std::vector<UiRenderCommand> renderCommands();
    Control& root() { return root_; }
    Window& rootWindow() { return root_; }
private:
    Window root_{"scene-root"};
};

class SceneManager {
public:
    void change(std::unique_ptr<Scene> next);
    void update(double deltaSeconds);
    Scene* active() const { return active_.get(); }
    Control* hitTest(Vec2 logicalPoint);
    std::vector<Control*> drawOrder();
    std::vector<UiRenderCommand> renderCommands();
    bool pointerDown(Vec2 logicalPoint);
    bool pointerMove(Vec2 logicalPoint);
    bool pointerUp(Vec2 logicalPoint);
    void pointerCancel();
    bool setFocus(Control* control);
    void clearFocus();
    Control* focused() const { return focused_; }
    bool keyDown(int keyCode);
    bool keyUp(int keyCode);
private:
    static bool containsNode(Control* root, Control* candidate);
    bool dispatchKey(Control* target, int keyCode, bool keyDown);
    bool dispatchBubbling(Control* target, Vec2 scenePoint, int phase, std::uint64_t generation);
    static Window* findTopModalWindow(Control* root);
    std::unique_ptr<Scene> active_;
    Control* captured_ = nullptr;
    Vec2 capturedPointerPoint_{};
    Control* focused_ = nullptr;
    std::uint64_t sceneGeneration_ = 0;
};

class GraphicsProgramSet {
public:
    void replace(std::uint32_t solid, std::uint32_t textured,
                 int solidPosition, int solidColor,
                 int texturePosition, int textureUv, int textureSampler);
    void release();
    void abandon();
    std::uint32_t solid() const { return solid_; }
    std::uint32_t textured() const { return textured_; }
    int solidPosition() const { return solidPosition_; }
    int solidColor() const { return solidColor_; }
    int texturePosition() const { return texturePosition_; }
    int textureUv() const { return textureUv_; }
    int textureSampler() const { return textureSampler_; }
    bool ready() const { return solid_ != 0 && textured_ != 0; }
private:
    std::uint32_t solid_ = 0;
    std::uint32_t textured_ = 0;
    int solidPosition_ = -1;
    int solidColor_ = -1;
    int texturePosition_ = -1;
    int textureUv_ = -1;
    int textureSampler_ = -1;
};

class ClientEngine {
public:
    void resize(int pixelWidth, int pixelHeight);
    void update(double deltaSeconds);
    void setScene(std::unique_ptr<Scene> scene);
    bool pointerDown(Vec2 screenPoint);
    std::vector<Control*> drawOrder();
    std::vector<UiRenderCommand> renderCommands();
    bool pointerMove(Vec2 screenPoint);
    bool pointerUp(Vec2 screenPoint);
    void pointerCancel();
    bool keyDown(int keyCode);
    bool keyUp(int keyCode);
    Viewport& viewport() { return viewport_; }
    SceneManager& scenes() { return scenes_; }
private:
    Viewport viewport_;
    SceneManager scenes_;
};

} // namespace mir2
