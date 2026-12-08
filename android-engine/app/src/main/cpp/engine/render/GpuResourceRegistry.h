#pragma once

#include <GLES2/gl2.h>
#include <cstddef>
#include <string>
#include <thread>
#include <unordered_map>

namespace mir2::engine {

class GpuResourceRegistry {
public:
    // All registry operations are GL-thread confined. Binding is accepted only
    // when unbound or when called again by the current owner.
    bool bindToCurrentThread();
    // Called by GLSurfaceView.onSurfaceCreated after EGL has supplied a new context.
    // Old texture names belong to the lost context and must be discarded, not deleted.
    bool resetForCurrentContext();
    bool isOwnerThread() const;

    bool adoptTexture(std::string key, GLuint texture);
    GLuint findTexture(const std::string& key) const;
    bool eraseTexture(const std::string& key);
    bool releaseAll();

    // Drop names without issuing GL calls, but only from the bound owner thread
    // after its context has become unusable.
    bool abandonAll();
    std::size_t textureCount() const;

private:
    std::thread::id ownerThread_{};
    std::unordered_map<std::string, GLuint> textures_;
};

} // namespace mir2::engine
