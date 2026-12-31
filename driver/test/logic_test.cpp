// Console test of edgepad_display_logic.h. Exits with the number of failed checks.
#include <cstdio>

#include "../include/edgepad_display_logic.h"

static int failed = 0;
#define CHECK(x)                                             \
    do                                                       \
    {                                                        \
        if (!(x))                                            \
        {                                                    \
            std::printf("FAIL line %d: %s\n", __LINE__, #x); \
            failed++;                                        \
        }                                                    \
    } while (false)

int main()
{
    using namespace edgepad;

    CHECK(IsValidMode(640, 360, 30));
    CHECK(IsValidMode(3840, 2400, 120));
    CHECK(!IsValidMode(638, 360, 60));
    CHECK(!IsValidMode(3842, 2160, 60));
    CHECK(!IsValidMode(641, 360, 60));
    CHECK(!IsValidMode(640, 358, 60));
    CHECK(!IsValidMode(640, 2402, 60));
    CHECK(!IsValidMode(640, 361, 60));
    CHECK(!IsValidMode(1920, 1080, 29));
    CHECK(!IsValidMode(1920, 1080, 121));
    CHECK(!IsValidMode(0, 0, 0));
    CHECK(!IsValidMode(0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF));

    int a = 0;
    int b = 0;
    Lease lease;
    CHECK(!lease.Held() && !lease.Expired(100000));
    CHECK(!lease.Take(nullptr, 0));
    CHECK(lease.Take(&a, 1000));
    CHECK(!lease.Take(&a, 1000));
    CHECK(!lease.Take(&b, 1000));
    CHECK(!lease.OwnedBy(&b) && !lease.OwnedBy(nullptr));
    CHECK(!lease.Ping(&b, 1500));
    CHECK(!lease.Expired(3999));
    CHECK(lease.Expired(4000));
    CHECK(lease.Ping(&a, 3999));
    CHECK(!lease.Expired(6998));
    CHECK(lease.Expired(6999));
    CHECK(!lease.Ping(&a, 6999));
    lease.Drop();
    CHECK(!lease.Held() && !lease.Ping(&a, 7000));
    CHECK(lease.Take(&b, 7000));

    const auto edid = MakeEdid();
    unsigned sum = 0;
    for (auto byte : edid)
    {
        sum += byte;
    }
    CHECK(sum % 256 == 0);

    std::printf("%d failed\n", failed);
    return failed;
}
