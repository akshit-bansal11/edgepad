// JNI bridge from android/.../link/net/Rtc.kt to the C shim in edgepad_rtc.h.
// Never uses Modified UTF-8 or pins JVM arrays across blocking calls, and lets no C++ exception cross into ART.
#include "edgepad_rtc.h"

#include <jni.h>

#include <algorithm>
#include <cstdint>
#include <string>
#include <vector>

namespace {

constexpr int kMaxStunUrl = 255;

template <typename F> int guarded(F body) noexcept {
    try {
        return body();
    } catch (...) {
        return EP_ERROR;
    }
}

void clear_exception(JNIEnv* env) noexcept {
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
    }
}

// Encodes a Java string as standard UTF-8 (GetStringUTFChars uses Modified UTF-8) and rejects embedded NULs.
bool copy_utf8(JNIEnv* env, jstring text, std::string& out, int max_bytes) {
    if (text == nullptr || max_bytes < 0) {
        return false;
    }
    const jsize length = env->GetStringLength(text);
    if (length < 0 || length > max_bytes) {
        return false;
    }
    out.clear();
    if (length == 0) {
        return true;
    }
    std::vector<jchar> chars(static_cast<size_t>(length));
    env->GetStringRegion(text, 0, length, chars.data());
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return false;
    }
    out.reserve(static_cast<size_t>(length));
    for (jsize i = 0; i < length; ++i) {
        const uint32_t code = chars[static_cast<size_t>(i)];
        if (code == 0) {
            return false;
        }
        if (code < 0x80) {
            out.push_back(static_cast<char>(code));
        } else if (code < 0x800) {
            out.push_back(static_cast<char>(0xC0 | (code >> 6)));
            out.push_back(static_cast<char>(0x80 | (code & 0x3F)));
        } else if (code >= 0xD800 && code <= 0xDBFF) {
            if (i + 1 >= length) {
                return false;
            }
            const uint32_t low = chars[static_cast<size_t>(++i)];
            if (low < 0xDC00 || low > 0xDFFF) {
                return false;
            }
            const uint32_t full = 0x10000 + (((code - 0xD800) << 10) | (low - 0xDC00));
            out.push_back(static_cast<char>(0xF0 | (full >> 18)));
            out.push_back(static_cast<char>(0x80 | ((full >> 12) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | ((full >> 6) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | (full & 0x3F)));
        } else if (code >= 0xDC00 && code <= 0xDFFF) {
            return false;
        } else {
            out.push_back(static_cast<char>(0xE0 | (code >> 12)));
            out.push_back(static_cast<char>(0x80 | ((code >> 6) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | (code & 0x3F)));
        }
        if (out.size() > static_cast<size_t>(max_bytes)) {
            return false;
        }
    }
    return true;
}

bool range_ok(jint array_len, jint offset, jint length) noexcept {
    return offset >= 0 && length >= 0 && offset <= array_len && length <= array_len - offset;
}

int write_back(JNIEnv* env, jbyteArray target, jint offset, const uint8_t* data, int length) {
    if (length <= 0) {
        return length;
    }
    env->SetByteArrayRegion(target, offset, length, reinterpret_cast<const jbyte*>(data));
    if (env->ExceptionCheck()) {
        clear_exception(env);
        return EP_ERROR;
    }
    return length;
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_peerNew(JNIEnv* env, jobject, jstring stun_url) {
    return guarded([&] {
        std::string url;
        if (!copy_utf8(env, stun_url, url, kMaxStunUrl)) {
            return EP_ERROR;
        }
        return ep_peer_new(url.data(), static_cast<int>(url.size()));
    });
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_peerOffer(
    JNIEnv* env,
    jobject,
    jint peer,
    jbyteArray sdp,
    jint timeout_ms) {
    return guarded([&] {
        if (sdp == nullptr) {
            return EP_ERROR;
        }
        const jint cap = std::min<jint>(env->GetArrayLength(sdp), EP_MAX_SDP);
        if (cap <= 0) {
            return EP_ERROR;
        }
        std::vector<char> buf(static_cast<size_t>(cap));
        const int length = ep_peer_offer(peer, buf.data(), cap, timeout_ms);
        return write_back(env, sdp, 0, reinterpret_cast<const uint8_t*>(buf.data()), length);
    });
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_peerAnswer(
    JNIEnv* env,
    jobject,
    jint peer,
    jstring offer,
    jbyteArray sdp,
    jint timeout_ms) {
    return guarded([&] {
        std::string offer_utf8;
        if (sdp == nullptr || !copy_utf8(env, offer, offer_utf8, EP_MAX_SDP)) {
            return EP_ERROR;
        }
        const jint cap = std::min<jint>(env->GetArrayLength(sdp), EP_MAX_SDP);
        if (cap <= 0) {
            return EP_ERROR;
        }
        std::vector<char> buf(static_cast<size_t>(cap));
        const int length = ep_peer_answer(
            peer,
            offer_utf8.data(),
            static_cast<int>(offer_utf8.size()),
            buf.data(),
            cap,
            timeout_ms);
        return write_back(env, sdp, 0, reinterpret_cast<const uint8_t*>(buf.data()), length);
    });
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_peerAcceptAnswer(
    JNIEnv* env,
    jobject,
    jint peer,
    jstring sdp) {
    return guarded([&] {
        std::string sdp_utf8;
        if (!copy_utf8(env, sdp, sdp_utf8, EP_MAX_SDP)) {
            return EP_ERROR;
        }
        return ep_peer_accept_answer(peer, sdp_utf8.data(), static_cast<int>(sdp_utf8.size()));
    });
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_peerFailed(JNIEnv*, jobject, jint peer) {
    return ep_peer_failed(peer);
}

JNIEXPORT void JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_peerClose(JNIEnv*, jobject, jint peer) {
    ep_peer_close(peer);
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_handles(JNIEnv*, jobject) {
    return ep_handles();
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_channelNew(
    JNIEnv* env,
    jobject,
    jint peer,
    jstring label,
    jint lifetime_ms) {
    return guarded([&] {
        std::string name;
        if (!copy_utf8(env, label, name, EP_MAX_LABEL) || name.empty()) {
            return EP_ERROR;
        }
        return ep_channel_new(peer, name.data(), static_cast<int>(name.size()), lifetime_ms);
    });
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_channelAccept(
    JNIEnv*,
    jobject,
    jint peer,
    jint timeout_ms) {
    return ep_channel_accept(peer, timeout_ms);
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_channelLabel(
    JNIEnv* env,
    jobject,
    jint channel,
    jbyteArray out) {
    return guarded([&] {
        if (out == nullptr) {
            return EP_ERROR;
        }
        const jint cap = std::min<jint>(env->GetArrayLength(out), EP_MAX_LABEL);
        if (cap <= 0) {
            return EP_ERROR;
        }
        std::vector<char> buf(static_cast<size_t>(cap));
        const int length = ep_channel_label(channel, buf.data(), cap);
        return write_back(env, out, 0, reinterpret_cast<const uint8_t*>(buf.data()), length);
    });
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_channelWaitOpen(
    JNIEnv*,
    jobject,
    jint channel,
    jint timeout_ms) {
    return ep_channel_wait_open(channel, timeout_ms);
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_send(
    JNIEnv* env,
    jobject,
    jint channel,
    jbyteArray data,
    jint offset,
    jint length) {
    return guarded([&] {
        if (data == nullptr || length <= 0 || !range_ok(env->GetArrayLength(data), offset, length)) {
            return EP_ERROR;
        }
        if (length > EP_MAX_MESSAGE) {
            return EP_TOO_BIG;
        }
        // Copy out before ep_send so no JVM array stays pinned while waiting on bufferedAmount.
        std::vector<uint8_t> buf(static_cast<size_t>(length));
        env->GetByteArrayRegion(data, offset, length, reinterpret_cast<jbyte*>(buf.data()));
        if (env->ExceptionCheck()) {
            clear_exception(env);
            return EP_ERROR;
        }
        return ep_send(channel, buf.data(), length);
    });
}

JNIEXPORT jint JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_recv(
    JNIEnv* env,
    jobject,
    jint channel,
    jbyteArray out,
    jint offset,
    jint capacity,
    jint timeout_ms) {
    return guarded([&] {
        if (out == nullptr || capacity <= 0 || !range_ok(env->GetArrayLength(out), offset, capacity)) {
            return EP_ERROR;
        }
        const jint cap = std::min<jint>(capacity, EP_MAX_MESSAGE);
        std::vector<uint8_t> buf(static_cast<size_t>(cap));
        const int length = ep_recv(channel, buf.data(), cap, timeout_ms);
        return write_back(env, out, offset, buf.data(), length);
    });
}

JNIEXPORT void JNICALL Java_me_akshitbansal_edgepad_link_net_Rtc_channelClose(JNIEnv*, jobject, jint channel) {
    ep_channel_close(channel);
}

} // extern "C"
