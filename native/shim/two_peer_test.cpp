// Two peers in one process over host candidates: no server of any kind. CI runs it on Windows and on an Android
// emulator. Exit 0 when every check holds; each failed one prints its line.
#include "edgepad_rtc.h"

#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <thread>
#include <vector>

#define CHECK(condition)                                                                                           \
    do {                                                                                                           \
        if (!(condition)) {                                                                                        \
            std::printf("FAILED line %d: %s\n", __LINE__, #condition);                                             \
            std::fflush(stdout);                                                                                   \
            std::_Exit(1);                                                                                         \
        }                                                                                                          \
    } while (0)

namespace {

constexpr int kWait = 20000;

struct Pair {
    int a = 0; // offers, as the phone does
    int b = 0;
    std::string offer;
    std::string answer;
};

Pair exchange(const std::vector<std::string>& labels, std::vector<int>& made) {
    Pair pair;
    pair.a = ep_peer_new("", 0);
    pair.b = ep_peer_new("", 0);
    CHECK(pair.a > 0 && pair.b > 0);
    for (const auto& label : labels) {
        made.push_back(ep_channel_new(pair.a, label.data(), static_cast<int>(label.size()), 0));
        CHECK(made.back() > 0);
    }
    char sdp[EP_MAX_SDP];
    int length = ep_peer_offer(pair.a, sdp, EP_MAX_SDP, kWait);
    CHECK(length > 0);
    pair.offer.assign(sdp, static_cast<size_t>(length));
    length = ep_peer_answer(pair.b, pair.offer.data(), static_cast<int>(pair.offer.size()), sdp, EP_MAX_SDP, kWait);
    CHECK(length > 0);
    pair.answer.assign(sdp, static_cast<size_t>(length));
    return pair;
}

int accept_answer(const Pair& pair, const std::string& answer) {
    return ep_peer_accept_answer(pair.a, answer.data(), static_cast<int>(answer.size()));
}

void connect_send_and_drop() {
    const std::vector<std::string> labels = {"main", "bulk", "media"};
    std::vector<int> mine;
    const Pair pair = exchange(labels, mine);
    CHECK(accept_answer(pair, pair.answer) == 0);

    // The channels may arrive in any order.
    std::vector<int> theirs(labels.size(), 0);
    for (size_t i = 0; i < labels.size(); i++) {
        const int channel = ep_channel_accept(pair.b, kWait);
        CHECK(channel > 0);
        char name[EP_MAX_LABEL];
        const int length = ep_channel_label(channel, name, EP_MAX_LABEL);
        CHECK(length > 0);
        const std::string label(name, static_cast<size_t>(length));
        for (size_t j = 0; j < labels.size(); j++) {
            if (labels[j] == label) {
                theirs[j] = channel;
            }
        }
    }

    std::vector<uint8_t> in(EP_MAX_MESSAGE);
    for (size_t i = 0; i < labels.size(); i++) {
        CHECK(theirs[i] > 0);
        CHECK(ep_channel_wait_open(mine[i], kWait) == 1);
        CHECK(ep_channel_wait_open(theirs[i], kWait) == 1);
        const uint8_t out[3] = {1, 2, static_cast<uint8_t>(i)};
        CHECK(ep_send(mine[i], out, 3) == 3);
        CHECK(ep_recv(theirs[i], in.data(), EP_MAX_MESSAGE, kWait) == 3 && std::memcmp(in.data(), out, 3) == 0);
        CHECK(ep_send(theirs[i], out, 3) == 3);
        CHECK(ep_recv(mine[i], in.data(), EP_MAX_MESSAGE, kWait) == 3 && std::memcmp(in.data(), out, 3) == 0);
    }

    // Oversize: over the limit is not sent, and over the buffer is not cut short.
    std::vector<uint8_t> big(EP_MAX_MESSAGE + 1, 7);
    CHECK(ep_send(mine[0], big.data(), EP_MAX_MESSAGE + 1) == EP_TOO_BIG);
    CHECK(ep_send(mine[0], big.data(), EP_MAX_MESSAGE) == EP_MAX_MESSAGE);
    CHECK(ep_recv(theirs[0], in.data(), 100, kWait) == EP_TOO_BIG);
    CHECK(ep_recv(theirs[0], in.data(), EP_MAX_MESSAGE, kWait) == EP_MAX_MESSAGE);
    CHECK(ep_recv(theirs[0], in.data(), EP_MAX_MESSAGE, 10) == EP_TIMEOUT);

    // 6 MiB one way: past the send buffer's limit, and under the receive queue's, however slowly the reader runs.
    constexpr int kMessages = 100;
    std::thread sender([&] {
        for (int i = 0; i < kMessages; i++) {
            big[0] = static_cast<uint8_t>(i);
            CHECK(ep_send(mine[1], big.data(), EP_MAX_MESSAGE) == EP_MAX_MESSAGE);
        }
    });
    for (int i = 0; i < kMessages; i++) {
        CHECK(ep_recv(theirs[1], in.data(), EP_MAX_MESSAGE, kWait) == EP_MAX_MESSAGE);
        CHECK(in[0] == static_cast<uint8_t>(i));
    }
    sender.join();

    // The other side goes away: a waiting read ends, and so does a waiting accept.
    ep_peer_close(pair.a);
    CHECK(ep_recv(theirs[2], in.data(), EP_MAX_MESSAGE, 60000) == 0);
    CHECK(ep_channel_accept(pair.b, 60000) == 0);
    CHECK(ep_peer_failed(pair.b) == 1);
    CHECK(ep_send(theirs[2], in.data(), 1) == EP_ERROR);
    ep_peer_close(pair.b);
    for (size_t i = 0; i < labels.size(); i++) {
        ep_channel_close(mine[i]);
        ep_channel_close(theirs[i]);
    }
}

// Waits for a state the other peer reaches on the library's threads.
template <typename F> bool within_30s(F reached) {
    const auto until = std::chrono::steady_clock::now() + std::chrono::seconds(30);
    while (!reached()) {
        if (std::chrono::steady_clock::now() > until) {
            return false;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(1));
    }
    return true;
}

bool handles_reach(int count) {
    return within_30s([count] { return ep_handles() == count; });
}

// A connected pair with its channels open on both sides.
Pair connected(int lanes, std::vector<int>& mine, std::vector<int>& theirs) {
    const Pair pair = exchange(std::vector<std::string>(static_cast<size_t>(lanes), "main"), mine);
    CHECK(accept_answer(pair, pair.answer) == 0);
    for (int i = 0; i < lanes; i++) {
        theirs.push_back(ep_channel_accept(pair.b, kWait));
        CHECK(theirs.back() > 0);
    }
    for (const int channel : mine) {
        CHECK(ep_channel_wait_open(channel, kWait) == 1);
    }
    return pair;
}

void drop(const Pair& pair, const std::vector<int>& mine, const std::vector<int>& theirs) {
    for (const int channel : mine) {
        ep_channel_close(channel);
    }
    for (const int channel : theirs) {
        ep_channel_close(channel);
    }
    ep_peer_close(pair.a);
    ep_peer_close(pair.b);
}

// Open and close, over and over: each handle comes back, whether or not the channel was ever accepted.
void channels_are_freed() {
    std::vector<int> mine;
    std::vector<int> theirs;
    const Pair pair = connected(1, mine, theirs);
    const int start = ep_handles();

    for (int i = 0; i < 1000; i++) {
        const int channel = ep_channel_new(pair.a, "x", 1, 0);
        CHECK(channel > 0);
        CHECK(ep_channel_wait_open(channel, kWait) == 1);
        CHECK(handles_reach(start + 2));
        ep_channel_close(channel);
        // The other side's handle is freed by the close alone.
        CHECK(handles_reach(start));
    }
    CHECK(ep_channel_accept(pair.b, 0) == EP_TIMEOUT);

    for (int i = 0; i < 1000; i++) {
        const int channel = ep_channel_new(pair.a, "x", 1, 0);
        CHECK(channel > 0);
        const int other = ep_channel_accept(pair.b, kWait);
        CHECK(other > 0);
        CHECK(ep_channel_wait_open(channel, kWait) == 1);
        ep_channel_close(channel);
        ep_channel_close(other);
        CHECK(handles_reach(start));
    }

    const int channel = ep_channel_new(pair.a, "x", 1, 0);
    const int other = ep_channel_accept(pair.b, kWait);
    CHECK(channel > 0 && other > 0);
    CHECK(ep_channel_wait_open(channel, kWait) == 1);
    uint8_t byte = 5;
    CHECK(ep_send(channel, &byte, 1) == 1);
    byte = 0;
    CHECK(ep_recv(other, &byte, 1, kWait) == 1 && byte == 5);
    CHECK(ep_peer_failed(pair.b) == 0);
    mine.push_back(channel);
    theirs.push_back(other);
    drop(pair, mine, theirs);
}

// An accepted channel the caller has not freed still counts, closed or not; one more than the limit ends the peer.
void held_channels_count_until_freed() {
    std::vector<int> mine;
    std::vector<int> theirs;
    const Pair pair = connected(EP_MAX_CHANNELS, mine, theirs);
    for (const int channel : mine) {
        ep_channel_close(channel);
    }
    for (const int channel : theirs) {
        CHECK(ep_channel_wait_open(channel, 0) >= 0);
        CHECK(within_30s([channel] { return ep_channel_wait_open(channel, 0) == 0; }));
    }
    CHECK(ep_peer_failed(pair.b) == 0);

    const int one_more = ep_channel_new(pair.a, "x", 1, 0);
    CHECK(one_more > 0);
    CHECK(within_30s([&pair] { return ep_peer_failed(pair.b) == 1; }));
    mine.push_back(one_more);
    drop(pair, mine, theirs);
}

void a_full_queue_closes_the_peer(int lanes, int messages) {
    std::vector<int> mine;
    std::vector<int> theirs;
    const Pair pair = connected(lanes, mine, theirs);
    std::vector<uint8_t> data(EP_MAX_MESSAGE, 3);
    // Nobody reads. A send fails once the other side's close arrives, which is as expected.
    for (int i = 0; i < messages; i++) {
        for (const int channel : mine) {
            ep_send(channel, data.data(), EP_MAX_MESSAGE);
        }
    }
    CHECK(within_30s([&pair] { return ep_peer_failed(pair.b) == 1; }));
    // What was kept before that is still there, then the channel ends.
    int got = 0;
    do {
        got = ep_recv(theirs[0], data.data(), EP_MAX_MESSAGE, kWait);
    } while (got > 0);
    CHECK(got == 0);
    drop(pair, mine, theirs);
}

// The certificate's fingerprint travels in the SDP, which the apps seal: a different one must end the connection.
void wrong_fingerprint_is_refused() {
    std::vector<int> mine;
    const Pair pair = exchange({"main"}, mine);
    std::string changed = pair.answer;
    const size_t at = changed.find("a=fingerprint:sha-256 ");
    CHECK(at != std::string::npos);
    char& digit = changed[at + std::strlen("a=fingerprint:sha-256 ")];
    digit = digit == 'A' ? 'B' : 'A';
    CHECK(accept_answer(pair, changed) == 0);

    CHECK(ep_channel_wait_open(mine[0], 60000) == 0);
    CHECK(ep_peer_failed(pair.a) == 1);
    ep_channel_close(mine[0]);
    ep_peer_close(pair.a);
    ep_peer_close(pair.b);
}

void what_is_not_valid_is_refused() {
    const char turn[] = "turn:user:pass@example.com:3478";
    CHECK(ep_peer_new(turn, static_cast<int>(std::strlen(turn))) == EP_ERROR);
    uint8_t byte = 0;
    CHECK(ep_send(12345, &byte, 1) == EP_ERROR);
    CHECK(ep_recv(12345, &byte, 1, 0) == EP_ERROR);
    CHECK(ep_channel_accept(12345, 0) == EP_ERROR);
    const int peer = ep_peer_new("", 0);
    CHECK(peer > 0);
    const std::string long_sdp(EP_MAX_SDP + 1, 'a');
    CHECK(ep_peer_accept_answer(peer, long_sdp.data(), static_cast<int>(long_sdp.size())) == EP_ERROR);
    CHECK(ep_peer_accept_answer(peer, "nonsense", 8) == EP_ERROR);
    const std::string long_label(EP_MAX_LABEL + 1, 'a');
    CHECK(ep_channel_new(peer, long_label.data(), static_cast<int>(long_label.size()), 0) == EP_ERROR);
    std::vector<int> full;
    for (int i = 0; i < EP_MAX_CHANNELS; i++) {
        full.push_back(ep_channel_new(peer, "x", 1, 0));
        CHECK(full.back() > 0);
    }
    CHECK(ep_channel_new(peer, "x", 1, 0) == EP_ERROR);
    ep_peer_close(peer);
    for (const int channel : full) {
        ep_channel_close(channel);
    }
}

} // namespace

int main() {
    what_is_not_valid_is_refused();
    connect_send_and_drop();
    wrong_fingerprint_is_refused();
    channels_are_freed();
    held_channels_count_until_freed();
    a_full_queue_closes_the_peer(1, 140); // 9 MiB on one channel
    a_full_queue_closes_the_peer(3, 100); // under 8 MiB on each, over 16 together
    // Nothing of any test is left.
    CHECK(ep_handles() == 0);
    std::puts("two_peer_test: passed");
    return 0;
}
