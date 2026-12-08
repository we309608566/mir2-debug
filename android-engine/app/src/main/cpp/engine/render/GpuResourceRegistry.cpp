#include "GpuResourceRegistry.h"

#include <utility>
#include <vector>

namespace mir2::engine {

bool GpuResourceRegistry::bindToCurrentThread() {
    const auto current = std::this_thread::get_id();
    if (ownerThread_ != std::thread::id{} && ownerThread_ != current) return false;
    ownerThread_ = current;
    return true;
}

bool GpuResourceRegistry::resetForCurrentContext() {
    textures_.clear();
    ownerThread_ = std::this_thread::get_id();
    return true;
}

bool GpuResourceRegistry::isOwnerThread() const {
    return ownerThread_ != std::thread::id{} &&
           ownerThread_ == std::this_thread::get_id();
}

bool GpuResourceRegistry::adoptTexture(std::string key, GLuint texture) {
    if (!isOwnerThread() || key.empty() || texture == 0) return false;
    auto it = textures_.find(key);
    if (it != textures_.end() && it->second != texture) {
        const GLuint old = it->second;
        glDeleteTextures(1, &old);
    }
    textures_[std::move(key)] = texture;
    return true;
}

GLuint GpuResourceRegistry::findTexture(const std::string& key) const {
    if (!isOwnerThread()) return 0;
    const auto it = textures_.find(key);
    return it == textures_.end() ? 0 : it->second;
}

bool GpuResourceRegistry::eraseTexture(const std::string& key) {
    if (!isOwnerThread()) return false;
    const auto it = textures_.find(key);
    if (it == textures_.end()) return false;
    const GLuint texture = it->second;
    if (texture != 0) glDeleteTextures(1, &texture);
    textures_.erase(it);
    return true;
}

bool GpuResourceRegistry::releaseAll() {
    if (!isOwnerThread()) return false;
    std::vector<GLuint> handles;
    handles.reserve(textures_.size());
    for (const auto& item : textures_) {
        if (item.second != 0) handles.push_back(item.second);
    }
    if (!handles.empty()) glDeleteTextures(static_cast<GLsizei>(handles.size()), handles.data());
    textures_.clear();
    return true;
}

bool GpuResourceRegistry::abandonAll() {
    if (!isOwnerThread()) return false;
    textures_.clear();
    ownerThread_ = std::thread::id{};
    return true;
}

std::size_t GpuResourceRegistry::textureCount() const {
    if (!isOwnerThread()) return 0;
    return textures_.size();
}

} // namespace mir2::engine
