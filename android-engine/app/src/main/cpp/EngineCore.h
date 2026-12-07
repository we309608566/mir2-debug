#pragma once

#include <cstdint>
#include <functional>
#include <memory>
#include <string>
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

class Control {
public:
    explicit Control(std::string id = {});
    virtual ~Control() = default;
    Control(const Control&) = delete;
    Control& operator=(const Control&) = delete;

    const std::string& id() const { return id_; }
    void setBounds(Rect bounds) { bounds_ = bounds; }
    Rect bounds() const { return bounds_; }
    void setVisible(bool value) { visible_ = value; }
    bool visible() const { return visible_; }
    void setEnabled(bool value) { enabled_ = value; }
    bool enabled() const { return enabled_; }
    void setClipChildren(bool value) { clipChildren_ = value; }
    void setOnClick(std::function<void()> callback) { onClick_ = std::move(callback); }
    void addChild(std::unique_ptr<Control> child);
    const std::vector<std::unique_ptr<Control>>& children() const { return children_; }

    // Coordinates are local to the parent. Hit testing follows reverse draw order.
    Control* hitTest(Vec2 parentLocalPoint);
    virtual void update(double deltaSeconds);
    virtual void onClick();

protected:
    virtual bool hitSelf(Vec2 localPoint) const;
private:
    std::string id_;
    Rect bounds_{};
    bool visible_ = true;
    bool enabled_ = true;
    bool clipChildren_ = true;
    std::function<void()> onClick_;
    std::vector<std::unique_ptr<Control>> children_;
};

class Scene {
public:
    Scene();
    virtual ~Scene() = default;
    virtual void onEnter() {}
    virtual void onExit() {}
    virtual void update(double deltaSeconds) {}
    virtual Control* hitTest(Vec2 logicalPoint);
    Control& root() { return root_; }
private:
    Control root_{"scene-root"};
};

class SceneManager {
public:
    void change(std::unique_ptr<Scene> next);
    void update(double deltaSeconds);
    Scene* active() const { return active_.get(); }
    Control* hitTest(Vec2 logicalPoint);
private:
    std::unique_ptr<Scene> active_;
};

class ClientEngine {
public:
    void resize(int pixelWidth, int pixelHeight);
    void update(double deltaSeconds);
    void setScene(std::unique_ptr<Scene> scene);
    Viewport& viewport() { return viewport_; }
    SceneManager& scenes() { return scenes_; }
private:
    Viewport viewport_;
    SceneManager scenes_;
};

} // namespace mir2
