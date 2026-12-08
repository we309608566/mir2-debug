#include "EngineCore.h"

#include <algorithm>
#include <cmath>
#include <utility>
#include <GLES2/gl2.h>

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
    if (child) children_.push_back(std::move(child));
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

void Control::update(double deltaSeconds) {
    if (!visible_) return;
    for (const auto& child : children_) child->update(deltaSeconds);
}

void Control::onClick() {
    if (enabled_ && onClick_) onClick_();
}

bool Control::hitSelf(Vec2) const { return true; }

Scene::Scene() {
    root_.setBounds({0.0f, 0.0f, 800.0f, 600.0f});
}

Control* Scene::hitTest(Vec2 logicalPoint) {
    return root_.hitTest(logicalPoint);
}

void SceneManager::change(std::unique_ptr<Scene> next) {
    if (active_) active_->onExit();
    active_ = std::move(next);
    if (active_) active_->onEnter();
}

void SceneManager::update(double deltaSeconds) {
    if (active_) active_->update(deltaSeconds);
}

Control* SceneManager::hitTest(Vec2 logicalPoint) {
    return active_ ? active_->hitTest(logicalPoint) : nullptr;
}

void GraphicsProgramSet::replace(std::uint32_t solid, std::uint32_t textured,
                                int solidPosition, int solidColor,
                                int texturePosition, int textureUv, int textureSampler) {
    release();
    solid_ = solid;
    textured_ = textured;
    solidPosition_ = solidPosition;
    solidColor_ = solidColor;
    texturePosition_ = texturePosition;
    textureUv_ = textureUv;
    textureSampler_ = textureSampler;
}

void GraphicsProgramSet::abandon() {
    solid_ = 0;
    textured_ = 0;
    solidPosition_ = solidColor_ = -1;
    texturePosition_ = textureUv_ = textureSampler_ = -1;
}

void GraphicsProgramSet::release() {
    if (solid_ != 0) {
        const GLuint handle = static_cast<GLuint>(solid_);
        glDeleteProgram(handle);
    }
    if (textured_ != 0) {
        const GLuint handle = static_cast<GLuint>(textured_);
        glDeleteProgram(handle);
    }
    solid_ = 0;
    textured_ = 0;
    solidPosition_ = solidColor_ = -1;
    texturePosition_ = textureUv_ = textureSampler_ = -1;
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

} // namespace mir2
