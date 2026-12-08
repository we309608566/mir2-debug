#include "DecodeScheduler.h"

#include <algorithm>
#include <utility>

namespace mir2::engine {
namespace {
std::string pendingKey(std::uint64_t generation, const std::string& key) {
    return std::to_string(generation) + ":" + key;
}
}

DecodeScheduler::DecodeScheduler(std::size_t workerCount,
                                 std::size_t requestLimit,
                                 std::size_t resultLimit,
                                 std::size_t resultByteLimit)
    : workerCount_(std::max<std::size_t>(1, workerCount)),
      requestLimit_(std::max<std::size_t>(1, requestLimit)),
      resultLimit_(std::max<std::size_t>(1, resultLimit)),
      resultByteLimit_(std::max<std::size_t>(1, resultByteLimit)) {}

DecodeScheduler::~DecodeScheduler() {
    stop();
}

void DecodeScheduler::start() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (running_) return;
    stopping_ = false;
    running_ = true;
    workers_.reserve(workerCount_);
    for (std::size_t i = 0; i < workerCount_; ++i) {
        workers_.emplace_back(&DecodeScheduler::workerLoop, this);
    }
}

void DecodeScheduler::stop() {
    {
        std::lock_guard<std::mutex> lock(mutex_);
        if (!running_ && workers_.empty()) return;
        stopping_ = true;
        wake_.notify_all();
    }
    for (auto& worker : workers_) {
        if (worker.joinable()) worker.join();
    }
    std::lock_guard<std::mutex> lock(mutex_);
    workers_.clear();
    requests_.clear();
    results_.clear();
    queuedResultBytes_ = 0;
    pendingKeys_.clear();
    activeCount_ = 0;
    running_ = false;
    stopping_ = false;
}

void DecodeScheduler::resetGeneration(std::uint64_t generation) {
    std::lock_guard<std::mutex> lock(mutex_);
    generation_ = generation;
    requests_.clear();
    results_.clear();
    queuedResultBytes_ = 0;
    pendingKeys_.clear();
}

bool DecodeScheduler::submit(DecodeRequest request) {
    if (request.key.empty() || (!request.decode && !request.decodePayload)) return false;
    std::lock_guard<std::mutex> lock(mutex_);
    if (!running_ || stopping_ || request.generation != generation_) return false;
    const std::string key = pendingKey(request.generation, request.key);
    if (pendingKeys_.find(key) != pendingKeys_.end()) return true;
    if (requests_.size() + activeCount_ >= requestLimit_) return false;
    pendingKeys_.insert(key);
    requests_.push_back(std::move(request));
    wake_.notify_one();
    return true;
}

bool DecodeScheduler::tryPop(DecodeResult& result) {
    std::lock_guard<std::mutex> lock(mutex_);
    while (!results_.empty()) {
        result = std::move(results_.front());
        results_.pop_front();
        queuedResultBytes_ -= std::min(queuedResultBytes_, result.payloadBytes);
        pendingKeys_.erase(pendingKey(result.generation, result.key));
        if (result.generation == generation_) return true;
    }
    return false;
}

std::size_t DecodeScheduler::pendingCount() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return requests_.size() + activeCount_;
}

std::size_t DecodeScheduler::resultCount() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return results_.size();
}

std::uint64_t DecodeScheduler::generation() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return generation_;
}

void DecodeScheduler::workerLoop() {
    for (;;) {
        DecodeRequest request;
        {
            std::unique_lock<std::mutex> lock(mutex_);
            wake_.wait(lock, [this] { return stopping_ || !requests_.empty(); });
            if (stopping_) return;
            request = std::move(requests_.front());
            requests_.pop_front();
            ++activeCount_;
        }

        DecodeResult result;
        result.generation = request.generation;
        result.key = request.key;
        try {
            if (request.decodePayload) {
                result.payload = request.decodePayload();
                result.success = static_cast<bool>(result.payload);
                if (result.success && request.payloadSize)
                    result.payloadBytes = request.payloadSize(result.payload);
            } else {
                result.bytes = request.decode();
                result.success = !result.bytes.empty();
                result.payloadBytes = result.bytes.size();
            }
        } catch (...) {
            result.success = false;
            result.bytes.clear();
            result.payload.reset();
            result.payloadBytes = 0;
        }

        std::lock_guard<std::mutex> lock(mutex_);
        if (activeCount_ > 0) --activeCount_;
        if (stopping_) return;
        if (result.generation != generation_) {
            pendingKeys_.erase(pendingKey(result.generation, result.key));
            continue;
        }
        if (result.payloadBytes > resultByteLimit_) {
            result.success = false;
            result.bytes.clear();
            result.payload.reset();
            result.payloadBytes = 0;
        }
        while (!results_.empty() &&
               (results_.size() >= resultLimit_ ||
                result.payloadBytes > resultByteLimit_ - queuedResultBytes_)) {
            // Keep both result count and decoded CPU memory bounded.
            const auto dropped = std::move(results_.front());
            results_.pop_front();
            queuedResultBytes_ -= std::min(queuedResultBytes_, dropped.payloadBytes);
            pendingKeys_.erase(pendingKey(dropped.generation, dropped.key));
        }
        if (result.payloadBytes > resultByteLimit_ - queuedResultBytes_) {
            pendingKeys_.erase(pendingKey(result.generation, result.key));
            continue;
        }
        queuedResultBytes_ += result.payloadBytes;
        results_.push_back(std::move(result));
    }
}

} // namespace mir2::engine
