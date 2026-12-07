#pragma once

#include <GLES2/gl2.h>
#include <cstddef>
#include <string>
#include <thread>
#include <unordered_map>

namespace mir2::engine {

class GpuResourceRegistry {
public:
    void bindToCurrentThread();
    bool isOwnerThread() const;

    bool adoptTexture(std::string key, GLuint texture);
    GLuint findTexture(const std::string& key) const;
    bool eraseTexture(const std::string& key);
    void releaseAll();
    void abandonAll();

    std::size_t textureCount() const { return textures_.size(); }

private:
    std::thread::id ownerThread_{};
    std::unordered_map<std::string, GLuint> textures_;
};

} // namespace mir2::engine
