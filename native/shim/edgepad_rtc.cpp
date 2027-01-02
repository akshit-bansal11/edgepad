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

// What a queued message costs beside its bytes, so that many tiny ones are bounded too.
constexpr size_t kMessageCost = 64;

struct Peer;

// One lock for a peer and all its channels: its mutex. `peer`, `dc` and `handle` do not change once set.
struct Channel {
    std::shared_ptr<Peer> peer; // released with the handle, which breaks the cycle with Peer::channels
    std::shared_ptr<rtc::DataChannel> dc;
    int handle = 0;
    std::deque<rtc::binary> queue;
    size_t cost = 0;
    bool open = false;
    bool closed = false;
    bool claimed = false; // the caller has the handle
};

struct Peer {
    std::mutex mutex;
    std::condition_variable changed;
    std::shared_ptr<rtc::PeerConnection> pc;
    std::map<int, std::shared_ptr<Channel>> channels; // every handle not yet freed
    std::deque<int> incoming;                         // those of them not yet accepted
    size_t cost = 0;
    bool gathered = false;
    bool failed = false;
};

// Locked after a peer's mutex when both are, never before it.
std::mutex registry_mutex;
std::map<int, std::shared_ptr<Peer>> peer_handles;
std::map<int, std::shared_ptr<Channel>> channel_handles;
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

// Frees a handle and what waited on it. The caller holds the peer's mutex, and a reference to the channel that
// outlives the lock.
void release(Peer& peer, Channel& channel) {
    if (peer.channels.erase(channel.handle) == 0) {
        return;
    }
    peer.incoming.erase(std::remove(peer.incoming.begin(), peer.incoming.end(), channel.handle), peer.incoming.end());
    peer.cost -= channel.cost;
    channel.cost = 0;
    channel.queue.clear();
    channel.closed = true;
    take(channel_handles, channel.handle);
}

// Ends the connection and wakes every blocked call. Channels nobody was given are freed.
void shut_down(const std::shared_ptr<Peer>& peer) {
    std::vector<std::shared_ptr<Channel>> all; // declared first, so destroyed after the lock
    {
        std::lock_guard<std::mutex> lock(peer->mutex);
        peer->failed = true;
        for (const auto& entry : peer->channels) {
            all.push_back(entry.second);
        }
        for (const auto& channel : all) {
            channel->closed = true;
            if (!channel->claimed) {
                release(*peer, *channel);
            }
        }
    }
    peer->changed.notify_all();
    for (const auto& channel : all) {
        channel->dc->close();
    }
    peer->pc->close();
}

// Gives a channel its handle and its callbacks. Null when the peer has ended or holds EP_MAX_CHANNELS.
std::shared_ptr<Channel> adopt(const std::shared_ptr<Peer>& peer, std::shared_ptr<rtc::DataChannel> dc, bool claimed) {
    auto channel = std::make_shared<Channel>();
    channel->peer = peer;
    channel->dc = dc;
    channel->claimed = claimed;
    {
        std::lock_guard<std::mutex> lock(peer->mutex);
        if (peer->failed || peer->channels.size() >= EP_MAX_CHANNELS) {
            return nullptr;
        }
        channel->handle = put(channel_handles, channel);
        peer->channels.emplace(channel->handle, channel);
    }
    // Weak: a callback for a channel already freed finds nothing, or finds it closed.
    const std::weak_ptr<Channel> weak = channel;
    const auto ended = [weak] {
        if (auto c = weak.lock()) {
            {
                std::lock_guard<std::mutex> lock(c->peer->mutex);
                c->closed = true;
                if (!c->claimed) {
                    release(*c->peer, *c);
                }
            }
            c->peer->changed.notify_all();
        }
    };
    dc->onOpen([weak] {
        if (auto c = weak.lock()) {
            {
                std::lock_guard<std::mutex> lock(c->peer->mutex);
                c->open = true;
            }
            c->peer->changed.notify_all();
        }
    });
    dc->onClosed(ended);
    dc->onBufferedAmountLow([weak] {
        if (auto c = weak.lock()) {
            c->peer->changed.notify_all();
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
            std::lock_guard<std::mutex> lock(c->peer->mutex);
            if (c->closed) {
                return;
            }
            if (data == nullptr || data->empty() || data->size() > EP_MAX_MESSAGE) {
                refuse = true;
            } else {
                const size_t cost = data->size() + kMessageCost;
                if (c->cost + cost > EP_MAX_QUEUE || c->peer->cost + cost > EP_MAX_PEER_QUEUE) {
                    refuse = true;
                } else {
                    c->cost += cost;
                    c->peer->cost += cost;
                    c->queue.push_back(std::move(*data));
                }
            }
        }
        // Never dropped quietly: a message that cannot be kept ends the connection.
        if (refuse) {
            shut_down(c->peer);
        } else {
            c->peer->changed.notify_all();
        }
    });
    // Either may have happened before its callback was there. An incoming channel is offered to accept only now.
    const bool open = dc->isOpen();
    const bool closed = dc->isClosed();
    {
        std::lock_guard<std::mutex> lock(peer->mutex);
        channel->open = channel->open || open;
        if (closed) {
            channel->closed = true;
            if (!claimed) {
                release(*peer, *channel);
            }
        } else if (!claimed && peer->channels.count(channel->handle) != 0) {
            peer->incoming.push_back(channel->handle);
        }
    }
    peer->changed.notify_all();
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
                shut_down(p);
            }
        });
        peer->pc->onDataChannel([weak](std::shared_ptr<rtc::DataChannel> dc) {
            auto p = weak.lock();
            if (!p) {
                return;
            }
            if (dc->label().size() > EP_MAX_LABEL) {
                dc->close();
                return;
            }
            // One channel over the limit: the other side is not playing by the rules, so all of it ends.
            if (!adopt(p, dc, false)) {
                dc->close();
                shut_down(p);
            }
        });
        return put(peer_handles, peer);
    });
}

int ep_peer_offer(int peer, char* sdp, int cap, int timeout_ms) {
    return guarded([&] {
        auto p = get(peer_handles, peer);
        if (!p || sdp == nullptr || cap <= 0) {
            return EP_ERROR;
        }
        p->pc->setLocalDescription(rtc::Description::Type::Offer);
        return describe(*p, sdp, cap, timeout_ms);
    });
}

int ep_peer_answer(int peer, const char* offer, int offer_len, char* sdp, int cap, int timeout_ms) {
    return guarded([&] {
        auto p = get(peer_handles, peer);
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
        auto p = get(peer_handles, peer);
        if (!p || !sdp_ok(sdp, sdp_len)) {
            return EP_ERROR;
        }
        p->pc->setRemoteDescription(rtc::Description(std::string(sdp, static_cast<size_t>(sdp_len)), "answer"));
        return 0;
    });
}

int ep_peer_failed(int peer) {
    return guarded([&] {
        auto p = get(peer_handles, peer);
        if (!p) {
            return EP_ERROR;
        }
        std::lock_guard<std::mutex> lock(p->mutex);
        return p->failed ? 1 : 0;
    });
}

void ep_peer_close(int peer) {
    guarded([&] {
        // The handles of channels already given out stay until ep_channel_close: what arrived can still be read.
        if (auto p = take(peer_handles, peer)) {
            shut_down(p);
        }
        return 0;
    });
}

int ep_handles(void) {
    std::lock_guard<std::mutex> lock(registry_mutex);
    return static_cast<int>(peer_handles.size() + channel_handles.size());
}

int ep_channel_new(int peer, const char* label, int label_len, int lifetime_ms) {
    return guarded([&] {
        auto p = get(peer_handles, peer);
        if (!p || label == nullptr || label_len <= 0 || label_len > EP_MAX_LABEL || lifetime_ms < 0) {
            return EP_ERROR;
        }
        {
            std::lock_guard<std::mutex> lock(p->mutex);
            if (p->failed || p->channels.size() >= EP_MAX_CHANNELS) {
                return EP_ERROR;
            }
        }
        rtc::DataChannelInit init;
        if (lifetime_ms > 0) {
            init.reliability.unordered = true;
            init.reliability.maxPacketLifeTime = std::chrono::milliseconds(lifetime_ms);
        }
        auto channel = adopt(p, p->pc->createDataChannel(std::string(label, static_cast<size_t>(label_len)), init), true);
        return channel ? channel->handle : EP_ERROR;
    });
}

int ep_channel_accept(int peer, int timeout_ms) {
    return guarded([&] {
        auto p = get(peer_handles, peer);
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
        // release() takes a handle out of incoming with the channel, so this one is there.
        const int handle = p->incoming.front();
        p->incoming.pop_front();
        p->channels.at(handle)->claimed = true;
        return handle;
    });
}

int ep_channel_label(int channel, char* out, int cap) {
    return guarded([&] {
        auto c = get(channel_handles, channel);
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
        auto c = get(channel_handles, channel);
        if (!c) {
            return EP_ERROR;
        }
        std::unique_lock<std::mutex> lock(c->peer->mutex);
        if (!c->peer->changed.wait_for(lock, wait_time(timeout_ms), [&c] { return c->open || c->closed; })) {
            return EP_TIMEOUT;
        }
        return c->closed ? 0 : 1;
    });
}

int ep_send(int channel, const uint8_t* data, int len) {
    return guarded([&] {
        auto c = get(channel_handles, channel);
        if (!c || data == nullptr || len <= 0) {
            return EP_ERROR;
        }
        if (len > EP_MAX_MESSAGE || static_cast<size_t>(len) > c->dc->maxMessageSize()) {
            return EP_TOO_BIG;
        }
        {
            std::unique_lock<std::mutex> lock(c->peer->mutex);
            // Polled as well as signalled: a low-buffer signal between the test and the wait would be lost.
            while (!c->closed && c->dc->bufferedAmount() > kBufferedHigh) {
                c->peer->changed.wait_for(lock, std::chrono::milliseconds(20));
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
        auto c = get(channel_handles, channel);
        if (!c || out == nullptr || cap <= 0) {
            return EP_ERROR;
        }
        std::unique_lock<std::mutex> lock(c->peer->mutex);
        if (!c->peer->changed.wait_for(lock, wait_time(timeout_ms), [&c] { return !c->queue.empty() || c->closed; })) {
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
        const size_t cost = front.size() + kMessageCost;
        std::memcpy(out, front.data(), front.size());
        c->cost -= cost;
        c->peer->cost -= cost;
        c->queue.pop_front();
        return size;
    });
}

void ep_channel_close(int channel) {
    guarded([&] {
        // Held past the lock: the library's object must not be destroyed under it.
        if (auto c = get(channel_handles, channel)) {
            {
                std::lock_guard<std::mutex> lock(c->peer->mutex);
                release(*c->peer, *c);
            }
            c->peer->changed.notify_all();
            c->dc->close();
        }
        return 0;
    });
}

} // extern "C"
