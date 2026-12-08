#include "engine/assets/DecodeScheduler.h"
#include <cassert>
#include <chrono>
#include <future>
#include <memory>
#include <thread>
#include <utility>

using namespace std::chrono_literals;

int main() {
    mir2::engine::DecodeScheduler scheduler(1, 1, 4, sizeof(int));
    scheduler.resetGeneration(7);
    scheduler.start();

    std::promise<void> release;
    auto gate = release.get_future().share();
    std::promise<void> started;
    auto startedFuture = started.get_future();

    mir2::engine::DecodeRequest first;
    first.generation = 7;
    first.key = "payload:first";
    first.decodePayload = [&]() -> std::shared_ptr<void> {
        started.set_value();
        gate.wait();
        return std::make_shared<int>(42);
    };
    first.payloadSize = [](const std::shared_ptr<void>&) { return sizeof(int); };
    assert(scheduler.submit(std::move(first)));
    assert(startedFuture.wait_for(2s) == std::future_status::ready);

    mir2::engine::DecodeRequest second;
    second.generation = 7;
    second.key = "payload:second";
    second.decode = [] { return std::vector<std::uint8_t>{1}; };
    assert(!scheduler.submit(std::move(second)));
    assert(scheduler.pendingCount() == 1);

    release.set_value();
    mir2::engine::DecodeResult result;
    bool received = false;
    for (int i = 0; i < 200 && !received; ++i) {
        received = scheduler.tryPop(result);
        if (!received) std::this_thread::sleep_for(5ms);
    }
    assert(received);
    assert(result.success && result.generation == 7 && result.key == "payload:first");
    assert(result.payload && *std::static_pointer_cast<int>(result.payload) == 42);
    assert(result.payloadBytes == sizeof(int));
    assert(scheduler.pendingCount() == 0);

    mir2::engine::DecodeRequest oversized;
    oversized.generation = 7;
    oversized.key = "payload:oversized";
    oversized.decodePayload = []() -> std::shared_ptr<void> { return std::make_shared<int>(7); };
    oversized.payloadSize = [](const std::shared_ptr<void>&) { return sizeof(int) * 2; };
    assert(scheduler.submit(std::move(oversized)));
    received = false;
    for (int i = 0; i < 200 && !received; ++i) {
        received = scheduler.tryPop(result);
        if (!received) std::this_thread::sleep_for(5ms);
    }
    assert(received && !result.success && !result.payload && result.payloadBytes == 0);

    mir2::engine::DecodeRequest stale;
    stale.generation = 7;
    stale.key = "stale";
    stale.decode = [] { return std::vector<std::uint8_t>{9}; };
    assert(scheduler.submit(std::move(stale)));
    scheduler.resetGeneration(8);
    for (int i = 0; i < 100 && scheduler.pendingCount() != 0; ++i)
        std::this_thread::sleep_for(2ms);
    assert(scheduler.generation() == 8);
    scheduler.stop();
    return 0;
}
