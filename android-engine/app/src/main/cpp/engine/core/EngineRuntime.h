#pragma once

#include "../assets/DecodeScheduler.h"
#include "../render/GpuResourceRegistry.h"

#include <cstdint>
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
    const std::string& resourceRoot() const { return resourceRoot_; }
    std::uint64_t resourceGeneration() const { return resourceGeneration_; }

    DecodeScheduler& decoder() { return decoder_; }
    GpuResourceRegistry& gpuResources() { return gpuResources_; }

    void onGlContextCreated();
    void onGlContextAboutToBeDestroyed();

private:
    std::string resourceRoot_;
    std::uint64_t resourceGeneration_ = 0;
    DecodeScheduler decoder_{2, 256, 64};
    GpuResourceRegistry gpuResources_;
};

} // namespace mir2::engine
