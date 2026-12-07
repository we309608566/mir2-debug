#include "EngineRuntime.h"

#include <utility>

namespace mir2::engine {

EngineRuntime::EngineRuntime() = default;

EngineRuntime::~EngineRuntime() {
    shutdown();
}

void EngineRuntime::start() {
    decoder_.resetGeneration(resourceGeneration_);
    decoder_.start();
}

void EngineRuntime::shutdown() {
    decoder_.stop();
}

std::uint64_t EngineRuntime::setResourceRoot(std::string root) {
    resourceRoot_ = std::move(root);
    ++resourceGeneration_;
    decoder_.resetGeneration(resourceGeneration_);
    return resourceGeneration_;
}

void EngineRuntime::onGlContextCreated() {
    gpuResources_.bindToCurrentThread();
}

void EngineRuntime::onGlContextAboutToBeDestroyed() {
    if (gpuResources_.isOwnerThread()) gpuResources_.releaseAll();
    else gpuResources_.abandonAll();
}

} // namespace mir2::engine
