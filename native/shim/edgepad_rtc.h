// The direct connection for both apps: a small C face over libdatachannel. STUN only, never TURN; no media, no
// logging. Handles are positive ints; no pointer to anything of the library crosses. Every buffer comes with its
// length, and no function writes past it. No exception leaves: a function that fails returns a code below.
#ifndef EDGEPAD_RTC_H
#define EDGEPAD_RTC_H

#include <stdint.h>

#if defined(_WIN32)
#if defined(EDGEPAD_RTC_BUILD)
#define EP_API __declspec(dllexport)
#else
#define EP_API __declspec(dllimport)
#endif
#else
#define EP_API __attribute__((visibility("default")))
#endif

#define EP_TIMEOUT (-1)
#define EP_ERROR (-2)   // unknown handle, bad argument, closed, or the library failed
#define EP_TOO_BIG (-3) // longer than the limit, or than the buffer given

#define EP_MAX_MESSAGE 65536
#define EP_MAX_SDP 4096
#define EP_MAX_LABEL 32
#define EP_MAX_CHANNELS 16
// What may wait unread, each message counted with 64 bytes of overhead: on one channel, and on a peer's channels
// together. Going over either, or over EP_MAX_CHANNELS, or a text or empty message, closes the peer.
#define EP_MAX_QUEUE (8 * 1024 * 1024)
#define EP_MAX_PEER_QUEUE (16 * 1024 * 1024)

#ifdef __cplusplus
extern "C" {
#endif

// stun_url: "stun:host:port", or empty for host candidates only. Anything else is refused.
EP_API int ep_peer_new(const char* stun_url, int stun_len);
// Open the first channel before offering. Both wait for ICE gathering and return the SDP's length.
EP_API int ep_peer_offer(int peer, char* sdp, int cap, int timeout_ms);
EP_API int ep_peer_answer(int peer, const char* offer, int offer_len, char* sdp, int cap, int timeout_ms);
// Returns 0.
EP_API int ep_peer_accept_answer(int peer, const char* sdp, int sdp_len);
// 1 when the connection failed or ended, 0 while it may still work.
EP_API int ep_peer_failed(int peer);
EP_API void ep_peer_close(int peer);
// Peer and channel handles not yet freed. A channel counts against EP_MAX_CHANNELS until its handle is freed: by
// ep_channel_close, or by itself when it ends before ep_channel_accept gave it out.
EP_API int ep_handles(void);

// lifetime_ms 0: reliable and ordered. Above 0: unordered, dropped after that long.
EP_API int ep_channel_new(int peer, const char* label, int label_len, int lifetime_ms);
// The next channel the other side opened; EP_TIMEOUT, or 0 when the peer is gone.
EP_API int ep_channel_accept(int peer, int timeout_ms);
// The label's length; it is not zero terminated.
EP_API int ep_channel_label(int channel, char* out, int cap);
// 1 open, 0 closed, EP_TIMEOUT.
EP_API int ep_channel_wait_open(int channel, int timeout_ms);
// One message of 1 to EP_MAX_MESSAGE bytes; waits while over 1 MiB is still unsent. Returns len.
EP_API int ep_send(int channel, const uint8_t* data, int len);
// One whole message: its length, 0 when closed and empty, EP_TIMEOUT, or EP_TOO_BIG (the message stays).
EP_API int ep_recv(int channel, uint8_t* out, int cap, int timeout_ms);
EP_API void ep_channel_close(int channel);

#ifdef __cplusplus
}
#endif

#endif
