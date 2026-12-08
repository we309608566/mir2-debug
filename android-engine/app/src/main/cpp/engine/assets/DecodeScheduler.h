#pragma once

#include <condition_variable>
#include <cstdint>
#include <deque>
#include <functional>
#include <mutex>
#include <memory>
#include <string>
#include <thread>
#include <unordered_set>
#include <vector>

namespace mir2::engine {

struct DecodeRequest {
    std::uint64_t generation = 0;
    std::string key;
    std::function<std::vector<std::uint8_t>()> decode;
    std::function<std::shared_ptr<void>()> decodePayload;
    std::function<std::size_t(const std::shared_ptr<void>&)> payloadSize;
};

struct DecodeResult {
    std::uint64_t generation = 0;
    std::string key;
    std::vector<std::uint8_t> bytes;
    std::shared_ptr<void> payload;
    std::size_t payloadBytes = 0;
    bool success = false;
};

class DecodeScheduler {
public:
    DecodeScheduler(std::size_t workerCount, std::size_t requestLimit, std::size_t resultLimit,
                    std::size_t resultByteLimit = 64u * 1024u * 1024u);
    ~DecodeScheduler();

    DecodeScheduler(const DecodeScheduler&) = delete;
    DecodeScheduler& operator=(const DecodeScheduler&) = delete;

    void start();
    void stop();
    void resetGeneration(std::uint64_t generation);
    bool submit(DecodeRequest request);
    bool tryPop(DecodeResult& result);

    std::size_t pendingCount() const;
    std::size_t resultCount() const;
    std::uint64_t generation() const;

private:
    void workerLoop();

    const std::size_t workerCount_;
    const std::size_t requestLimit_;
    const std::size_t resultLimit_;
    const std::size_t resultByteLimit_;

    mutable std::mutex mutex_;
    std::condition_variable wake_;
    std::deque<DecodeRequest> requests_;
    std::deque<DecodeResult> results_;
    std::unordered_set<std::string> pendingKeys_;
    std::size_t activeCount_ = 0;
    std::size_t queuedResultBytes_ = 0;
    std::vector<std::thread> workers_;
    std::uint64_t generation_ = 0;
    bool running_ = false;
    bool stopping_ = false;
};

} // namespace mir2::engine
