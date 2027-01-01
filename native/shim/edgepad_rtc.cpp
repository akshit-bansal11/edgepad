// See edgepad_rtc.h. libdatachannel calls back on its own threads, so everything a callback touches sits behind the
// channel's or the peer's mutex, and a callback holds only a weak pointer to its owner.
#include "edgepad_rtc.h"

#include <algorithm>
#include <chrono>
#include <condition_variable>
#include <cstddef>
#include <cstring>
#include <deque>
#include <map>
#include <memory>
#include <mutex>
#include <string>
#include <utility>
#include <variant>
#include <vector>

#include <rtc/rtc.hpp>

namespace {

constexpr size_t kBufferedHigh = 1024 * 1024;

struct Channel {
    std::mutex mutex;
    std::condition_variable changed;
    std::shared_ptr<rtc::DataChannel> dc;
    std::deque<rtc::binary> queue;
    size_t queued = 0;
    bool open = false;
    bool closed = false;

    // Wakes every blocked call; what is already queued can still be read.
    void finish() {
        {
            std::lock_guard<std::mutex> lock(mutex);
            closed = true;
        }
        changed.notify_all();
    }

    void close() {
        finish();
        dc->close();
    }
};

struct Peer {
    std::mutex mutex;
    std::condition_variable changed;
    std::shared_ptr<rtc::PeerConnection> pc;
    std::vector<std::shared_ptr<Channel>> channels;
    std::deque<int> incoming;
    bool gathered = false;
    bool failed = false;
};

std::mutex registry_mutex;
std::map<int, std::shared_ptr<Peer>> peers;
std::map<int, std::shared_ptr<Channel>> channels;
int last_handle = 0;

template <typename T> int put(std::map<int, std::shared_ptr<T>>& into, std::shared_ptr<T> item) {
    std::lock_guard<std::mutex> lock(registry_mutex);
    into.emplace(++last_handle, std::move(item));
    return last_handle;
}

template <typename T> std::shared_ptr<T> get(const std::map<int, std::shared_ptr<T>>& from, int handle) {
    std::lock_guard<std::mutex> lock(registry_mutex);
    const auto found = from.find(handle);
    return found == from.end() ? nullptr : found->second;
}

template <typename T> std::shared_ptr<T> take(std::map<int, std::shared_ptr<T>>& from, int handle) {
    std::lock_guard<std::mutex> lock(registry_mutex);
    const auto found = from.find(handle);
    if (found == from.end()) {
        return nullptr;
    }
    auto item = found->second;
    from.erase(found);
    return item;
}

std::chrono::milliseconds wait_time(int ms) { return std::chrono::milliseconds(std::clamp(ms, 0, 60000)); }

// Every export runs inside this: an exception must not cross into C# or Kotlin, and is not logged, since a
// library's message may hold an address.
template <typename F> int guarded(F body) noexcept {
    try {
        return body();
    } catch (...) {
        return EP_ERROR;
    }
}

// Null when the peer already has its channels.
std::shared_ptr<Channel> adopt(Peer& peer, std::shared_ptr<rtc::DataChannel> dc) {
    auto channel = std::make_shared<Channel>();
    channel->dc = dc;
    {
        std::lock_guard<std::mutex> lock(peer.mutex);
        // A closed channel gives its place back.
        peer.channels.erase(std::remove_if(peer.channels.begin(), peer.channels.end(),
                                           [](const std::shared_ptr<Channel>& c) {
                                               std::lock_guard<std::mutex> inner(c->mutex);
                                               return c->closed;
                                           }),
                            peer.channels.end());
        if (peer.channels.size() >= EP_MAX_CHANNELS) {
            return nullptr;
        }
        peer.channels.push_back(channel);
    }
    const std::weak_ptr<Channel> weak = channel;
    dc->onOpen([weak] {
        if (auto c = weak.lock()) {
            {
                std::lock_guard<std::mutex> lock(c->mutex);
                c->open = true;
            }
            c->changed.notify_all();
        }
    });
    dc->onClosed([weak] {
        if (auto c = weak.lock()) {
            c->finish();
        }
    });
    dc->onBufferedAmountLow([weak] {
        if (auto c = weak.lock()) {
            c->changed.notify_all();
        }
    });
    dc->setBufferedAmountLowThreshold(kBufferedHigh / 2);
    dc->onMessage([weak](rtc::message_variant message) {
        auto c = weak.lock();
        if (!c) {
            return;
        }
        auto* data = std::get_if<rtc::binary>(&message);
        bool refuse = false;
        {
            std::lock_guard<std::mutex> lock(c->mutex);
            if (c->closed) {
                return;
            }
            // Text, an oversize message, or a reader too far behind: the channel ends rather than grows.
            if (data == nullptr || data->empty() || data->size() > EP_MAX_MESSAGE || c->queued + data->size() > EP_MAX_QUEUE) {
                refuse = true;
            } else {
                c->queued += data->size();
                c->queue.push_back(std::move(*data));
            }
        }
        if (refuse) {
            c->close();
        } else {
            c->changed.notify_all();
        }
    });
    return channel;
}

// The SDP once gathering is done, into the caller's buffer.
int describe(Peer& peer, char* sdp, int cap, int timeout_ms) {
    {
        std::unique_lock<std::mutex> lock(peer.mutex);
        if (!peer.changed.wait_for(lock, wait_time(timeout_ms), [&peer] { return peer.gathered || peer.failed; })) {
            return EP_TIMEOUT;
        }
        if (peer.failed) {
            return EP_ERROR;
        }
    }
    const auto description = peer.pc->localDescription();
    if (!description) {
        return EP_ERROR;
    }
    const std::string text = std::string(*description);
    if (text.size() > EP_MAX_SDP || text.size() > static_cast<size_t>(cap)) {
        return EP_TOO_BIG;
    }
    std::memcpy(sdp, text.data(), text.size());
    return static_cast<int>(text.size());
}

bool sdp_ok(const char* sdp, int len) { return sdp != nullptr && len > 0 && len <= EP_MAX_SDP; }

} // namespace

extern "C" {

int ep_peer_new(const char* stun_url, int stun_len) {
    return guarded([&] {
        if (stun_len < 0 || stun_len > 255 || (stun_len > 0 && stun_url == nullptr)) {
            return EP_ERROR;
        }
        rtc::Configuration config;
        config.disableAutoNegotiation = true;
        config.maxMessageSize = EP_MAX_MESSAGE;
        if (stun_len > 0) {
            const std::string url(stun_url, static_cast<size_t>(stun_len));
            // Never TURN: nothing is relayed.
            if (url.rfind("stun:", 0) != 0) {
                return EP_ERROR;
            }
            config.iceServers.emplace_back(url);
        }
        auto peer = std::make_shared<Peer>();
        peer->pc = std::make_shared<rtc::PeerConnection>(config);
        const std::weak_ptr<Peer> weak = peer;
        peer->pc->onGatheringStateChange([weak](rtc::PeerConnection::GatheringState state) {
            if (state != rtc::PeerConnection::GatheringState::Complete) {
                return;
            }
            if (auto p = weak.lock()) {
                {
                    std::lock_guard<std::mutex> lock(p->mutex);
                    p->gathered = true;
                }
                p->changed.notify_all();
            }
        });
        peer->pc->onStateChange([weak](rtc::PeerConnection::State state) {
            // The library ends a connection on Disconnected too: it does not come back.
            if (state != rtc::PeerConnection::State::Failed && state != rtc::PeerConnection::State::Closed &&
                state != rtc::PeerConnection::State::Disconnected) {
                return;
            }
            if (auto p = weak.lock()) {
                std::vector<std::shared_ptr<Channel>> open;
                {
                    std::lock_guard<std::mutex> lock(p->mutex);
                    p->failed = true;
                    open = p->channels;
                }
                p->changed.notify_all();
                for (const auto& channel : open) {
                    channel->finish();
                }
            }
        });
        peer->pc->onDataChannel([weak](std::shared_ptr<rtc::DataChannel> dc) {
            auto p = weak.lock();
            if (!p) {
                return;
            }
            auto channel = dc->label().size() <= EP_MAX_LABEL ? adopt(*p, dc) : nullptr;
            if (!channel) {
                dc->close();
                return;
            }
            // Already open when it arrives, and onOpen may not fire again.
            if (dc->isOpen()) {
                std::lock_guard<std::mutex> lock(channel->mutex);
                channel->open = true;
            }
            const int handle = put(channels, channel);
            {
                std::lock_guard<std::mutex> lock(p->mutex);
                p->incoming.push_back(handle);
            }
            p->changed.notify_all();
        });
        return put(peers, peer);
    });
}

int ep_peer_offer(int peer, char* sdp, int cap, int timeout_ms) {
    return guarded([&] {
        auto p = get(peers, peer);
        if (!p || sdp == nullptr || cap <= 0) {
            return EP_ERROR;
        }
        p->pc->setLocalDescription(rtc::Description::Type::Offer);
        return describe(*p, sdp, cap, timeout_ms);
    });
}

int ep_peer_answer(int peer, const char* offer, int offer_len, char* sdp, int cap, int timeout_ms) {
    return guarded([&] {
        auto p = get(peers, peer);
        if (!p || !sdp_ok(offer, offer_len) || sdp == nullptr || cap <= 0) {
            return EP_ERROR;
        }
        p->pc->setRemoteDescription(rtc::Description(std::string(offer, static_cast<size_t>(offer_len)), "offer"));
        p->pc->setLocalDescription(rtc::Description::Type::Answer);
        return describe(*p, sdp, cap, timeout_ms);
    });
}

int ep_peer_accept_answer(int peer, const char* sdp, int sdp_len) {
    return guarded([&] {
        auto p = get(peers, peer);
        if (!p || !sdp_ok(sdp, sdp_len)) {
            return EP_ERROR;
        }
        p->pc->setRemoteDescription(rtc::Description(std::string(sdp, static_cast<size_t>(sdp_len)), "answer"));
        return 0;
    });
}

int ep_peer_failed(int peer) {
    return guarded([&] {
        auto p = get(peers, peer);
        if (!p) {
            return EP_ERROR;
        }
        std::lock_guard<std::mutex> lock(p->mutex);
        return p->failed ? 1 : 0;
    });
}

void ep_peer_close(int peer) {
    guarded([&] {
        auto p = take(peers, peer);
        if (!p) {
            return 0;
        }
        std::vector<std::shared_ptr<Channel>> open;
        std::deque<int> unclaimed;
        {
            std::lock_guard<std::mutex> lock(p->mutex);
            p->failed = true;
            open = p->channels;
            unclaimed.swap(p->incoming);
        }
        p->changed.notify_all();
        // Nobody was given these handles.
        for (const int handle : unclaimed) {
            take(channels, handle);
        }
        // The other handles stay until ep_channel_close: a reader can still take what had arrived.
        for (const auto& channel : open) {
            channel->close();
        }
        p->pc->close();
        return 0;
    });
}

int ep_channel_new(int peer, const char* label, int label_len, int lifetime_ms) {
    return guarded([&] {
        auto p = get(peers, peer);
        if (!p || label == nullptr || label_len <= 0 || label_len > EP_MAX_LABEL || lifetime_ms < 0) {
            return EP_ERROR;
        }
        rtc::DataChannelInit init;
        if (lifetime_ms > 0) {
            init.reliability.unordered = true;
            init.reliability.maxPacketLifeTime = std::chrono::milliseconds(lifetime_ms);
        }
        auto channel = adopt(*p, p->pc->createDataChannel(std::string(label, static_cast<size_t>(label_len)), init));
        return channel ? put(channels, channel) : EP_ERROR;
    });
}

int ep_channel_accept(int peer, int timeout_ms) {
    return guarded([&] {
        auto p = get(peers, peer);
        if (!p) {
            return EP_ERROR;
        }
        std::unique_lock<std::mutex> lock(p->mutex);
        if (!p->changed.wait_for(lock, wait_time(timeout_ms), [&p] { return !p->incoming.empty() || p->failed; })) {
            return EP_TIMEOUT;
        }
        if (p->incoming.empty()) {
            return 0;
        }
        const int handle = p->incoming.front();
        p->incoming.pop_front();
        return handle;
    });
}

int ep_channel_label(int channel, char* out, int cap) {
    return guarded([&] {
        auto c = get(channels, channel);
        if (!c || out == nullptr || cap <= 0) {
            return EP_ERROR;
        }
        const std::string label = c->dc->label();
        if (label.size() > static_cast<size_t>(cap)) {
            return EP_TOO_BIG;
        }
        std::memcpy(out, label.data(), label.size());
        return static_cast<int>(label.size());
    });
}

int ep_channel_wait_open(int channel, int timeout_ms) {
    return guarded([&] {
        auto c = get(channels, channel);
        if (!c) {
            return EP_ERROR;
        }
        std::unique_lock<std::mutex> lock(c->mutex);
        if (!c->changed.wait_for(lock, wait_time(timeout_ms), [&c] { return c->open || c->closed; })) {
            return EP_TIMEOUT;
        }
        return c->closed ? 0 : 1;
    });
}

int ep_send(int channel, const uint8_t* data, int len) {
    return guarded([&] {
        auto c = get(channels, channel);
        if (!c || data == nullptr || len <= 0) {
            return EP_ERROR;
        }
        if (len > EP_MAX_MESSAGE || static_cast<size_t>(len) > c->dc->maxMessageSize()) {
            return EP_TOO_BIG;
        }
        {
            std::unique_lock<std::mutex> lock(c->mutex);
            // Polled as well as signalled: a low-buffer signal between the test and the wait would be lost.
            while (!c->closed && c->dc->bufferedAmount() > kBufferedHigh) {
                c->changed.wait_for(lock, std::chrono::milliseconds(20));
            }
            if (c->closed) {
                return EP_ERROR;
            }
        }
        // Outside the lock: the library may call back from inside.
        c->dc->send(reinterpret_cast<const std::byte*>(data), static_cast<size_t>(len));
        return len;
    });
}

int ep_recv(int channel, uint8_t* out, int cap, int timeout_ms) {
    return guarded([&] {
        auto c = get(channels, channel);
        if (!c || out == nullptr || cap <= 0) {
            return EP_ERROR;
        }
        std::unique_lock<std::mutex> lock(c->mutex);
        if (!c->changed.wait_for(lock, wait_time(timeout_ms), [&c] { return !c->queue.empty() || c->closed; })) {
            return EP_TIMEOUT;
        }
        if (c->queue.empty()) {
            return 0;
        }
        const rtc::binary& front = c->queue.front();
        if (front.size() > static_cast<size_t>(cap)) {
            return EP_TOO_BIG;
        }
        const int size = static_cast<int>(front.size());
        std::memcpy(out, front.data(), front.size());
        c->queued -= front.size();
        c->queue.pop_front();
        return size;
    });
}

void ep_channel_close(int channel) {
    guarded([&] {
        if (auto c = take(channels, channel)) {
            c->close();
        }
        return 0;
    });
}

} // extern "C"
