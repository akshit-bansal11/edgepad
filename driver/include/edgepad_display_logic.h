// The checks on input, the countdown and the monitor's description. MIT, as the repository.
// No Windows or WDK types, so that the console test runs them. Not thread safe: the driver holds one lock around it.
#pragma once

#include <array>
#include <cstddef>
#include <cstdint>

namespace edgepad
{
constexpr uint64_t WatchdogMs = 3000;

constexpr bool IsValidMode(uint32_t width, uint32_t height, uint32_t refresh)
{
    return width >= 640 && width <= 3840 && width % 2 == 0 && height >= 360 && height <= 2400 && height % 2 == 0 &&
           refresh >= 30 && refresh <= 120;
}

// Who added the monitor and when it last pinged. No owner means no monitor.
class Lease
{
public:
    bool Held() const { return m_owner != nullptr; }
    bool OwnedBy(const void* owner) const { return owner != nullptr && owner == m_owner; }

    bool Take(const void* owner, uint64_t now)
    {
        if (Held() || owner == nullptr)
        {
            return false;
        }
        m_owner = owner;
        m_last = now;
        return true;
    }

    // A ping that comes after the time ran out does not bring the lease back.
    bool Ping(const void* owner, uint64_t now)
    {
        if (!OwnedBy(owner) || Expired(now))
        {
            return false;
        }
        m_last = now;
        return true;
    }

    bool Expired(uint64_t now) const { return Held() && now - m_last >= WatchdogMs; }

    void Drop() { m_owner = nullptr; }

private:
    const void* m_owner = nullptr;
    uint64_t m_last = 0;
};

// EDID 1.4, the same every time, so that Windows remembers where the user placed the monitor. "EPD" is not a
// registered vendor id. The mode Windows offers comes from the driver, not from the timing written here.
constexpr std::array<uint8_t, 128> MakeEdid()
{
    std::array<uint8_t, 128> edid = {
        0x00, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0x00, // header
        0x16, 0x04, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, // vendor, product, serial
        0x00, 0x24, 0x01, 0x04,                         // 2026, EDID 1.4
        0xA5, 0x3C, 0x22, 0x78, 0x06,                   // digital, 60 x 34 cm, gamma 2.2, sRGB
        0xEE, 0x91, 0xA3, 0x54, 0x4C, 0x99, 0x26, 0x0F, 0x50, 0x54, // sRGB colours
        0x00, 0x00, 0x00,
        0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01, 0x01,
        // 1920 x 1080 at 60
        0x02, 0x3A, 0x80, 0x18, 0x71, 0x38, 0x2D, 0x40, 0x58, 0x2C, 0x45, 0x00, 0x56, 0x50, 0x21, 0x00, 0x00, 0x1E,
        // name
        0x00, 0x00, 0x00, 0xFC, 0x00, 'E', 'd', 'g', 'e', 'p', 'a', 'd', 0x0A, ' ', ' ', ' ', ' ', ' ',
        // range: 30 to 120 Hz, 30 to 255 kHz, 600 MHz
        0x00, 0x00, 0x00, 0xFD, 0x00, 0x1E, 0x78, 0x1E, 0xFF, 0x3C, 0x00, 0x0A, ' ', ' ', ' ', ' ', ' ', ' ',
        // unused
        0x00, 0x00, 0x00, 0x10};
    uint32_t sum = 0;
    for (size_t i = 0; i < 127; i++)
    {
        sum += edid[i];
    }
    edid[127] = static_cast<uint8_t>(0x100 - (sum & 0xFF));
    return edid;
}
} // namespace edgepad
