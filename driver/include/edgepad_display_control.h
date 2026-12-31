// The control contract of the Edgepad display driver, shared by the driver and its clients. MIT, as the repository.
// Include <windows.h> (and <winioctl.h>) first; <initguid.h> in the one file that needs the GUID's storage.
#pragma once

// {0DC40A2D-8BFD-47BC-A95C-85ADE96D6C3D}
DEFINE_GUID(GUID_DEVINTERFACE_EDGEPAD_DISPLAY, 0x0dc40a2d, 0x8bfd, 0x47bc, 0xa9, 0x5c, 0x85, 0xad, 0xe9, 0x6d, 0x6c, 0x3d);

constexpr UINT32 EDGEPAD_DISPLAY_VERSION = 1;

// Every code asks for read and write access: a handle opened with less is refused by Windows itself.
#define EDGEPAD_DISPLAY_IOCTL(n) CTL_CODE(FILE_DEVICE_UNKNOWN, 0x800 + (n), METHOD_BUFFERED, FILE_READ_DATA | FILE_WRITE_DATA)
#define IOCTL_EDGEPAD_DISPLAY_GET_VERSION EDGEPAD_DISPLAY_IOCTL(0) // out: UINT32
#define IOCTL_EDGEPAD_DISPLAY_ADD EDGEPAD_DISPLAY_IOCTL(1)         // in: EdgepadDisplayMode, out: EdgepadDisplayAdded
#define IOCTL_EDGEPAD_DISPLAY_REMOVE EDGEPAD_DISPLAY_IOCTL(2)      // the handle that added it, only
#define IOCTL_EDGEPAD_DISPLAY_PING EDGEPAD_DISPLAY_IOCTL(3)        // the handle that added it, only

struct EdgepadDisplayMode
{
    UINT32 Width;
    UINT32 Height;
    UINT32 Refresh;
};

struct EdgepadDisplayAdded
{
    LUID AdapterLuid;
    UINT32 TargetId;
};
