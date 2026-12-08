#include "EngineCore.h"

#include <algorithm>
#include <cmath>
#include <iterator>
#include <utility>

namespace mir2 {

void Viewport::resize(int pixelWidth, int pixelHeight, float logicalWidth, float logicalHeight) {
    pixelWidth_ = std::max(1, pixelWidth);
    pixelHeight_ = std::max(1, pixelHeight);
    logicalWidth_ = std::max(1.0f, logicalWidth);
    logicalHeight_ = std::max(1.0f, logicalHeight);
    scale_ = std::min(static_cast<float>(pixelWidth_) / logicalWidth_,
                      static_cast<float>(pixelHeight_) / logicalHeight_);
    offset_.x = (static_cast<float>(pixelWidth_) - logicalWidth_ * scale_) * 0.5f;
    offset_.y = (static_cast<float>(pixelHeight_) - logicalHeight_ * scale_) * 0.5f;
}

Vec2 Viewport::screenToLogical(Vec2 pixel) const {
    return {(pixel.x - offset_.x) / scale_, (pixel.y - offset_.y) / scale_};
}

Vec2 Viewport::logicalToScreen(Vec2 logical) const {
    return {offset_.x + logical.x * scale_, offset_.y + logical.y * scale_};
}

bool Viewport::containsScreenPoint(Vec2 pixel) const {
    return pixel.x >= offset_.x && pixel.y >= offset_.y &&
           pixel.x < offset_.x + logicalWidth_ * scale_ &&
           pixel.y < offset_.y + logicalHeight_ * scale_;
}

Control::Control(std::string id) : id_(std::move(id)) {}

void Control::addChild(std::unique_ptr<Control> child) {
    if (!child || child->parent_) return;
    for (Control* ancestor = this; ancestor; ancestor = ancestor->parent_) {
        if (ancestor == child.get()) return;
    }
    child->parent_ = this;
    children_.push_back(std::move(child));
}

bool Control::removeChild(Control* child) {
    const auto it = std::find_if(children_.begin(), children_.end(),
        [child](const std::unique_ptr<Control>& item) { return item.get() == child; });
    if (it == children_.end()) return false;
    (*it)->parent_ = nullptr;
    children_.erase(it);
    return true;
}

void Control::clearChildren() {
    for (auto& child : children_) child->parent_ = nullptr;
    children_.clear();
}

bool Control::bringChildToFront(Control* child) {
    const auto it = std::find_if(children_.begin(), children_.end(),
        [child](const std::unique_ptr<Control>& item) { return item.get() == child; });
    if (it == children_.end() || std::next(it) == children_.end()) return it != children_.end();
    auto item = std::move(*it);
    children_.erase(it);
    children_.push_back(std::move(item));
    return true;
}

bool Control::sendChildToBack(Control* child) {
    const auto it = std::find_if(children_.begin(), children_.end(),
        [child](const std::unique_ptr<Control>& item) { return item.get() == child; });
    if (it == children_.end() || it == children_.begin()) return it != children_.end();
    auto item = std::move(*it);
    children_.erase(it);
    children_.insert(children_.begin(), std::move(item));
    return true;
}

void Control::collectDrawOrder(std::vector<Control*>& output) {
    if (!visible_) return;
    output.push_back(this);
    for (const auto& child : children_) child->collectDrawOrder(output);
}

Vec2 Control::originInScene() const {
    Vec2 origin{};
    for (const Control* node = this; node; node = node->parent_) {
        origin.x += node->bounds_.x;
        origin.y += node->bounds_.y;
    }
    return origin;
}

Control* Control::hitTest(Vec2 parentLocalPoint) {
    if (!visible_ || !enabled_) return nullptr;
    const Vec2 local{parentLocalPoint.x - bounds_.x, parentLocalPoint.y - bounds_.y};
    const bool inside = local.x >= 0.0f && local.y >= 0.0f &&
                        local.x < bounds_.width && local.y < bounds_.height;
    if (clipChildren_ && !inside) return nullptr;
    for (auto it = children_.rbegin(); it != children_.rend(); ++it) {
        if (Control* hit = (*it)->hitTest(local)) return hit;
    }
    return inside && hitSelf(local) ? this : nullptr;
}

namespace {
Rect intersectRect(Rect a, Rect b) {
 const float l=std::max(a.x,b.x), t=std::max(a.y,b.y);
 const float r=std::min(a.x+a.width,b.x+b.width), btm=std::min(a.y+a.height,b.y+b.height);
 return {l,t,std::max(0.0f,r-l),std::max(0.0f,btm-t)};
}
}
void Control::collectRenderCommands(std::vector<UiRenderCommand>& out, Vec2 parentOrigin, Rect inheritedClip, std::uint32_t& order, bool includeSelf) {
 if(!visible_) return;
 const Vec2 origin{parentOrigin.x+bounds_.x,parentOrigin.y+bounds_.y};
 const Rect absolute{origin.x,origin.y,bounds_.width,bounds_.height};
 const Rect visibleBounds=intersectRect(absolute,inheritedClip);
 if(includeSelf&&visual_!=UiVisualType::None&&visibleBounds.width>0&&visibleBounds.height>0) out.push_back({id_,absolute,visibleBounds,color_,visual_,state_,assetLibrary_,assetIndex_,order++});
 const Rect childClip=clipChildren_?visibleBounds:inheritedClip;
 if(childClip.width<=0||childClip.height<=0) return;
 for(const auto& child:children_) child->collectRenderCommands(out,origin,childClip,order,true);
}
void Control::update(double deltaSeconds) {
    if (!visible_) return;
    for (const auto& child : children_) child->update(deltaSeconds);
}

void Control::onClick() {
    if (enabled_ && onClick_) onClick_();
}

bool Control::hitSelf(Vec2) const {
    // A container participates in layout, clipping and event bubbling, but it
    // must not become an input target merely because the pointer is inside its
    // rectangle. Delphi controls only consume input when they expose an input
    // handler or explicitly request keyboard focus.
    return focusable_ || static_cast<bool>(onClick_) ||
           static_cast<bool>(onPointerDown_) ||
           static_cast<bool>(onPointerMove_) ||
           static_cast<bool>(onPointerUp_) ||
           static_cast<bool>(onPointerCancel_);
}

Window::Window(std::string id) : Control(std::move(id)) {}

void Window::show() {
    setVisible(true);
    if (floating() && parent()) parent()->bringChildToFront(this);
}

Scene::Scene() {
    root_.setBounds({0.0f, 0.0f, 800.0f, 600.0f});
}

Control* Scene::hitTest(Vec2 logicalPoint) {
    return root_.hitTest(logicalPoint);
}

std::vector<Control*> Scene::drawOrder() {
    std::vector<Control*> output;
    root_.collectDrawOrder(output);
    return output;
}
std::vector<UiRenderCommand> Scene::renderCommands() {
    std::vector<UiRenderCommand> out; std::uint32_t order=0;
    root_.collectRenderCommands(out,{}, {0,0,800,600},order,false); return out;
}

void SceneManager::change(std::unique_ptr<Scene> next) {
    ++sceneGeneration_;
    if (captured_) captured_->state_ = captured_->enabled_ ? ControlState::Normal : ControlState::Disabled;
    captured_ = nullptr;
    capturedPointerPoint_ = {};
    focused_ = nullptr;
    if (active_) active_->onExit();
    active_ = std::move(next);
    if (active_) active_->onEnter();
}

void SceneManager::update(double deltaSeconds) {
    if (!active_) return;
    active_->update(deltaSeconds);
    active_->root().update(deltaSeconds);
}

Control* SceneManager::hitTest(Vec2 logicalPoint) {
    return active_ ? active_->hitTest(logicalPoint) : nullptr;
}

std::vector<Control*> SceneManager::drawOrder() {
    return active_ ? active_->drawOrder() : std::vector<Control*>{};
}
std::vector<UiRenderCommand> SceneManager::renderCommands() {
    return active_ ? active_->renderCommands() : std::vector<UiRenderCommand>{};
}

Window* SceneManager::findTopModalWindow(Control* root) {
    // Modal lookup bypasses ordinary hitTest traversal; enforce the same
    // ancestor visibility/enabled rules so an inactive parent cannot leave
    // a descendant modal window blocking the rest of the scene.
    if (!root || !root->visible() || !root->enabled()) return nullptr;
    const auto& children = root->children();
    for (auto it = children.rbegin(); it != children.rend(); ++it) {
        if (Window* nested = findTopModalWindow(it->get())) return nested;
    }
    auto* window = dynamic_cast<Window*>(root);
    return window && window->visible() && window->modal() ? window : nullptr;
}

bool SceneManager::dispatchBubbling(Control* target, Vec2 scenePoint, int phase, std::uint64_t generation) {
    Control* node = target;
    while (node && generation == sceneGeneration_) {
        // Callbacks may detach or destroy the current node or one of its ancestors.
        // Revalidate membership before dereferencing each saved pointer.
        if (!active_ || !containsNode(&active_->rootWindow(), node)) break;
        Control* parent = node->parent_;
        const Vec2 origin = node->originInScene();
        const Vec2 local{scenePoint.x - origin.x, scenePoint.y - origin.y};
        Control::PointerHandler* handler = nullptr;
        switch (phase) {
            case 0: handler = &node->onPointerDown_; break;
            case 1: handler = &node->onPointerMove_; break;
            case 2: handler = &node->onPointerUp_; break;
            case 3: handler = &node->onPointerCancel_; break;
            default: break;
        }
        const bool consumed = handler && *handler && (*handler)(local);
        if (generation != sceneGeneration_ || consumed) return consumed;
        node = parent;
    }
    return false;
}

bool SceneManager::pointerDown(Vec2 logicalPoint) {
    // Never overwrite an active capture: send cancel so the previous control
    // can release pressed/continuous-input state before the new gesture begins.
    if (captured_) pointerCancel();
    Window* modal = active_ ? findTopModalWindow(&active_->rootWindow()) : nullptr;
    if (modal) {
        const Vec2 parentOrigin = modal->parent() ? modal->parent()->originInScene() : Vec2{};
        const Vec2 parentLocal{logicalPoint.x - parentOrigin.x, logicalPoint.y - parentOrigin.y};
        captured_ = modal->hitTest(parentLocal);
        if (!captured_) return true; // A visible modal window blocks controls behind it.
    } else {
        captured_ = hitTest(logicalPoint);
    }
    if (!captured_) {
        capturedPointerPoint_ = {};
        return false;
    }
    capturedPointerPoint_ = logicalPoint;
    captured_->state_ = ControlState::Pressed;
    if (captured_->focusable_) setFocus(captured_);
    const std::uint64_t generation = sceneGeneration_;
    dispatchBubbling(captured_, logicalPoint, 0, generation);
    // Pointer handlers may detach/destroy the captured control without changing scenes.
    if (generation != sceneGeneration_ ||
        !active_ || !containsNode(&active_->rootWindow(), captured_)) {
        captured_ = nullptr;
        capturedPointerPoint_ = {};
    }
    return true;
}

bool SceneManager::pointerMove(Vec2 logicalPoint) {
    if (!captured_) return false;
    Control* target = captured_;
    if (!active_ || !containsNode(&active_->rootWindow(), target)) {
        captured_ = nullptr;
        capturedPointerPoint_ = {};
        return false;
    }
    capturedPointerPoint_ = logicalPoint;
    const std::uint64_t generation = sceneGeneration_;
    dispatchBubbling(target, logicalPoint, 1, generation);
    return true;
}

bool SceneManager::pointerUp(Vec2 logicalPoint) {
    if (!captured_) return false;
    Control* target = captured_;
    if (!active_ || !containsNode(&active_->rootWindow(), target)) {
        captured_ = nullptr;
        capturedPointerPoint_ = {};
        return false;
    }
    Window* modal = active_ ? findTopModalWindow(&active_->rootWindow()) : nullptr;
    Control* releaseTarget = nullptr;
    if (modal) {
        const Vec2 parentOrigin = modal->parent() ? modal->parent()->originInScene() : Vec2{};
        releaseTarget = modal->hitTest({logicalPoint.x - parentOrigin.x, logicalPoint.y - parentOrigin.y});
    } else {
        releaseTarget = hitTest(logicalPoint);
    }
    const bool shouldClick = releaseTarget == target;
    captured_ = nullptr;
    capturedPointerPoint_ = {};
    target->state_ = target->enabled_ ? ControlState::Normal : ControlState::Disabled;
    const std::uint64_t generation = sceneGeneration_;
    dispatchBubbling(target, logicalPoint, 2, generation);
    // An onPointerUp handler may remove its own control. Never dereference it
    // for the click phase unless it is still owned by the active scene.
    if (generation == sceneGeneration_ && shouldClick && active_ &&
        containsNode(&active_->rootWindow(), target)) target->onClick();
    return true;
}

void SceneManager::pointerCancel() {
    if (!captured_) return;
    Control* target = captured_;
    const Vec2 cancelPoint = capturedPointerPoint_;
    captured_ = nullptr;
    capturedPointerPoint_ = {};
    if (!active_ || !containsNode(&active_->rootWindow(), target)) return;
    target->state_ = target->enabled_ ? ControlState::Normal : ControlState::Disabled;
    const std::uint64_t generation = sceneGeneration_;
    dispatchBubbling(target, cancelPoint, 3, generation);
}

bool SceneManager::containsNode(Control* root, Control* candidate) {
    if (!root || !candidate) return false;
    if (root == candidate) return true;
    for (const auto& child : root->children_) {
        if (containsNode(child.get(), candidate)) return true;
    }
    return false;
}

bool SceneManager::setFocus(Control* control) {
    if (!control) { focused_ = nullptr; return true; }
    if (!active_ || !containsNode(&active_->rootWindow(), control) ||
        !control->focusable_) return false;
    // A child cannot receive focus while any parent window is hidden/disabled.
    for (Control* ancestor = control; ancestor; ancestor = ancestor->parent_) {
        if (!ancestor->visible_ || !ancestor->enabled_) return false;
    }
    Window* modal = findTopModalWindow(&active_->rootWindow());
    if (modal && !containsNode(modal, control)) return false;
    focused_ = control;
    return true;
}

void SceneManager::clearFocus() {
    focused_ = nullptr;
}

bool SceneManager::dispatchKey(Control* target, int keyCode, bool isKeyDown) {
    if (!active_ || !target || !containsNode(&active_->rootWindow(), target)) return false;
    for (Control* node = target; node; node = node->parent_) {
        if (!node->visible_ || !node->enabled_) return false;
    }
    // Delphi routes keyboard messages to the single focused control, not by
    // bubbling the key event through its parent windows.
    Control::KeyHandler handler = isKeyDown ? target->onKeyDown_ : target->onKeyUp_;
    return handler ? handler(keyCode) : false;
}

bool SceneManager::keyDown(int keyCode) {
    if (!focused_ || !active_) return false;
    if (!containsNode(&active_->rootWindow(), focused_)) {
        focused_ = nullptr;
        return false;
    }
    Window* modal = findTopModalWindow(&active_->rootWindow());
    if (modal && !containsNode(modal, focused_)) return false;
    return dispatchKey(focused_, keyCode, true);
}

bool SceneManager::keyUp(int keyCode) {
    if (!focused_ || !active_) return false;
    if (!containsNode(&active_->rootWindow(), focused_)) {
        focused_ = nullptr;
        return false;
    }
    Window* modal = findTopModalWindow(&active_->rootWindow());
    if (modal && !containsNode(modal, focused_)) return false;
    return dispatchKey(focused_, keyCode, false);
}

void ClientEngine::resize(int pixelWidth, int pixelHeight) {
    viewport_.resize(pixelWidth, pixelHeight);
}

void ClientEngine::update(double deltaSeconds) {
    scenes_.update(deltaSeconds);
}

void ClientEngine::setScene(std::unique_ptr<Scene> scene) {
    scenes_.change(std::move(scene));
}

bool ClientEngine::pointerDown(Vec2 screenPoint) {
    if (!viewport_.containsScreenPoint(screenPoint)) return false;
    return scenes_.pointerDown(viewport_.screenToLogical(screenPoint));
}

std::vector<Control*> ClientEngine::drawOrder() {
    return scenes_.drawOrder();
}
std::vector<UiRenderCommand> ClientEngine::renderCommands() { return scenes_.renderCommands(); }

bool ClientEngine::pointerMove(Vec2 screenPoint) {
    return scenes_.pointerMove(viewport_.screenToLogical(screenPoint));
}

bool ClientEngine::pointerUp(Vec2 screenPoint) {
    return scenes_.pointerUp(viewport_.screenToLogical(screenPoint));
}

void ClientEngine::pointerCancel() {
    scenes_.pointerCancel();
}

bool ClientEngine::keyDown(int keyCode) {
    return scenes_.keyDown(keyCode);
}

bool ClientEngine::keyUp(int keyCode) {
    return scenes_.keyUp(keyCode);
}

} // namespace mir2
