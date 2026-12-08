#pragma once

#include "../assets/DecodeScheduler.h"
#include "../render/GpuResourceRegistry.h"

#include <cstdint>
#include <mutex>
#include <string>

namespace mir2::engine {

class EngineRuntime {
public:
    EngineRuntime();
    ~EngineRuntime();

    EngineRuntime(const EngineRuntime&) = delete;
    EngineRuntime& operator=(const EngineRuntime&) = delete;

    void start();
    void shutdown();

    std::uint64_t setResourceRoot(std::string root);
    // Return snapshots: callers never retain references into mutable runtime state.
    std::string resourceRoot() const;
    std::uint64_t resourceGeneration() const;

    DecodeScheduler& decoder() { return decoder_; }
    GpuResourceRegistry& gpuResources() { return gpuResources_; }

    bool onGlContextCreated();
    // Must be called on the GL owner thread while the context is still current.
    bool onGlContextAboutToBeDestroyed();

private:
    mutable std::mutex stateMutex_;
    std::string resourceRoot_;
    std::uint64_t resourceGeneration_ = 0;
    DecodeScheduler decoder_{2, 256, 64, 64u * 1024u * 1024u};
    GpuResourceRegistry gpuResources_;
};

} // namespace mir2::engine
