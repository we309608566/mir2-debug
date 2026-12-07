#include "EngineRuntime.h"

#include <utility>

namespace mir2::engine {

EngineRuntime::EngineRuntime() = default;

EngineRuntime::~EngineRuntime() {
    shutdown();
}

void EngineRuntime::start() {
    std::lock_guard<std::mutex> lock(stateMutex_);
    decoder_.resetGeneration(resourceGeneration_);
    decoder_.start();
}

void EngineRuntime::shutdown() {
    decoder_.stop();
}

std::uint64_t EngineRuntime::setResourceRoot(std::string root) {
    std::lock_guard<std::mutex> lock(stateMutex_);
    resourceRoot_ = std::move(root);
    ++resourceGeneration_;
    decoder_.resetGeneration(resourceGeneration_);
    return resourceGeneration_;
}

std::string EngineRuntime::resourceRoot() const {
    std::lock_guard<std::mutex> lock(stateMutex_);
    return resourceRoot_;
}

std::uint64_t EngineRuntime::resourceGeneration() const {
    std::lock_guard<std::mutex> lock(stateMutex_);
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
