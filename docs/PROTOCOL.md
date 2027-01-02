# Wire protocol

Version 7. The laptop apps (Windows, Mac and Linux) and the phone app refuse any other version at the handshake, so a version 7 phone and a version 6 laptop, or the other way round, do not connect until both are updated.

The transport is a byte stream: RFCOMM, or the encrypted network link described below. A frame is one type byte followed by a payload whose length is fixed by the type, except TEXT, FILE_BEGIN, FILE_CHUNK, BLOB_BEGIN, BLOB_CHUNK, XFER_BEGIN and XFER_CHUNK, whose second header byte gives the length of what follows. All multi-byte integers are little-endian. An unknown type byte, a wrong length, a bad magic or a flag byte other than 0 or 1 is a protocol error and closes the connection. A well-formed frame naming an action or control this side does not know is dropped and counted, never treated as an error, so a newer app can talk to an older one until the version check says otherwise.

`protocol/frames.txt` is the authoritative fixture: every line is a frame's fields and its exact bytes, and both test suites encode and decode every line.

## Frames

| Type | Name | Payload | Direction | Meaning |
| --- | --- | --- | --- | --- |
| `0x01` | HELLO | magic `EDGP`, version u8 | phone to laptop | opens a session |
| `0x02` | HELLO_ACK | version u8 | laptop to phone | accepts it; on a version mismatch the laptop sends its own version, then closes |
| `0x10` | MOVE | dx i16, dy i16 | phone to laptop | move the pointer, in laptop pixels before Windows' acceleration |
| `0x11` | BUTTON | button u8, down u8 | phone to laptop | 0 left, 1 right, 2 middle; down is 1 or 0 |
| `0x12` | SCROLL | dx i16, dy i16 | phone to laptop | wheel units; 120 is one notch; positive dy is wheel forward |
| `0x13` | ZOOM | delta i16 | phone to laptop | Ctrl+wheel units |
| `0x20` | ACTION | id u8 | phone to laptop | run an action from the table below |
| `0x21` | SET | control u8, value u8 | phone to laptop | set a control to 0-100; the laptop drops anything above 100 |
| `0x30` | PING | t i64 | phone to laptop | the phone's clock, in nanoseconds |
| `0x31` | PONG | t i64 | laptop to phone | the same value echoed, for the round-trip readout |
| `0x40` | STATE | control u8, value u8, flags u8 | laptop to phone | a control's current value; flags bit 0 is muted for audio controls and playing for media position |
| `0x41` | TEXT | kind u8, length u8, UTF-8 bytes | both ways | up to 255 bytes, never split inside a character |
| `0x22` | KEY | code u16, down u8 | phone to laptop | press or release one key, by Windows virtual-key code |
| `0x23` | PAD_STATE | buttons u16, lt u8, rt u8, lx i16, ly i16, rx i16, ry i16 | phone to laptop | the whole gamepad at once; see below |
| `0x24` | PEN | x u16, y u16, state u8 | phone to laptop | one point of a pen stroke on the annotate or sign surface; state 0 is up, 1 down, 2 move; see [Annotate and sign](#annotate-and-sign) |
| `0x03` | PIN_REQUEST | attemptsLeft u8, lockedSeconds u16 | laptop to phone | asks for the PIN, or says the phone is locked out; only between the trust question and HELLO_ACK; see [The PIN](#the-pin) |
| `0x04` | PIN_ANSWER | six bytes, each 0 to 9 | phone to laptop | the PIN, one digit value per byte (not ASCII); only as the answer to PIN_REQUEST |
| `0x05` | BULK_HELLO | magic `EDGP`, version u8 | phone to laptop | the first frame of the second socket a phone opens for file transfers; HELLO's shape under its own type; see [The second socket](#the-second-socket) |
| `0x06` | MEDIA_HELLO | magic `EDGP`, version u8, stream u8 | phone to laptop | the first frame of a media socket; stream 1 is the laptop's screen, 2 the phone's screen, 3 the phone's camera, 4 the laptop's camera, 5 the laptop's second screen; see [Media sockets](#media-sockets) |
| `0x14` | POINT | x u16, y u16 | phone to laptop | a touch on the laptop screen the phone is viewing, 0 to 65535 across it; dropped and counted unless a screen view is live |
| `0x50` | FILE_BEGIN | fileType u8, length u8, size u32, UTF-8 name | laptop to phone | starts a capture file the phone asked for; see [Saving a capture on the phone](#saving-a-capture-on-the-phone) |
| `0x51` | FILE_CHUNK | seq u8, length u8, up to 255 bytes | laptop to phone | one piece of that file; seq is the piece's index mod 256 |
| `0x52` | FILE_END | sha256, 32 bytes | laptop to phone | the SHA-256 of the whole file |
| `0x53` | FILE_RESULT | status u8 | phone to laptop | the phone's answer to the file: 0 saved, 1 bad hash, 2 rejected, 3 write failed |
| `0x54` | BLOB_BEGIN | kind u8, length u8, size u32, UTF-8 label | both ways | starts a blob: clipboard contents, an app list or an app icon; FILE_BEGIN's shape on a lane of its own; see [Blobs](#blobs) |
| `0x55` | BLOB_CHUNK | seq u8, length u8, up to 255 bytes | both ways | one piece of that blob; seq is the piece's index mod 256 |
| `0x56` | BLOB_END | sha256, 32 bytes | both ways | the SHA-256 of the whole blob |
| `0x57` | XFER_BEGIN | id u8, length u8, size u64, UTF-8 name | both ways | starts a file transfer; the length counts the size and the name; id is 1 to 255, never 0; see [File transfer](#file-transfer) |
| `0x58` | XFER_CHUNK | id u8, length u8, offset u64, 1 to 247 bytes | both ways | one piece of that file; the offset is the file offset of its first byte, not a sequence number |
| `0x59` | XFER_END | id u8, sha256, 32 bytes | both ways | the SHA-256 of the whole file |
| `0x5A` | XFER_STATUS | id u8, status u8, offset u64 | both ways | how the transfer stands: the receiver sends READY, PROGRESS and the verdicts, the sender may send CANCELLED, and either end PAUSED and RESUME |

TEXT kinds: 0 what is playing (laptop to phone), 1 the app playing it (laptop to phone), 2 the timeline as `seconds/length` such as `84/227` (laptop to phone), 3 text to type (phone to laptop), where `\b` is backspace and `\n` is enter, 4 the display's available refresh rates as `60/120/144` (laptop to phone), 5 the laptop's macro names as `Chrome/Spotify/Notes` (laptop to phone), 6 one piece of one macro's icon as `slot/chunk/chunks/base64` (laptop to phone), 7 a request for the macro icons, with an empty payload (phone to laptop), 8 whether a virtual controller can be offered, as one PAD_STATUS token (laptop to phone), 9 the optional features the laptop has, as tokens joined by `/` such as `annotate/capture`, where a feature not named is off and a token the phone does not know is ignored (laptop to phone; a second TEXT 9 replaces the first, and the laptop sends TEXT 64 before it with the tokens that do not fit (see TEXT 64)), 10 the primary display in pixels as `1920/1080` (laptop to phone), 11 how a sign-save ended, as one SIGN_STATUS token: `saved`, `empty` or `failed` (laptop to phone), 12 why a capture the phone asked for stayed on the laptop, as one CAPTURE_STATUS token: `too-large`, `not-found`, `failed` or `screen-off`, for an owner who does not let phones see the screen (laptop to phone), 13 which laptop this is, as `id/os/name` with the id 32 hex digits and the os one of `windows`, `linux` or `macos` (laptop to phone, once after HELLO_ACK), 14 an app to add as a macro, as `epoch.index` into the list the laptop last sent (phone to laptop), 15 how that add ended, as one APP_ADD_STATUS token: `added`, `full`, `duplicate`, `stale` or `failed` (laptop to phone), 16 which macro apps are running, one character per macro slot in TEXT 5 order: `-` not trackable (a URL, folder, document or an app the laptop cannot see), `0` not running, `1` running, `2` running and in front (laptop to phone, only on change and only while watched with MACROS_WATCH). A slot's state character is data, and a character this build does not know reads as untracked. TEXT 9 names `running` when the laptop can report it. 17 a stroke colour as exactly six hex digits, `RRGGBB`, either case (phone to laptop), for annotate and sign: see [Annotate and sign](#annotate-and-sign), 18 whether the laptop can take input, as `blocked` or `ok` (laptop to phone, once after TEXT 13 and again on every change). `blocked` means the operating system discards the laptop's synthetic input: a Mac without Accessibility trust, a Linux without write access to `/dev/uinput`. Windows, Mac and Linux send it. Windows sends `blocked` on the first input batch that does not get through (SendInput refuses it, or the window in front belongs to a process of a higher integrity level, where SendInput says it took input that is discarded) and `ok` after the next accepted batch at least 2 seconds later. A phone that never received it reads `ok`. A phone that does not know kind 18 drops it like any unknown kind. 19 and 20 are the batteries and the audio output, below under [Batteries and audio output](#batteries-and-audio-output). 21 the app in front as `token/name`, split on the first `/`, the token 1 to 64 characters of `A-Z a-z 0-9 . _ -` and the name cut to 40 code points; empty means nothing is known; sent only after CONTROL 11 is 1, on change, and never logged (laptop to phone). 22 how many macro slots the laptop keeps, in decimal such as `1000`; empty or never sent means the phone's own default (laptop to phone). 23 whether the laptop is recording the screen, as one CAPTURE_STATE token, `idle` or `recording`; best effort, and a laptop that cannot tell sends nothing (laptop to phone). 24 the features the laptop cannot offer right now and why, as `feature:reason` entries joined by `/`, the reason one of `unsupported`, `off`, `no-tool`, `no-permission` or `asking`; empty means none (laptop to phone). 25 retired in 5.2.0, never reuse (see [Retired ids](#retired-ids)). 26 the title line of what is playing before it is cleaned for TEXT 0, sent only when it differs from TEXT 0 (laptop to phone). TEXT 9 also names `foreground` and `notify` when the laptop has them. Kinds 27 to 37 carry the dashboard; see [Dashboard widgets and screens](#dashboard-widgets-and-screens). 39 the power countdown as one POWER_STATE token and the seconds left, `restart/60` or `shutdown/45`, or empty for none (laptop to phone); see [Power](#power). 40 the kind of the app in front as one APP_KIND token, `media`, `timeline` or `browser`, or empty for none, sent only after CONTROL 11 is 1 and never a title (laptop to phone); see [App kind](#app-kind). TEXT 9 also names `sleep`, `hibernate`, `restart`, `shutdown` and `appkind` when the laptop has them. 62 the relay as `https://host[:port]/key`, at most 200 ASCII bytes, on a network link only, empty meaning remote access is off (laptop to phone); see [Remote access](#remote-access). 63 `guest`, the first frame after HELLO_ACK to a phone admitted as a guest, or `full`, sent once to a guest when the connected phone has left or has been lost for 30 s: the guest then closes and connects again, through the whole handshake, and is the connected phone. A phone marked player 2 only is never sent `full` (laptop to phone). On a network link only, TEXT 9 also names `screen`, `pscreen` (the phone's screen) and `cam` when the laptop can do them. 64 the features that do not fit TEXT 9, in its form (laptop to phone), sent directly before every TEXT 9 and also when empty: the phone keeps it until the TEXT 9 arrives and takes both together as the features, so nothing goes off and on again. Which of the two a token is in means nothing, a token is never split, and both are forgotten on a new connection.

An icon does not fit the 255 bytes a payload holds, so TEXT 6 carries a PNG in pieces and the phone joins them: the counts are what let it tell a finished icon from a truncated one. Kinds rather than a frame type of their own, which is what keeps the protocol version where it is — an unknown kind is dropped and counted on both sides, while an unknown type closes the connection. The payload of TEXT 7 is a decimal side in pixels, and empty means 128. Icons are answered rather than pushed, so a laptop too old to know TEXT 7 drops it and the phone keeps its labels, and a phone too old to send it costs the link nothing.

The handshake has deadlines on both sides, and none of them is a change to the protocol. From version 5 a laptop whose security level asks for a PIN adds one step after the trust question, described in [The PIN](#the-pin). The laptop closes a connection that sends no HELLO within 10 seconds. When the phone that sent HELLO is not one it trusts, the laptop holds HELLO_ACK and asks its owner whether to trust it; no answer within 60 seconds is a no, and a no is the socket closing without a HELLO_ACK, exactly what a phone the laptop does not trust has always been sent. The phone gives up on HELLO_ACK after 90 seconds, longer than the laptop's question, so it hears the answer rather than abandoning it.

After HELLO_ACK the laptop sends a STATE for volume, microphone and brightness, then TEXT 0, 1 and 2 and a STATE for media position, then TEXT 4 and a STATE for the refresh rate, then TEXT 5 and TEXT 9, and thereafter every change as it happens. Media position is refreshed once a second while playing. Icons are not part of that sequence: the laptop sends TEXT 6 only in answer to TEXT 7.

Silence is also a behaviour and not a frame. The phone sends PING every 5 seconds while connected, and every 0.5 seconds while a screen shows the round trip; the laptop answers each with PONG. A laptop ends a session after 30 seconds with no frame from the phone, which releases every key, button, pad and ink stroke the phone held, and fails a send to a network phone after 30 seconds. A phone that sends no PING for 30 seconds is treated as gone; for auto-lock that silence is not yet a lost link, and the laptop waits a further 60 seconds before the countdown, and waits the full 60 seconds again after a sleep during that wait or during any countdown. A link lost or gone silent within 60 seconds of a sleep or wake gets the same 60 second wait before the countdown; a laptop that cannot see its own input during a countdown (Linux under Wayland) starts nothing for it. A laptop whose own network goes down within those 60 seconds does not hang up: the link ends by the silence rule above. The laptop screen being locked or unlocked ends the wait and the countdown. The phone closes a link as lost after 15 seconds with no frame from the laptop (any frame counts, not only PONG), and on the network also sets `TCP_USER_TIMEOUT` to 20 seconds.

## Batteries and audio output

Both are laptop to phone and need no version bump: an older phone drops and counts an unknown TEXT kind.

**TEXT 19 BATTERIES** is a snapshot of the whole list, never a delta; empty means no devices. It is `entry|entry|...`, each entry `kind:level:charging:health:temp:name`, split on `:` with a limit of 6 so a name may contain `:`. Health is percent of design capacity (0 to 100, clamped) and temp whole degrees Celsius (-50 to 150, clamped); either is `-` when the laptop cannot say, and the phone shows that as a dash, never as 0. Only a laptop has them in practice: a peripheral sends `-:-`. Windows sends health (WMI) and never temp; Linux sends UPower's `Capacity` and `Temperature`; macOS sends `AppleSmartBattery` health and temperature. Kind is a BATTERY_KIND token (`laptop`, `headphones`, `keyboard`, `mouse`, `speaker`, `other`; an unknown one reads as `other`), level is 0 to 100 (clamped) and charging is `0` or `1`. A device with no level, and a laptop with no battery, are omitted. The sender turns control characters and `|` in a name into a space, trims it and cuts it to 24 code points, never inside a surrogate pair; an empty name becomes the kind token. The laptop comes first, then peripherals in discovery order. If the joined UTF-8 exceeds 255 bytes, whole entries are dropped from the end until it fits, so the laptop entry stays and no entry is cut. It is sent after the handshake and whenever the text differs from the last one sent (a power event, or a poll), polled at most every 60 seconds, and never re-sent when identical.

**TEXT 20 OUTPUT** is `kind/name`, split on the first `/` only. Kind is an OUTPUT_KIND token (`speaker`, `headphones`, `monitor`, `other`). The name is the device's own for Bluetooth or monitor output ("AirPods Pro") and the endpoint's for built-in output ("Speakers"), sanitised as above and cut to 40 code points. Empty means no output is known. It is sent after the handshake and when the default device changes, and never re-sent when identical.

## The PIN

Version 5 lets the laptop ask for a PIN before it admits a phone. The order is: HELLO, the version check, the lock-out check, the trust question, the PIN gate, then HELLO_ACK. Trust comes first and the PIN second, and the gate sits before the laptop lets a new phone take over from the connected one, so a phone that has not proved itself can never displace the one in use.

The laptop's security level decides whether the gate runs. Level 1 (the default) is trust only: it sends neither PIN frame and behaves as 3.5.0 did. Level 2 asks once per phone: the gate runs for an address not yet verified, and a correct PIN adds it to the verified list. Level 3 asks on every connection. The level and the PIN live on the laptop; the phone never stores a PIN.

At the gate the laptop sends PIN_REQUEST with the attempts left and a lock time of 0, then waits 60 seconds for PIN_ANSWER. No answer, or any other frame, closes the connection. A digit byte above 9 is a protocol error that closes the connection; it is not counted as a failed attempt, since it tests no PIN. A wrong PIN counts as a failure; on every fifth failure the laptop sends PIN_REQUEST with 0 attempts left and the lock time in seconds, then closes, and a phone from a locked address gets the same answer straight after HELLO. The lock lasts 30 seconds for the first five failures and doubles for each further five, up to an hour. A correct PIN zeroes the count.

Changing the PIN or the level clears the verified list, so every phone at level 2 enters the new PIN once. After HELLO_ACK, a PIN_REQUEST or PIN_ANSWER is dropped and counted.

The digits are never logged, written to a status line or shown by a debug print on either side, and they travel in a frame type of their own rather than in TEXT so they can never be routed to typing. RFCOMM already requires the phones to be paired and the Bluetooth stack encrypts the paired link, so the PIN is a second factor and not a second cipher. On the network link the PIN travels inside the encrypted channel.

## Saving a capture on the phone

The phone's Capture screen has a **Save to: Laptop | Phone** setting. The phone sends it as SET CAPTURE_TARGET when the link opens and whenever it changes; the laptop forgets it when the session ends, so a phone that never says anything gets today's behaviour. With Laptop (0), the OS tool saves where it saves and nothing crosses the link.

With Phone (1), after CAPTURE_REGION, CAPTURE_SCREEN or CAPTURE_RECORD the laptop lists the folders its OS tool saves into, presses the shortcut, then watches those folders for a **new** file with an extension in the FILE_TYPE table. It treats a screenshot as done once its size and modification time have held still for a second, and a recording once they have held still for ten; on GNOME and KDE, whose recording shortcut is a toggle, a recording is sent only after the phone has pressed Record again to stop it. In a folder other things save into too (a Mac's Desktop, the Linux Pictures and Videos folders) only a file named like a capture, `Screenshot`, `Screen Shot`, `Screen Recording` or `Screencast` at the start, is taken, so a capture tool naming its files in another language is not followed there. Anything ambiguous fails safe, sending nothing and deleting nothing: no new file within the window, two new files at once, a file that disappears, or a name starting with `.` or `~`. The window is 2 minutes for a screenshot and an hour for a recording. CAPTURE_CANCEL, when the overlay may still be open, cuts the window to 3 seconds, so a file that was already written still goes and a cancelled drag does not leave a watch running.

| Laptop | Screenshots | Recordings |
| --- | --- | --- |
| Windows | `%USERPROFILE%\Pictures\Screenshots`, the Snipping Tool's autosave folder. If no file appears but the clipboard changes to an image, that image is sent as a PNG and nothing is deleted | `%USERPROFILE%\Videos\Screen Recordings`; Windows 10: the Game Bar's `Videos\Captures` |
| Mac | `defaults read com.apple.screencapture location`, else `~/Desktop` | the same folder |
| Linux | `Screenshots` in the Pictures folder (GNOME) and the Pictures folder itself (KDE Spectacle), the Pictures folder being `$XDG_PICTURES_DIR`, else `~/.config/user-dirs.dirs`, else `~/Pictures` | `Screencasts` in the Videos folder (GNOME) and the Videos folder itself (KDE), found the same way |

The laptop then sends FILE_BEGIN (the type, the size and the file's own name), the file in FILE_CHUNKs of up to 255 bytes, and FILE_END with the SHA-256. FILE_BEGIN and FILE_CHUNK use TEXT's header shape, an id byte then a length byte, so every reader frames them without knowing them, and no frame grows past the 258 bytes a full TEXT already takes. A file over its kind's FILE_LIMIT (50 MB for an image, 200 MB for a video) is not sent: the laptop keeps it and sends TEXT 12 `too-large`. No file found is TEXT 12 `not-found`, and a file found but unreadable is `failed`.

Chunks never starve input. Each chunk is its own write under the send lock, so a PONG or a STATE goes out between any two of them, and they are paced: 16 chunks (about 4 KB) every 20 ms, about 200 KB/s, and 2 per 20 ms while the phone has sent a pointer, key, pad or pen frame in the last quarter second. The input itself travels the other way, phone to laptop, and needs no share of this direction at all; the pacing is for the radio the two directions share.

The phone trusts nothing in a transfer, since it writes a file because the laptop said so. It takes no file unasked: a FILE_BEGIN is accepted only while Save to is Phone and against a permit, and one Region, Full screen or Record tap made on the phone with Save to at Phone grants exactly one, for 5 minutes after a screenshot and 65 minutes after a recording, which is sent only once it stops. A TEXT 12 settles a permit, a connection takes at most 20 files and 1 GB, and switching to Laptop or leaving the Capture screen throws away a file on its way in. A FILE_BEGIN without a permit is answered 2 REJECTED, and the chunks of a file never begun are dropped. It refuses a FILE_BEGIN whose type is not in the table, whose size is 0 or over the limit, or whose name has a `/`, a `\`, a NUL, starts with `.` or is only dots; it replaces any other control or reserved character in the name with `_`, cuts it to 100 characters and makes the extension the type's own. It refuses a chunk out of sequence or past the size. It writes through MediaStore into `Pictures/Edgepad` for an image and `Movies/Edgepad` for a video, which needs no storage permission from Android 10 on, as a pending item no other app sees, checks the SHA-256 at FILE_END, publishes the item and answers FILE_RESULT 0 SAVED. On anything else it deletes the pending item and answers 1 BAD_HASH, 2 REJECTED or 3 WRITE_FAILED. It answers once per file; after a refusal it ignores the rest of that file.

The laptop deletes its copy only after a FILE_RESULT of 0 that arrives after its FILE_END, and only when the file on disk still has the length, the modification time and the SHA-256 that were sent; a file that changed meanwhile stays. An answer before FILE_END stops the sending and keeps the file whatever it says. Any other status, an id it does not know, no answer within 30 seconds, or the link dropping, keeps the file. A FILE_RESULT that arrives early stops the sending. One file goes at a time; a capture found while another is on its way waits for it.

## Actions and controls

`protocol/actions.txt` is the authoritative table; both enums are tested against it.

| Action | Id | Windows laptop does |
| --- | --- | --- |
| MUTE_TOGGLE | 1 | mute key |
| PLAY_PAUSE | 2 | media play/pause key |
| NEXT_TRACK | 3 | media next key |
| PREVIOUS_TRACK | 4 | media previous key |
| MIC_MUTE_TOGGLE | 5 | toggles the default microphone's mute |
| LOCK | 6 | `LockWorkStation` (Win+L cannot be injected) |
| SLEEP | 7 | phone to laptop: puts the laptop to sleep at once; see [Power](#power) |
| HIBERNATE | 8 | hibernates the laptop at once |
| RESTART | 9 | starts a 60 second cancellable restart countdown |
| SHUT_DOWN | 10 | starts a 60 second cancellable shutdown countdown |
| POWER_CANCEL | 11 | cancels a running restart or shutdown countdown |
| NAV_BACK | 12 | the mouse's Back side button: XBUTTON1 on Windows, BTN_SIDE on Linux, Command+[ on a Mac; one click, never held; only for a laptop that named `navkeys` in TEXT 9 |
| NAV_FORWARD | 13 | the mouse's Forward side button: XBUTTON2 on Windows, BTN_EXTRA on Linux, Command+] on a Mac; only for a laptop that named `navkeys` in TEXT 9 |
| TOOL_LASER_PEN | 14 | picks the laser pen: the next PEN stroke is a glowing red line that stays while the finger is down, holds 600 ms after pen up, then fades out over 400 ms, leaving nothing behind; only for a laptop that named `annotate2` in TEXT 9 |
| SCREEN_PEEK | 15 | sends one still picture of the primary display as BLOB kind 8, the laptop's own annotation ink included; an ask while one is still being made is dropped; sent only while Annotate is open, only to a laptop that named `screenpeek` in TEXT 9 |
| GOODBYE | 16 | phone to laptop, no payload: the user disconnected or the app is exiting, sent before the socket closes; it means "do not auto-lock"; see [5.5.0 additions](#550-additions) |
| TASK_VIEW | 20 | Win+Tab |
| SHOW_DESKTOP | 21 | Win+D |
| SEARCH | 22 | Win+S |
| NOTIFICATIONS | 23 | Win+N; Windows 10: Win+A |
| DESKTOP_LEFT | 24 | Win+Ctrl+Left |
| DESKTOP_RIGHT | 25 | Win+Ctrl+Right |
| APP_SWITCH_BEGIN | 26 | holds Alt and presses Tab; Alt stays down until APP_SWITCH_END or the session ends |
| APP_SWITCH_NEXT | 27 | Tab, only while Alt is held |
| APP_SWITCH_PREVIOUS | 28 | Shift+Tab, only while Alt is held |
| APP_SWITCH_END | 29 | releases Alt |
| ZOOM_RESET | 30 | Ctrl+0 |
| VOLUME_UP | 31 | volume-up key |
| VOLUME_DOWN | 32 | volume-down key |
| BRIGHTNESS_UP | 33 | the panel's brightness, plus 10 |
| BRIGHTNESS_DOWN | 34 | the panel's brightness, minus 10 |
| PAD_ATTACH | 35 | plugs in the virtual controller, then answers with TEXT 8 |
| PAD_DETACH | 36 | unplugs it, then answers with TEXT 8 |
| ANNOTATE_BEGIN | 40 | shows the annotation overlay on the primary display |
| ANNOTATE_END | 41 | removes the overlay and discards its strokes |
| ANNOTATE_UNDO | 42 | removes the last stroke |
| ANNOTATE_CLEAR | 43 | removes every stroke |
| TOOL_PEN, TOOL_HIGHLIGHTER, TOOL_LINE, TOOL_ARROW, TOOL_RECTANGLE, TOOL_ELLIPSE | 44 to 49 | picks what the next PEN stroke draws |
| TOOL_LASER | 37 | picks the laser: the next PEN stroke is a dot that follows the finger and leaves nothing behind; it fades out 400 ms after the last pen event, so a lost pen up cannot leave it on screen |
| TOOL_LASER_TRAIL | 38 | picks the trailing laser: the laser dot plus a red trail of the last 250 ms behind it, gone at pen up. Both lasers take their size from PEN_WIDTH: the dot's radius is 0.05% of the screen's height per step, and 10, 15 and 20 are Small, Medium and Large (0.5, 0.75, 1.0%). From 5.4.0 the phone offers sizes 1 to 5, sending 6, 10, 15, 20 and 26 (3 by default), and draws the dot with a white core and a red glow 2.5 times its radius |
| TOOL_ERASER | 39 | picks the eraser: the next PEN strokes remove every stroke their path touches; ANNOTATE_UNDO brings back what one pass removed, and a pass that removes nothing adds no undo step; only for a laptop that named `annotate2` in TEXT 9 |
| SIGN_BEGIN | 50 | opens a signing surface that shows nothing on the laptop and accepts only the pen tool |
| SIGN_SAVE | 51 | exports the strokes as a signature image, then answers with TEXT 11 |
| CAPTURE_REGION | 52 | Win+Shift+S, the Snipping Tool's region capture |
| CAPTURE_SCREEN | 53 | PrtScn, the whole screen; Windows 10: Win+PrtScn, which saves a file too |
| CAPTURE_RECORD | 54 | Windows 11: Win+Shift+R, the Snipping Tool's screen recording, **unverified**. Windows 10: Win+Alt+R, the Game Bar records the window in front and the same press stops it, **unverified** |
| CAPTURE_CANCEL | 55 | Escape, only while a capture overlay opened by REGION or RECORD may still be open (8 seconds); otherwise nothing. Sent when the phone leaves its capture screen |
| APPS_LIST | 56 | sends the apps it could add as a macro, as BLOB kind 2 and then a kind 3 icon each; only for a laptop that named `apps` in TEXT 9 |
| APPS_CANCEL | 57 | stops that list and its icons |
| OPEN_APPS_LIST | 63 | asks for the apps open on it, answered by one or more TEXT 41 frames; one ask, one answer, nothing kept running; only for a laptop that named `openapps` in TEXT 9 |
| MACROS_WATCH | 58 | the macro grid is open: starts a once-a-second survey of which macro apps are running, reported as TEXT 16 on change only; forgotten when the session ends |
| MACROS_UNWATCH | 59 | stops that survey |

| Control | Id | SET does | STATE reports |
| --- | --- | --- | --- |
| VOLUME | 0 | the default speakers' level | level, flag muted |
| BRIGHTNESS | 1 | the built-in panel's brightness through WMI | level |
| MIC_LEVEL | 2 | the default microphone's level | level, flag muted |
| MEDIA_POSITION | 3 | seeks the current track to that percent, where the player allows it | percent, flag playing |
| REFRESH_RATE | 4 | switches the display to the rate at that index of TEXT 4's list | the current rate's index |
| PEN_COLOR | 5 | picks the stroke colour, by index into the palette below; 8 or more is dropped and counted | not reported |
| CAPTURE_TARGET | 6 | where a capture ends up: 0 the laptop keeps it, 1 it is sent to the phone; anything else is dropped and counted | not reported |
| CLIPBOARD | 7 | whether this link shares the clipboard: 1 yes, 0 no; forgotten when the session ends, and honoured only while the laptop's own clipboard toggle is on (it names `clipboard` in TEXT 9 then); anything else is dropped and counted | not reported |
| PEN_WIDTH | 8 | the width of new pen-tool strokes, 1 to 100, as 0.02% of the screen's height per step (5 is 0.1%, 20 is 0.4%, 100 is 2.0%); 0 or more than 100 is dropped and counted; forgotten when the session ends | not reported |
| PEN_OPACITY | 9 | the opacity of new strokes in percent, 10 to 100; anything else is dropped and counted; forgotten when the session ends | not reported |
| NOTIFY | 10 | whether this link forwards the laptop's notifications: 1 yes, 0 no; forgotten when the session ends; anything else is dropped and counted; see [Notifications](#notifications) | not reported |
| FOREGROUND_WATCH | 11 | whether this link hears which app is in front (TEXT 21): 1 yes, 0 no; forgotten when the session ends; anything else is dropped and counted | not reported |
| DASH_WATCH | 12 | the bitmask of what the phone draws now, 0 to 63 (bit 0 system numbers, bit 1 System screen, bit 2 reserved, bit 3 AI, bit 4 reserved, bit 5 the Network page, no phone sends it since 5.4.1); larger is dropped and counted; forgotten when the session ends; the only thing that makes the laptop sample or poll; see [Dashboard widgets and screens](#dashboard-widgets-and-screens) | not reported |
| DEVELOPER | 13 | developer mode: 1 on, 0 off; anything else is dropped and counted; the laptop keeps it across sessions and the phone shows it from FEATURES `developer`; see [Dashboard widgets and screens](#dashboard-widgets-and-screens) | not reported |
| SPEED_TEST | 14 | 1 starts one speed test against Cloudflare (ignored while one runs), 0 cancels the running one; anything else is dropped and counted; the phone offers it only for a laptop that sent FEATURES `netinfo`; the answer is TEXT 37; see [Dashboard widgets and screens](#dashboard-widgets-and-screens) | not reported |
| AUTO_LOCK | 15 | phone to laptop: 1 or 0, the laptop locks when the link drops without a GOODBYE; sent after the handshake and on every change, only to a laptop that sent FEATURES `autolock`; anything else is dropped and counted | not reported |

REFRESH_RATE's value is an index into TEXT 4's list, never a rate in hertz: SET carries value u8 and the laptop drops anything above 100, so 120 or 144 could not cross the wire at all. An index also makes a rate the laptop does not have unrepresentable rather than merely rejected. A laptop that names no rates has none to offer, and the dial has nothing to show.

Actions 64 to 95 are a reserved block of 32 macro slots: the phone runs slot n as `MACRO_BASE + n`. It
sends the index and never what the index opens. The laptop's own list, edited from its tray menu, decides
that, so a slot cannot be repointed from the phone and the protocol stays semantic.

Actions 96 to 127 are a second reserved block of 32, MACRO_CLOSE_BASE: the phone sends `MACRO_CLOSE_BASE + n` to close the app that macro slot n opens, as that app's own close button would and never a kill. As with the run block, the phone names a slot and nothing else.

This is not a containment boundary against a compromised phone, and should not be read as one. KEY carries a
raw virtual-key code and TEXT kind 3 carries arbitrary characters, both of which the laptop injects directly
— that is what the phone's keyboard screen is. A paired phone is a trusted input device, and the trust
boundary is the Bluetooth pairing plus trust-on-first-use, not the macro table.

## Blobs

BLOB_BEGIN, BLOB_CHUNK and BLOB_END (`0x54` to `0x56`) are FILE_BEGIN, FILE_CHUNK and FILE_END byte for byte under their own type bytes, and go **both ways**. They are a lane of their own so a clipboard copy never waits behind a 200 MB capture, and because the file frames' logic (permits, FILE_RESULT) is specific to captures. BEGIN is `kind u8, length u8, size u32, UTF-8 label`, the length counting the size and the label; CHUNK is `seq u8, length u8, up to 255 bytes`; END is the 32-byte SHA-256 of the whole blob. Every decoder bounds them exactly as it bounds the file frames: a length that does not match its header, a BEGIN too short to hold its size or an END that is not 32 bytes closes the link.

The kind is data, not a codec error:

| Kind | Name | Carries |
| --- | --- | --- |
| 0 | CLIP_TEXT | the clipboard's text, UTF-8 |
| 1 | CLIP_IMAGE | the clipboard's image, PNG |
| 2 | APP_LIST | the apps a laptop could add as macros, in response to APPS_LIST |
| 3 | APP_ICON | one app's icon, PNG, the label naming the app |
| 4 | MEDIA_ICON | laptop to phone: a 64 px PNG; the label is the app's name, or `artwork` for a browser's media artwork; see [Media icons](#media-icons) |
| 5 | NOTIFICATION | laptop to phone: `app`, `title` and `body` joined by line feeds, in UTF-8, the label being the notification's id; see [Notifications](#notifications) |
| 6 | PERM_ASK | laptop to phone: an approval the phone can answer with TEXT 31; label `id/f`, `f` 1 when complete and 0 when over the cap; see [Dashboard widgets and screens](#dashboard-widgets-and-screens) |
| 7 | (reserved) | was GIT, removed in 5.2.5; never reused. A build that receives it drops and counts it |
| 8 | SCREEN_PEEK | laptop to phone, the answer to ACTION 15: one JPEG of the primary display, long side at most 1280 px, the laptop's annotation ink included (the phone draws over it); label empty. No bytes at all says the laptop is locked: the phone drops the still it shows |
| 9 | PHONE_NOTIFICATION | phone to laptop: a phone notification; label `id/flags` (`r` = has a reply action); body `app`, `title` and `body` joined by line feeds in UTF-8, at most 1024 bytes, capped at 40, 60 and 200 code points; see [5.5.0 additions](#550-additions) |

A receiver reads a kind it does not know to its BLOB_END and drops it, counting it. Which side sends which kind, the size caps and the pacing belong to the feature that uses each kind; this section fixes only the frames.
## Annotate and sign

The laptop owns the drawing and the phone only steers it. ANNOTATE_BEGIN shows a transparent overlay on the laptop's primary display; SIGN_BEGIN shows nothing and accepts only the pen tool. PEN outside either mode, and a tool action in the wrong mode, is dropped and counted. A laptop says it can annotate by naming `annotate` in TEXT 9, and sends TEXT 10 (`1920/1080`, the primary display in pixels) after the handshake and again when the display changes, so the phone can shape its surface to the same ratio. A phone that never hears either shows nothing to draw on.

PEN carries a position as a fraction of the screen: x and y use the whole u16 span, 0 the left or top edge and 65535 the right or bottom edge, so no pixel count has to cross the link. A state byte other than 0, 1 or 2 decodes like any other value and is dropped and counted, because a newer phone may add states; it is not a protocol error.

**Width.** PEN_WIDTH (CONTROL 8) sets the width of strokes that start after it, as a value of 1 to 100 that the laptop maps linearly to a share of the screen's height: 0.02% per step, so 5 is 0.1% and 100 is 2.0%. 20 is 0.4%, which is what the pen was before the phone could choose, and it is the default: a laptop that is never told uses 20, and the phone sends 20 until its owner moves the slider. 1 to 4 are accepted and all mean 0.1%, so a phone's slider may start at 5. 0 or more than 100 is dropped and counted. The highlighter is always 5 times the width the pen has, so 20 gives its old 2%, and 100 gives 10%. Line, arrow, rectangle and ellipse use the pen's width.

**Opacity.** PEN_OPACITY (CONTROL 9) is a percent of 10 to 100, 100 by default; below 10 a stroke can no longer be seen, so 0 to 9 and more than 100 are dropped and counted. The pen tools draw at that opacity. The highlighter multiplies its own 35% by it, so 100 gives 35% as before and 50 gives 17.5%. A stroke is still painted once per path, so a loop does not darken where it crosses itself at any opacity.

**Colour.** PEN_COLOR (CONTROL 5) picks one of the eight colours below by index. PEN_RGB (TEXT 17) is a colour of the phone's own choosing: exactly six ASCII hex digits, `RRGGBB`, either case, and nothing else. A `#`, a short or long string, a sign, a space or any other character is dropped and counted. The latest PEN_COLOR or PEN_RGB wins, until the session ends. The palette is a shortcut to eight good colours, not a limit. A strictly parsed RGB is safe where a string from the phone usually is not because it is only a colour: the laptop turns it into a number between 0 and 16777215 and nothing else, it names no path, command or file, and a number in that range can only be drawn with.

Width, opacity and colour apply to new strokes only, and each stroke keeps the ones it started with, so a later change never repaints ink already on the screen. They are forgotten when the session ends, so a phone sends all three when its surface opens, as well as on each change. The signature export draws each stroke at the width, opacity and colour it was drawn with. Line, arrow, rectangle and ellipse run from the down point to the latest move. The phone's preview is approximate; what the laptop draws is what counts. END, a session ending or the app quitting removes the overlay and discards the strokes.

SIGN_SAVE renders the strokes at screen resolution, transparent and cropped to the ink with an 8 pixel margin, puts the PNG on the clipboard and saves it under `Pictures\Edgepad\`, then answers with TEXT 11: `saved`, `empty` (nothing was drawn) or `failed`.

PEN_COLOR's value indexes this palette:

| Index | Name | RGB |
| --- | --- | --- |
| 0 | BLACK | `000000` |
| 1 | WHITE | `FFFFFF` |
| 2 | RED | `FF3B30` |
| 3 | ORANGE | `FF9500` |
| 4 | YELLOW | `FFCC00` |
| 5 | GREEN | `34C759` |
| 6 | BLUE | `0068D6` |
| 7 | PURPLE | `AF52DE` |

## The gamepad

PAD_STATE carries the entire controller — every button, both triggers, both sticks — in one 12-byte payload.
The phone sends it whenever any of them changes and the laptop holds the last one until the next arrives.
A snapshot rather than an edge per control, because a gamepad is read as a state: a dropped button release
would otherwise leave a button held down until the user pressed it again, and a link that coalesces frames
can throw away any PAD_STATE but the newest without losing anything.

The payload is deliberately byte-for-byte the shape of Windows' `XINPUT_GAMEPAD` struct — `wButtons`,
`bLeftTrigger`, `bRightTrigger`, `sThumbLX`, `sThumbLY`, `sThumbRX`, `sThumbRY`, in that order and at those
widths — so the laptop copies the payload into the struct rather than translating it. A range or a button
order of our own would have been a conversion on the hot path and a second definition to hold against
Microsoft's. Triggers are 0..255. The four stick axes are -32768..32767, positive up and right, exactly as
XInput reports them.

`buttons` is XInput's `wButtons` mask, unchanged:

| Mask | Button | Mask | Button | Mask | Button | Mask | Button |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `0x0001` | DPAD_UP | `0x0010` | START | `0x0100` | LEFT_SHOULDER | `0x1000` | A |
| `0x0002` | DPAD_DOWN | `0x0020` | BACK | `0x0200` | RIGHT_SHOULDER | `0x2000` | B |
| `0x0004` | DPAD_LEFT | `0x0040` | LEFT_THUMB | `0x0400` | GUIDE | `0x4000` | X |
| `0x0008` | DPAD_RIGHT | `0x0080` | RIGHT_THUMB | | | `0x8000` | Y |

`0x0000` is nothing held and `0x0800` is unused by XInput and stays unused here. `protocol/actions.txt` holds
the masks as `PAD_BUTTON` rows so neither side keeps its own copy, the same way it holds the action ids.

Nothing in a PAD_STATE can be out of range, so a well-formed one is never a protocol error. Every field
spans its whole width, and an undefined button bit is an unknown id, which this protocol drops and counts.
That is the line BUTTON already draws: its `button` id may be anything and is dropped by the laptop, while
its `down` byte closes the connection, because a flag with two legal values out of 256 means the stream is
corrupt rather than newer. A wrong payload length still closes the connection, as for any type.

At 13 bytes on the wire PAD_STATE is the longest fixed-length frame, and still far inside the 258 that a
255-byte TEXT sets as the maximum. No buffer on either side changed.

The phone asks for the controller with PAD_ATTACH and gives it back with PAD_DETACH, and the laptop answers
both with TEXT 8. The reply is one token from a fixed vocabulary, never prose, because the phone branches on
it:

| Token | Means |
| --- | --- |
| `ready` | the virtual controller is plugged in and PAD_STATE will be acted on |
| `no-driver` | the virtual-controller driver is not installed on the laptop |
| `attach-failed` | the driver is there but plugging the pad in did not work |

Only `ready` leaves the pad usable; the other two are the two different things the phone has to tell its user
when it falls back to the keyboard. A token the phone does not know is read as `no-driver`: not usable, and
it cannot say why. Matching on the laptop's wording instead of on a token would make that wording part of the
protocol and so unchangeable. The laptop also sends TEXT 8 once after the handshake, so a phone can hide the
pad rather than offer a button that quietly does nothing.

## Media icons

BLOB kind 4, MEDIA_ICON, is laptop to phone. The payload is a PNG of 64 pixels, and the label is the name of the app that is playing, or the word `artwork` when the picture is the media's own artwork (a browser's). The laptop never fetches an image from the web for it: on Windows it is the thumbnail the system media session already holds, and on Linux it is the player's `mpris:artUrl` only when that is a `file:` URL to a png or jpg under 512 KB. A phone that does not know kind 4 reads the blob to its BLOB_END and drops it, as for any unknown blob kind.

In TEXT 1, a browser source is named after the service playing in it, from the table in `protocol/media-services.txt` (rows of service name and the title, host or app-id matches that name it; the first row that matches wins). The phone draws its bundled logo for that name. A browser with no recognised service keeps the browser's name and sends no app icon, so the phone shows its plain music symbol, never the browser's own icon.

## Retired ids

ACTION 60 to 62, TEXT 25 and the TEXT 9 feature token that named them were retired in 5.2.0 (the sleep-when-the-media-ends feature). Never reuse them: a 5.1 phone would send 60 or 61 to a laptop that gave them another meaning and shut it down at once.

## Power

ACTION 7 SLEEP, 8 HIBERNATE, 9 RESTART, 10 SHUT_DOWN and 11 POWER_CANCEL, phone to laptop. The phone asks and the laptop decides. A laptop names what it really can do in TEXT 9: `sleep`, `hibernate`, `restart` (which includes POWER_CANCEL) and `shutdown`; the phone offers a button only for a name it received. A laptop that cannot do one, or is too old to know the id, drops it and counts it.

SLEEP and HIBERNATE act at once. RESTART and SHUT_DOWN do not: the laptop starts a 60 second countdown that the owner can cancel at the laptop or the phone can cancel with POWER_CANCEL, and then acts. The countdown is reported as TEXT 39 POWER_STATE, `restart/<seconds>` or `shutdown/<seconds>`, or empty for none. The laptop sends it when the countdown starts, when it is cancelled and when it ends, never once a second: the phone counts down locally from the seconds it was given. The laptop owns the countdown, so it keeps running if the phone disconnects, and a phone that reconnects is told once with the seconds left. An unknown token in TEXT 39 reads as none.

## App kind

TEXT 40 FOREGROUND_KIND, laptop to phone, says what kind of app is in front: one of `media`, `timeline` or `browser`, or empty for none. A laptop names `appkind` in TEXT 9 when it can classify, and sends TEXT 40 on change only while CONTROL 11 is 1, as it does for TEXT 21. It is only ever a kind token, never a title or a name, and a laptop that cannot classify sends nothing. The phone uses it to offer controls that fit the app, and an unknown token reads as none.

TEXT 41 OPEN_APPS, laptop to phone, answers ACTION 63 OPEN_APPS_LIST: lines `token<TAB>name` joined by LF, sent as one or more TEXT 41 frames, each holding whole lines within the TEXT limit (255 bytes); the phone clears its list when it asks and appends each frame, so the answer is the lines of all the frames in order. A line too long for one frame loses the end of its name, never its token. An empty list is one empty frame. The token is exactly what TEXT 21 reports for that app (Windows: the lower-cased exe file name; Linux X11: the lower-cased WM_CLASS class; on both a space becomes `_`; Mac: the bundle id) and the name is cleaned as TEXT 21 cleans it. Open apps with a visible window come first, then the apps already added as macros; deduplicated by token, at most 40 lines in all, a line without a tab or with a bad token dropped. Empty means none. A laptop names `openapps` in TEXT 9 when it answers, and only together with `foreground`: Linux names it only on X11, where it can read other windows. The phone shows the list only for a laptop that named `openapps`, else it offers only the app in front. The wire protocol version stays 6.

TEXT 42 MEDIA_SEEK, phone to laptop, moves the media the laptop already reports in TEXT 1 and 2 by seconds from where it is now: the sign is always written, then 1 to 600 plain digits, `+10` or `-15`. The laptop clamps the result to 0 and the track length, so a skip past the end never starts the next track. Anything else (no sign, `+0`, `+601`, a space, a non-ASCII digit) is dropped and counted, as is a seek when nothing plays, the player has no timeline or it refuses seeking (VLC on Windows reports none). A laptop names `seek` in TEXT 9 only when it can: Windows through the system media session, Linux through MPRIS `Seek`, a Mac for Music and Spotify; on a Mac a browser's service card has no timeline, so the seek is ignored and logged once. The phone offers the buttons only for a laptop that named `seek`. The wire protocol version stays 6.

TEXT 43 DEVICE_ID, phone to laptop, is the phone's device id as this laptop knows it: 32 lowercase hex characters, the first 16 bytes of HMAC-SHA256 keyed by the device secret's text, over the 16-byte laptop id. The device secret is the phone's ANDROID_ID, which Android makes for each app signing key and user, keeps across a reinstall and Clear data, and changes on a factory reset; when it is missing or all zeros, 128 random bits the phone makes once and keeps out of backups and device transfer. The phone never sends the secret. The laptop id is the one the pairing is keyed by. So the id is the same on every link to one laptop and different on every other laptop, and one laptop cannot replay or track it at another. The phone sends it once per Wi-Fi or USB link, right after HELLO_ACK, so it only ever travels inside the encrypted link and only after the phone proved its pairing key; never over Bluetooth, and never logged on either side. The laptop takes it at the link layer, where the pairing the link proved is known, not in the dispatcher: it keeps the id beside that pairing and removes every other pairing that carries the same id (the newest pairing wins), with its trust entry, unless the sender is player 2 only, whose id is ignored. Only the first one after HELLO_ACK counts; one before HELLO_ACK, a second one, or anything that is not 32 lowercase hex characters is dropped silently and counted. A laptop older than 5.3.0 drops and counts it like any unknown TEXT kind. The wire protocol version stays 6.

TEXT 44 MACRO_INFO, laptop to phone, sent beside every TEXT 5: one `<kind><folder>` per macro in TEXT 5's order, joined by `/`, as in `a0/k2/t12`. The kind is `a` (opens an app, file, folder or link), `k` (presses a shortcut), `t` (types text) or `c` (runs a command line, as typed in the Windows Run box); the folder is 0 for none, else 1 to 12, its line in TEXT 45. The phone never learns a shortcut's keys, a text's words or a command: it runs the macro by its slot as before, and the laptop presses, types or runs what its own list says. A Shortcut, Text or Command macro never counts as open in TEXT 16. A phone that does not know `c` reads it as `a`, so it shows that macro as an open one. An entry the phone cannot read leaves that macro unfoldered. A laptop names `macrofolders` in TEXT 9 when it sends TEXT 44 and 45 and handles TEXT 46. TEXT 5 and TEXT 44 name at most the first 15. The laptop keeps up to 1000 (TEXT 22), which a phone with `macrolist` reaches through TEXT 53 to 56; a phone without it shows, and can add up to, the first 15.

TEXT 45 MACRO_FOLDERS, laptop to phone: the folders, one per line feed, `f` and the name for a folder or `s` and the name for a scene, at most 12; folder n is the n-th line. Empty means none. Sent before TEXT 44 and again on every change.

TEXT 67 MACRO_PREVIEW, laptop to phone, sent right after every TEXT 45: for each folder in TEXT 45 order, the first four whole-list macro indexes in that folder joined by `,`, folders joined by `/`; an empty folder is an empty field; no folders gives an empty string.

TEXT 68 TEXT_BOX, laptop to phone, with an empty payload: the left click this phone just sent left an editable text box focused. That is the whole message and the whole of what is said: never the text, the app, the window's title or whether the box is a password's. There is no "no": a phone that hears nothing within 1.5 s takes it the click was not in a text box. It is in force only when both ends name `textbox` (the laptop in TEXT 9, the phone in TEXT 49, and only while the phone's setting is on), goes only to the phone that clicked, and never to a guest. The laptop asks its system once, about 200 ms after the button is released, off the input path, and gives up after 500 ms; a later click replaces an earlier one; nothing listens or polls. Nothing is logged but a count of the checks that gave no answer. Windows asks UI Automation, a Mac the Accessibility API, Linux AT-SPI, which names `textbox` only where the session has an accessibility bus. The wire protocol version stays 7.

TEXT 69 REMOTE_JOIN, laptop to phone, and TEXT 70 REMOTE_JOINED, phone to laptop: how a phone joins remote access, over a local network link only; see "Joining" under "Remote access (direct)".

TEXT 46 SCENE_RUN, phone to laptop: launch every macro in scene n, decimal 1 to 12. Apps that are closed open and apps already open come to the front, 1.5 s apart, one scene at a time; a scene saved with "close the other scenes' apps" first closes the apps of the other scenes, as their close buttons would. Anything else, a folder that is not a scene, or an ask while a scene runs, is dropped and counted.

TEXT 47 MEDIA_PLAYERS, laptop to phone: `index/count`, the place (0-based) of the player TEXT 1 and 2 describe among the open players, in the order the laptop first saw them. Sent when it changes. A count under 2 means there is nothing to switch to. A laptop names `mediaswitch` in TEXT 9 when it sends TEXT 47 and handles TEXT 48.

TEXT 48 MEDIA_SWITCH, phone to laptop: `+` shows the next open player and `-` the previous, wrapping, and the laptop sends the new card at once. The choice holds until another player starts playing or the chosen one closes; then the laptop picks as before. Anything else is dropped and counted. The wire protocol version stays 6.

ACTION 12 NAV_BACK and 13 NAV_FORWARD, phone to laptop, click the mouse's Back and Forward side buttons, which browsers, file managers and most apps read as navigation. A laptop names `navkeys` in TEXT 9 when it handles them, and the phone shows the keys only for one that did. Linux registers BTN_SIDE and BTN_EXTRA on its uinput device, so the buttons are there from the first session. The wire protocol version stays 6.

The laptop decides in this order: the table in `protocol/app-kinds.txt` (rows of kind, OS and the token that OS's reporter emits, matched case-insensitively), then a playing media session, which makes the app `media`, then a browser. A Mac follows Music and Spotify, and reads the front tab of Chrome, Safari and a few other browsers to name a streaming service for the phone's logo, but it never reports a browser as `media` here, so a browser in front is `browser`. The token each OS matches is the one it already reports in TEXT 21: on Windows the lower-cased exe file name with `.exe`, on Linux the lower-cased WM_CLASS class (X11 only), on a Mac the bundle id with its case kept. A token has only `A-Z a-z 0-9 . _ -`, so Windows and Linux write a space in the exe name or class as `_` (`Adobe Premiere Pro.exe` is `adobe_premiere_pro.exe`), in TEXT 21, TEXT 41 and the table alike. The name beside the token keeps its spaces.

## Notifications

A laptop forwards its notifications only when two switches are on: the laptop's own, and the phone's, sent as CONTROL 10 NOTIFY (1 or 0, forgotten when the session ends; both default to off). A laptop that can do it names `notify` in TEXT 9. Each notification is BLOB kind 5, laptop to phone, as `app`, `title` and `body` joined by line feeds in UTF-8, the label being the notification's id. The laptop cuts the title to 60 and the body to 200 code points, sends at most 10 a minute, drops a duplicate and sends nothing while no phone is connected. The content is never logged on either side. A laptop that cannot forward them, and why, may say so in TEXT 24.

## 5.5.0 additions

Protocol version 6, additive: no new frame type, no changed meaning. Every id below is new in a table that already existed, so an older build drops and counts it, and a 5.4 phone works with a 5.5 laptop in both directions. The ids are defined once in `protocol/actions.txt`.

| Kind | Id | Name | Direction | Payload |
| --- | --- | --- | --- | --- |
| ACTION | 16 | GOODBYE | phone to laptop | none; sent on the user's Disconnect and on app exit, before the socket closes; means "do not auto-lock" |
| CONTROL | 15 | AUTO_LOCK | phone to laptop | 1 or 0; sent after the handshake and on every change, only if the laptop named `autolock` |
| TEXT | 49 | PHONE_FEATURES | phone to laptop | tokens joined by `/`, the grammar of TEXT 9; sent after the handshake, and again when `phonenotify` changes; tokens `bigfiles`, `folders`, `macrolist`, `autolock`, `wake`, `phonenotify`; a phone that never sends it is an old phone |
| TEXT | 61 | XFER_STOP | either way | a transfer id, or empty from the laptop; see [A stop a person made](#a-stop-a-person-made) |
| TEXT | 50 | XFER_FOLDER | either way | `files/bytes/name`, sent before the first file of a folder; `name` is the top folder's name with no `/` in it; the counts are the sender's promise and the receiver still enforces its own caps |
| TEXT | 51 | MAC_ADDRESS | laptop to phone | 12 lowercase hex digits; never logged; network links only |
| TEXT | 52 | NOTIFY_REPLY | laptop to phone | `id`, a tab, then the text, at most 200 code points |
| TEXT | 53 | MACRO_LIST_ASK | phone to laptop | `start/f/query`; f empty or 0 for all, `h` for home (every macro not in a plain folder: no folder, or a scene folder), n for folder n as TEXT 45 numbers it (1 up); query at most 40 characters, may be empty; the laptop filters by folder, then by query |
| TEXT | 54 | MACRO_PAGE | laptop to phone | `start/total/entry`, entries joined by line feeds, an entry being `kf/i`, a tab and the name, k one of `a`, `k`, `t`, `c`, f the folder (0 for none), i the macro's index in the unfiltered list, which TEXT 55 and 56 take; `total` is the count after the folder and query filters; as many entries as fit the TEXT payload limit (see [Frames](#frames)) |
| TEXT | 55 | MACRO_RUN | phone to laptop | `i` runs macro i, `xi` closes its windows; i is the index in the unfiltered list |
| TEXT | 56 | MACRO_ICONS_ASK | phone to laptop | `side/i,i,...`, at most 40 indexes; the icons come back through the existing icon blob path |
| TEXT | 57 | MACRO_OPEN_MORE | laptop to phone | `start/states`, TEXT 16's characters for the macros from index start on, at most 250; start is 255, 505 or 755; sent after TEXT 16 only when the laptop keeps more than 255 macros, and each part only when it changed; a part under 250 characters is the last |
| TEXT | 58 | LINK_ID | phone to laptop | the phone's link id, 32 lowercase hex characters: what its `link:` address is on Wi-Fi and USB; sent once after HELLO_ACK on a Bluetooth link, so auto-lock knows the phone it lost when it comes back over another kind of link. It grants nothing: trust still goes by the link's own address; anything else is dropped and counted |
| BLOB | 9 | PHONE_NOTIFICATION | phone to laptop | label `id/flags` (`r` = has a reply action); body `app`, `title` and `body` joined by line feeds, at most 1024 bytes |

New FEATURE tokens:

| Token | Named by | Meaning |
| --- | --- | --- |
| `bigfiles` | laptop in TEXT 9, phone in TEXT 49 | in force only when both name it |
| `folders` | both, same rule | whole folders over TEXT 50 |
| `xferstop` | phone only, TEXT 49 | it understands TEXT 61; see [A stop a person made](#a-stop-a-person-made) |
| `macrolist` | both, same rule | the paged macro list, TEXT 53 to 56; when on, the laptop stops sending the legacy first-15 TEXT 44 to that phone |
| `autolock` | laptop, in TEXT 9, on all three laptops | handles CONTROL 15 and ACTION 16 |
| `wake` | laptop | named only while the laptop's wake option is ticked |
| `phonenotify` | laptop and phone | the laptop names it only while its own "Show phone notifications" switch is on; the phone names it only while its own switch is on and access is granted; notifications flow only when both name it |

TEXT 22 MACRO_CAP is now `1000`. An older phone reads 1000 and keeps showing the first 15, because it asks for nothing else. Retired and reserved ids are untouched.

### Big files

With `bigfiles` named by both ends, XFER_END's digest is SHA-256 over the concatenated 8 MiB block digests, not over the file. Without it the digest is the plain SHA-256 of the file, unchanged. The 2 GiB cap and the 64 MiB free-space rule of [File transfer](#file-transfer) are lifted only on network links; Bluetooth keeps 2 GiB and the plain digest.

The digest is known only once the whole file is hashed, and a resume near the end can send its last chunk long before that. So, while it waits for the hash, the sender sends an XFER_CHUNK of 1 byte at offset 2^64-1 every 10 seconds. No file part can hold that offset. The receiver answers XFER_STATUS PROGRESS with the bytes it holds, and counts the chunk, so it does not drop the file as idle.

### A stop a person made

XFER_STATUS CANCELLED alone does not say why a transfer ended: a person's Stop, a read error, an answer timeout and an idle drop all send it. TEXT 61 XFER_STOP says a person stopped it. Wire version stays 6.

- A phone that understands it names `xferstop` in TEXT 49. A laptop that reads that token sends an empty TEXT 61 on the control link, which tells the phone the laptop understands it too.
- Between two that understand it, a person's Stop sends TEXT 61 with the transfer id, in decimal from 1 to 255, immediately before the CANCELLED, on the same stream.
- The receiver treats the CANCELLED that follows, for exactly that transfer, as a deliberate stop: no failure card, and an open one closes. The mark dies with that transfer and with the session.
- A timeout, read error, idle drop or pause cap never sends it. An empty value from the phone, a value that is no id, and an id not in transfer are dropped and counted.
- With an older peer nothing is sent, and everything is as before. It is never sent unasked because a build before 5.6.1 closes the second socket on any frame that is not a transfer's.

TEXT 50 and 61 are accepted on the bulk socket as well as on the control link; TEXT 50 is there so it arrives in order ahead of the first file of its folder.

### Wake

`wake` is named by the laptop in TEXT 9, only while its wake option is ticked, and by the phone in TEXT 49. A laptop that names it sends TEXT 51 with its adapter address on a network link, never over Bluetooth. The phone keeps the address beside the saved laptop and uses it for the wake signal.

### Folders

A folder is sent as its files, one transfer each, after one TEXT 50. A file's name then carries `/` for its place inside the folder, and the receiver still enforces its own caps. A receiver that does not know TEXT 50 drops it and counts it, and its sender never sends a folder to it, because `folders` is not in force.

## File transfer

XFER_BEGIN, XFER_CHUNK, XFER_END and XFER_STATUS (`0x57` to `0x5A`) move one whole file in either direction and replace nothing: captures keep the FILE frames above, and clipboard and icons keep the blob frames. A transfer has an id of 1 to 255 chosen by its sender; id 0 is a protocol error, as a bad length is, and closes the link. All four frames carry the id first. A decoder bounds them as it bounds the blob frames: a length that does not match its header, an XFER_BEGIN too short to hold its size, an XFER_CHUNK with no data and an XFER_END that is not 32 bytes close the link. XFER_BEGIN's name is at most 247 bytes of UTF-8 and a chunk carries at most 247 bytes.

The order is XFER_BEGIN from the sender, XFER_STATUS READY from the receiver, XFER_CHUNKs, XFER_END, and a final XFER_STATUS from the receiver. READY's offset is where the sender starts. The chunk offset is the byte position in the file, so a restart is exact.

| Status | Name | Sent by | Offset means |
| --- | --- | --- | --- |
| 0 | READY | receiver | where the sender starts |
| 1 | PROGRESS | receiver | the contiguous bytes held; sent every 256 KiB more, and when a chunk arrives out of place |
| 2 | SAVED | receiver | the file's size; the file is whole and its SHA-256 matched |
| 3 | BAD_HASH | receiver | 0; every byte arrived and the digest did not match |
| 4 | REJECTED | receiver | 0; a name, size, free-space or chunk it will not take |
| 5 | WRITE_FAILED | receiver | 0 |
| 6 | CANCELLED | either | 0; the receiver's owner stopped it, or the sender gave up |
| 7 | BUSY | receiver | 0; a transfer is already arriving |
| 8 | PAUSED | either | the bytes the sender has sent, or the receiver holds; this end holds the transfer |
| 9 | RESUME | either | the same; this end lets go of its hold |

Statuses 0xF0 and 0xF1 are this process's own TIMED_OUT and SESSION_ENDED, never put on the wire; a frame that carries either is an unknown status.

A status this build does not know is dropped and counted, not an error. Chunks must arrive in order and without a gap. One that does not is answered with PROGRESS at the bytes held, and the sender restarts there. An XFER_END that arrives short of the size is answered the same way, because that is not yet a bad file.

Policy, which is the receiver's and not the sender's:

- One transfer per direction at a time; a second XFER_BEGIN is answered BUSY. One exception, on a laptop: a CANCELLED that arrives while the file is being saved does not discard it, the save finishes and the file is kept, and an XFER_BEGIN arriving before the save ends is held: it is answered PAUSED at once, then RESUME and the usual answer when the save ends; its CANCELLED or the end of the link drops it.
- At most 2 GiB. A larger size is REJECTED, and so is a file that would leave less than 64 MiB free.
- Both directions are accepted without a prompt from the connected, trusted peer, and nothing is ever opened.
- The name is the last path segment only. Control characters are dropped, and the characters `< > : " / \\ | ? *` become `_`. Trailing dots and spaces are removed. A name is cut to 120 UTF-8 bytes keeping an extension of up to 20. A name that is empty afterwards, or a Windows device name (`CON`, `NUL`, `COM1`, `COM¹`, `CONIN$` and the rest, with or without an extension), is REJECTED. `protocol/filenames.txt` pins these rules and all three implementations read it.
- Files land in an `Edgepad` folder inside the Downloads folder and never over an existing file: a taken name becomes `name (1).ext`, `name (2).ext`. The laptop marks the file as downloaded (Mark of the Web on Windows, the quarantine attribute on a Mac).
- While arriving, the file is a `name.size.part` file in a partial folder, hashed as it comes. Only a matching SHA-256 renames it into place.
- Resume: a session that ends keeps the part. A later XFER_BEGIN with the same name and size continues from the bytes held, which are hashed again from disk because the digest covers the whole file. The final SHA-256 is the guard, so a part that was damaged ends as BAD_HASH and not as a bad file. Parts older than 7 days are deleted.
- The sender waits 30 seconds for READY and for the last answer; the last answer gets the size allowance too, up to 30 minutes more. Nothing arriving for 30 seconds on the second socket ends it, except while the file is held, up to the pause limit.
- A laptop that must read a large part before it can answer XFER_BEGIN sends PAUSED, then RESUME and READY when it has.

### Pause

Either end may hold a transfer. The sender sends PAUSED after the chunk in flight, never inside one, and stops sending; a chunk already on the wire is still taken. The receiver sends PAUSED and the sender stops after its next chunk. Either way the receiver keeps the part. While any end holds it, the sender's 30 second wait and the receiver's 30 second idle drop do not run, and the next file of a batch does not start.

An end lets go with RESUME. The receiver follows its own RESUME with READY at the bytes it holds, and answers the sender's RESUME with READY the same way, unless it still holds the transfer itself, when its own RESUME is the answer. The sender goes on from READY's offset: below the bytes it sent, it rewinds there as it does for a lost chunk. If both ends hold, each lets go on its own, and the transfer runs again once neither does.

A transfer held for 10 minutes ends as CANCELLED, the part kept: the receiver sends CANCELLED and keeps its part; the sender ends the file the same way without sending it, because its CANCELLED would make the receiver delete the part. The same holds when the cap runs out during the wait for READY. A receiver that still holds a transfer and gets an XFER_BEGIN for the same name and size lets the held one go, keeps its part and answers READY at the bytes held, so a sender whose cap ran out first can begin again at once; any other XFER_BEGIN is BUSY. Stop, as everywhere, is CANCELLED and deletes the part. A build that does not know PAUSED or RESUME drops them and counts them; the transfer then ends by the 30 second rules.

## The second socket

A phone on the network may open a second TCP connection to the laptop for file transfers, so a large file does not queue behind input on the first. It opens it to send, and, when an XFER_BEGIN arrives on the first connection, before it answers READY, so that READY and every later status of that file go on the second and the sender sends the chunks there. It runs the same link layer (EDGL1, below) and its first frame is BULK_HELLO, `0x05`, HELLO's shape: the magic `EDGP` and the protocol version.

**The rule: BULK_HELLO can only attach.** It never creates a session, never replaces one and never admits a phone. It does replace the session's earlier transfer socket, which is closed: a phone opens another only when that one is dead to it, so what the laptop says goes down the new one and a part being received stays. A laptop also drops a transfer socket when XFER_BEGIN, XFER_CHUNK or XFER_END arrives on the first stream, and the thread reading that stream never writes to a transfer socket. It asks no trust question and no PIN, and it does not change the connected phone or the laptop's status. The laptop answers HELLO_ACK only when a phone session is live right now, over the same link, and otherwise closes the socket without a word; it also closes on a version it does not speak. Trust and the PIN were passed by the session it attaches to. After the HELLO_ACK the socket carries XFER_BEGIN, XFER_CHUNK, XFER_END, XFER_STATUS and TEXT 50 and 61 and nothing else: any other frame, and a second BULK_HELLO, close it. It ends with the session it belongs to. A phone with no second socket (Bluetooth has none) sends the same four frames on its first stream, where they are paced as the blob frames are so input still goes out between chunks.

## Media sockets

A screen or a camera crosses on a socket of its own, one per stream per session, over Wi-Fi or USB and never Bluetooth. It runs the same link layer (EDGL1) and its first frame is MEDIA_HELLO, `0x06`: the magic, the protocol version and the stream. Like BULK_HELLO it can only attach: the laptop answers HELLO_ACK only for this version, over the network, when a phone session of the same address is live and the laptop offers that stream, and otherwise closes the socket without a word. It asks no trust question and no PIN. A new socket for a stream replaces the old one, and both end with the session. Opening the socket is the request to view. Stream 1, the laptop's screen, is offered by Windows, by a Mac, and by Linux on X11 with the owner's own `ffmpeg` and a hardware H.264 encoder, and named with the FEATURES token `screen`; a Windows laptop also offers streams 2 and 3. Stop on a laptop ends the view that is on, with STATE 4; it changes no setting, and the next view the sink asks for is served. A sink never asks again by itself after STATE 4. A Mac without Screen Recording permission says `screen:no-permission` in TEXT UNAVAILABLE and ends the view with STATE 6.

After HELLO_ACK the socket carries records, not frames: type u8, length u32 little-endian, payload. The source makes the video and the sink shows it.

| Type | Name | Payload | Sender |
| --- | --- | --- | --- |
| 1 | REQUEST | maxWidth u16, maxHeight u16, each 160 to 4096 | sink, first |
| 2 | CONFIG | width u16, height u16 (even, 160 to 4096), fps u8 (1 to 120) | source, before the first FRAME and on every size or rate change; the next FRAME is a keyframe |
| 3 | FRAME | seq u32, flags u8 (bit 0 keyframe), delayMs u16 (0xFFFF unknown), Annex B H.264 of at least one byte | source |
| 4 | ACK | seq u32 | sink, once per FRAME, shown or dropped |
| 5 | KEYFRAME | none | sink |
| 6 | STATE | code u8: 1 live, 2 blocked, 3 no encoder, 4 stopped by the owner, 5 busy, 6 failed, 7 no camera, 8 denied (7 and 8 from stream 4 only) | source, or the sink: 4 (its window was closed) or 5 (another stream took the window), also before REQUEST. Both of a sink's are final: it closes and the source does not try again by itself |
| 7 | ALIVE | none | source, every second; on stream 5 the sink too, every second |
| 8 | POINTER | state u8 (0 up, 1 down, 2 move, 3 cancel), x u16, y u16, 0 to 65535 across the picture | sink, stream 2 only |
| 9 | SCROLL | x u16, y u16, dx i16, dy i16; 120 is one wheel notch; positive dy is the wheel turned away from the user (the content moves down), positive dx is to the right | sink, stream 2 only |
| 10 | TEXT | 1 to 1,024 bytes of UTF-8 with no control character but line feed and tab | sink, stream 2 only |
| 11 | KEY | key u8, mods u8 (bit 0 shift, bit 1 ctrl, the rest 0). Keys: 1 Back, 2 Home, 3 Recents, 4 Enter, 5 Backspace, 6 Delete, 7 Left, 8 Right, 9 Up, 10 Down, 11 Tab, 12 LineStart, 13 LineEnd, 14 SelectAll, 15 Copy, 16 Cut, 17 Notifications (the same rule as Back) | sink, stream 2 only |
| 12 | CONTROL | u8: 0 the phone does not allow control, 1 it does | source, stream 2 only: after the first CONFIG and on every change |
| 13 | RATE | maxFps u8 (24 to 120), fixed u8 (0 flexible, 1 fixed) | a screen's sink (streams 1, 2 and 5), right after REQUEST and on every change |
| 14 | SOUND | u8. From the source: 0 no sound can be sent, 1 sound can be asked for. From the sink: 1 send sound, 0 stop. Any other value closes the socket | a screen's source (streams 1, 2 and 5), after CONFIG and again on every change; its sink, only after the source said 1 |
| 15 | AUDIO | raw PCM, 48,000 Hz, stereo, signed 16-bit little-endian, interleaved; 4 to 7,680 bytes, a multiple of 4, normally 1,920 (10 ms). No header, no ACK | a screen's source, only while the sink asks for it |
| 16 | MODE | from the sink, 1 byte, the user's choice: 0 laptop only, 1 phone only, 2 duplicate, 3 extend. From the source, 2 bytes: the mode that is true now, then flags: bit 0 waiting for Keep, bit 1 the driver is missing (the mode byte is then 0, nothing is shown and no second screen can start) | both, stream 5 only: the source after CONFIG and on every change; 1 sent again by the sink while the source waits means Keep |
| 18 | LEVEL | kind u8 (0 volume, 1 brightness), value u8 (0 to 100, or 255 from the phone: cannot be changed now) | both, stream 2 only: the phone sends both kinds after CONTROL and on every change; the laptop sends a value to set it, and the phone obeys only while control from the laptop is on |

Records 8 to 12 control the phone from the window that shows its screen. They exist only inside a live screen share the person allowed on the phone, with the paired laptop, never a guest link, and end with the share, the phone's lock and its own switch. The laptop sends nothing before CONTROL 1 and stops at CONTROL 0. A record of these on another stream or with a value out of range closes the socket. Neither end logs, stores or sends on what is typed, clicked or read.

Type 17 is reserved. MODE or LEVEL on another stream, or with another length or value, closes the socket.

### The second screen

Stream 5 is the laptop's second screen: the phone as a monitor, laptop to phone. REQUEST, CONFIG, FRAME, ACK, KEYFRAME, STATE, RATE, SOUND and AUDIO mean what they mean on stream 1, and so does the control link's POINT. The sink also sends ALIVE every second; after 5 seconds without one the laptop removes the monitor. A Windows laptop that can act on MODE names the FEATURES token `display`; without it a phone does not offer the second screen. A Windows laptop names it on every link but remote access, and never to a guest; over Bluetooth it refuses the stream, and the phone shows the tile dimmed.

The laptop always starts in Extend and keeps no mode from an earlier session. Without its display driver it shares nothing: no picture and no viewing bar, only MODE laptop only with flag bit 1, before any CONFIG, and it closes once the sink has, or after 3 seconds. A start Windows refuses ends with STATE 6; it never becomes Duplicate by itself. Duplicate is the laptop's own screen: no extra monitor. In Laptop only there is no extra monitor and no FRAME, and the sink shows a note; a source sends MODE before the first picture of a new mode. A socket that reopens within 5 seconds finds the same monitor; a REQUEST of the other orientation gets a new monitor of that shape, which Windows knows again by its identity. A sink that leaves for good sends MODE 0 before it closes, which takes the monitor away at once.

### Sound

A screen view can carry the source's sound, both ways: the laptop's on stream 1, the phone's on stream 2. Cameras never announce it. Every session starts with it off. A source sends no AUDIO unless the sink asked, and none while its STATE is 2 (blocked) or its laptop is locked; a sink drops AUDIO that arrives just after it asked to stop. The PCM is raw on purpose: 1.5 Mbit/s beside 5 to 30 Mbit/s of video, no codec delay and no dependency; Opus is the way up for slow links. A Windows laptop sends what its default output plays, muted while it does so; a Linux laptop and a Mac never offer sound and never ask for it.

A payload is at most 2,097,152 bytes and a fixed record has exactly its length. An unknown type, a record from the wrong end or a longer one closes the socket. The source of a camera has at most 3 frames unacknowledged, the source of a screen 3 to 12: [Frame rate](#frame-rate). The sink closes after 5 s with no record, and removes the picture at once on STATE 2. `protocol/media-vectors.txt` holds the golden records.

A Windows laptop that is showing a permission prompt sends STATE 2, and names `screen:asking` in TEXT 24 on the control link before it; the TEXT 24 that follows without it says the prompt is gone, and the picture comes back by itself. A locked, switched away or unreadable session is STATE 2 alone.

### Frame rate

A screen's source follows RATE; until one arrives it behaves as for `60, flexible`. It never goes above its own screen's rate, nor what its way of making pictures can hold (30 on Windows without the graphics card's path). A change of rate is a new CONFIG, and the next FRAME is a keyframe.

Flexible, the rate moves between the steps 24, 30, 45, 60, 90 and 120, cut at the cap, which is a step itself, and starts at 60 or the cap. Once a second the source judges from the ACKs. Trouble is more than 10 % of the pictures due not sent because the window was full, a round trip more than 40 ms over the lowest of the last 10 s, or more than 85 % of a picture's time spent making it. A second with fewer than 10 pictures sent and none missed says nothing about the way, as the gaps alone slow the round trips: it is neither calm nor late, and only the time spent making pictures can lower the rate in it. Trouble on the way lowers the bit rate, and two seconds of it at a bit rate low for the rate (a quarter of the highest) goes down a step; work goes down a step at once. 5 calm seconds go up a step; a step up that fails within 5 s doubles that wait, up to 60 s. Fixed, the rate stays and only the bit rate moves; a picture that does not fit is left out, never queued.

The highest bit rate is 12 Mbit/s up to 30 pictures a second, 20 up to 60 and 30 above. In flight are the rate times the round trip and one, at least 3 and at most 12; a round trip far over the lowest shrinks it. The phone takes that number for its screen as a target: a picture over it still leaves, counted as one that did not fit, and is left out only at 12 unacknowledged. After a change the laptop sends the same picture up to 12 times more, which sharpens it; a screen that stays still then sends nothing.

## The laptop's camera

Stream 4 is the laptop's own camera shown on the phone. It runs as stream 1 does: the phone opens the socket and sends REQUEST, the laptop sends CONFIG (at most 1920x1080, 30 a second), FRAME, STATE and ALIVE, and KEYFRAME asks for a key frame. A Windows laptop with a camera names the FEATURES token `lapcam` on a network link while its owner's switch, off by default, is on; Linux and Mac laptops do not offer it. FEATURES is sent again when the switch moves.

The camera is open only while a phone watches and the laptop shows a card saying so. STATE 2 is a locked laptop or a Windows prompt: the camera is closed, and the picture comes back by itself. STATE 4 is Stop on the card, which ends that view only, or the switch being off. STATE 5 is a camera in use, by another program or another phone. STATE 7 is no camera, or one removed; STATE 8 is Windows' camera privacy settings. STATE 3 and 6 are as for stream 1. After any STATE but 1 and 2 the laptop closes the socket.

## Streams the laptop asks for

A laptop starts and stops the phone's screen (stream 2) and camera (stream 3) with TEXT 65 STREAM_ASK: `screen/start`, `screen/stop`, `camera/start/front`, `camera/start/back` or `camera/stop`. The phone answers with TEXT 66 STREAM_STATE, `<screen|camera>/<state>`, on every change: `off`, `asking` (a question or a notification is up on the phone), `starting`, `live`, `denied`, `locked` or `error`. Both are network links only; either is at most 32 bytes, and an unknown value is ignored. The video then crosses on its media socket as above, opened by the phone.

The camera is allowed per laptop, asked on the phone the first time and kept until it is changed or the laptop is forgotten. The screen takes Android's own question every time. Neither starts unless the phone is unlocked with its display on. A lock stops the screen; a camera already running goes on, so a phone on a stand lasts a meeting, but it cannot be turned round or started again while locked, and a link lost for more than 10 s stops it. `protocol/stream-vectors.txt` pins the payloads.

## The direct link

**Not used yet: the message format only. The Windows app has it switched off and the Android app does not yet include the joining code, so neither kind is sent.**

For a big transfer from phone to laptop, a Windows laptop can host a Wi-Fi Direct group and take the second socket over it. Protocol version 6, additive: two TEXT kinds on the control link, and nothing new on the socket. `protocol/direct-vectors.txt` pins the offer and both apps read it.

| Kind | Id | Name | Direction | Payload |
| --- | --- | --- | --- | --- |
| TEXT | 59 | DIRECT_ASK | phone to laptop | empty; sent before a batch over 50 MB, on Android 13 and later, only when the control link is on the Wi-Fi's own subnet (never Bluetooth, USB tethering or a phone hotspot), to a Windows laptop, with Nearby devices already granted (the phone asks for it once, on opening the app, when Bluetooth's permission of the same group is granted) |
| TEXT | 60 | DIRECT_OFFER | laptop to phone | `ssid`, `passphrase`, `ip` and `frequency` joined by line feeds, or empty when it cannot (radio off, Mobile hotspot on, unsupported, asked again within 10 seconds, any error) |

`ssid` is `DIRECT-`, two letters or digits, `-ep` and up to 20 more; `passphrase` is 8 to 63 letters or digits, from a cryptographic random source and new at every start; `ip` is the laptop's private IPv4 address in the group; `frequency` is the group's, in MHz (2412 to 2484 or 5160 to 5885), or an empty line when the laptop does not know it. A phone refuses anything else and takes only an offer it asked for in the last 3 seconds. The passphrase is never logged or stored.

The phone joins the group beside its router Wi-Fi and opens [the second socket](#the-second-socket) to `ip`, on the same port, with the same handshake and encryption; the control link stays on the router. With a frequency the phone searches that channel alone and, when that join fails, once more on every channel; it gives the whole join 20 seconds. No transfer waits: a batch starts on the router at once, and a later file of it opens on the link once that is up. A file already going out moves to the link part way, when at least 30 MB of it are left and the laptop is not sending: between two batches of chunks the phone sends an XFER_CHUNK at offset 2^64-1, waits up to 5 seconds for a PROGRESS naming all it has sent, and only then opens the new socket, so no byte is lost or sent twice. With no offer or no join the file goes the router way, and nothing is shown.

A direct socket that breaks, or has a write blocked for 8 seconds, is left for a transfer socket on the router, and the same file goes on there from the bytes the laptop holds; the control link carries it only when that socket does not open either. So is one that carries less than 3 MB/s after 5 seconds of sending, between two batches of chunks, and it is not asked for again on that connection. A phone whose direct socket broke after XFER_END sends an XFER_CHUNK at offset 2^64-1, which no part can hold, and the END again: the laptop answers with PROGRESS while the file is short, and a Windows or Linux laptop repeats the final answer of the file it last finished.

The laptop hosts one group at a time, for the session that asked, and takes it down when that session ends, when the app quits, and after 30 seconds with no transfer socket. The phone leaves 10 seconds after its batch, and not while the laptop is sending on the group's socket. A file from the laptop goes over that socket when it is already open and never makes the phone start a direct link; the phone neither replaces nor, for being slow, leaves a socket the laptop is sending on. Mac and Linux laptops do not answer, and an older build drops both kinds.

Each end sends what it says about a file on the second socket while one is attached, else on the first; a file may move from one to the other in the middle. A second socket that will not take a write is closed, and the frame goes on the first. A receiver that loses the socket in the middle of a file sends XFER_STATUS PROGRESS with the bytes it holds on the first, and the sender goes back there. A phone does not close a socket it has received a file on: the laptop does, by the 30 second rule.

## Update verification

The apps check for a newer release, and where they can they replace themselves. The signature scheme, the order of checks and what they do and do not protect against are in [UPDATES.md](UPDATES.md). None of it is part of the wire protocol above: it runs between an app and GitHub.

## On a Mac

The protocol is unchanged: the Mac app speaks version 7 and the tables above are the whole of the wire format. What differs is what the Mac does with a frame.

KEY still carries a Windows virtual-key code, and the Mac maps it by position: Win is Command, Ctrl is Control, Alt is Option. The Menu key has no Mac equivalent and is dropped and counted. Mute, volume and the media keys go out as the Mac's own media keys.

| Action | A Mac does |
| --- | --- |
| MUTE_TOGGLE, VOLUME_UP, VOLUME_DOWN, PLAY_PAUSE, NEXT_TRACK, PREVIOUS_TRACK | the Mac's own media key |
| MIC_MUTE_TOGGLE | toggles the default microphone's mute through Core Audio |
| LOCK | Control+Command+Q |
| TASK_VIEW | Mission Control (Control+Up) |
| SHOW_DESKTOP | F11 |
| SEARCH | Spotlight (Command+Space) |
| NOTIFICATIONS | nothing: macOS has no default shortcut, so it is dropped and counted |
| DESKTOP_LEFT, DESKTOP_RIGHT | Control+Left, Control+Right |
| APP_SWITCH_BEGIN | holds Command and presses Tab |
| APP_SWITCH_NEXT, APP_SWITCH_PREVIOUS | Tab, Shift+Tab, only while Command is held |
| APP_SWITCH_END | releases Command |
| ZOOM_RESET | Command+0 |
| BRIGHTNESS_UP, BRIGHTNESS_DOWN | the panel's brightness, plus or minus 10; the brightness key where the panel cannot be read |
| PAD_ATTACH, PAD_DETACH | nothing is plugged in; answered with TEXT 8 `no-driver` |
| CAPTURE_REGION, CAPTURE_SCREEN | Command+Shift+4, Command+Shift+3 |
| CAPTURE_RECORD | Command+Shift+5, which opens the capture toolbar |
| CAPTURE_CANCEL | Escape, only while the crosshair or the toolbar may still be open (8 seconds). Any capture action sent while one may be open presses Escape first, then waits 50 ms. A recording already running is not stopped: Escape does not stop it, and its stop button is in the menu bar |
| macro slots (64 to 95) | the macro in that slot of the Mac's own list, opened through NSWorkspace: a file, folder or web address is opened, and an `.app` is launched with its arguments split on spaces, with no quoting. An empty or missing slot is dropped and counted. Never a shell, and never anything the phone sent |
| ANNOTATE_*, TOOL_*, SIGN_* (40 to 51) | the annotation overlay, as on Windows: a borderless, transparent, click-through window over the primary display only, above full-screen apps and never key or main, so it takes no focus. SIGN_SAVE writes a transparent PNG cropped to the ink to the pasteboard (PNG and TIFF) and to `~/Pictures/Edgepad/signature-<timestamp>.png`, never over an existing file (`-2`, `-3` are added), and answers TEXT 11 |

ZOOM sums wheel units until a whole notch (120) is owed, then presses Command+plus or Command+minus once per notch. These are macOS's default shortcuts: if one was changed or switched off in System Settings > Keyboard > Keyboard Shortcuts, the gesture does whatever that shortcut now does, or nothing.

Controls are as on Windows, with these exceptions. MEDIA_POSITION seeks Music and Spotify through AppleScript, on request and never on the main thread, and the STATE it reports carries the position of those two players; now playing is learned from their distributed notifications, and browsers are not followed on the Mac. None of this has been seen on a Mac. VOLUME and MIC_LEVEL go through Core Audio. BRIGHTNESS and REFRESH_RATE act on the display, and BRIGHTNESS needs a private framework that may be missing; see [ARCHITECTURE.md](ARCHITECTURE.md). The Mac sends TEXT 5 (the macro names) from the list edited under **Macros…** in its menu bar, again whenever that list is saved, and answers TEXT 7 with the icons as TEXT 6 chunks, read from the target or the icon file with NSWorkspace; TEXT 8 is always `no-driver`. PAD_STATE is dropped. PEN, PEN_COLOR, PEN_WIDTH, PEN_OPACITY, PEN_RGB and TEXT 9 `annotate/capture` and TEXT 10 (the primary display in pixels, sent again when the displays change) are live as on Windows. Drawing over other apps should not need Screen Recording permission, since the overlay only draws; that is UNKNOWN until tried on a Mac. STATE for volume, microphone and brightness is sent after the handshake and then whenever a poll, twice a second, finds a change.

## On Linux

The protocol is unchanged: the Linux app speaks version 7 and the tables above are the whole of the wire format. It is the shared C# core with a Linux action table, so everything the Windows app drops and counts, it drops and counts the same way. What differs is what it does with a frame, and what it cannot do. Nothing here has been seen working on a Linux laptop; [LINUX.md](LINUX.md) says how to check each item.

KEY still carries a Windows virtual-key code, and Linux maps it by position to an evdev key: Win is the left Meta key and the Menu key is `KEY_COMPOSE`. Input goes through a uinput keyboard and mouse, so it works the same on Wayland and X11. A KEY for SysRq (the phone's PrtSc) is dropped and counted while Alt is held, since Alt+SysRq+key is the kernel's magic SysRq. ZOOM is Ctrl plus the wheel.

| Action | Linux does |
| --- | --- |
| MUTE_TOGGLE, VOLUME_UP, VOLUME_DOWN | the keyboard's own volume keys, so the desktop's on-screen display shows |
| PLAY_PAUSE, NEXT_TRACK, PREVIOUS_TRACK | the MPRIS player that is playing (else a paused one, else the first); the media key when none exports MPRIS |
| MIC_MUTE_TOGGLE | toggles the default microphone's mute through `wpctl`, else `pactl` |
| LOCK | `loginctl lock-session` |
| TASK_VIEW, SHOW_DESKTOP, SEARCH, NOTIFICATIONS, DESKTOP_LEFT, DESKTOP_RIGHT | the default shortcut of the running desktop, chosen from `XDG_CURRENT_DESKTOP`; GNOME and KDE only, dropped and counted on any other. **Written from memory, unverified** |
| APP_SWITCH_BEGIN, APP_SWITCH_NEXT, APP_SWITCH_PREVIOUS, APP_SWITCH_END | holds Alt and presses Tab; Tab and Shift+Tab only while Alt is held; End releases Alt |
| ZOOM_RESET | Ctrl+0 |
| BRIGHTNESS_UP, BRIGHTNESS_DOWN | the panel's brightness, plus or minus 10, through logind and a `/sys/class/backlight` device; dropped and counted on a laptop with none |
| PAD_ATTACH, PAD_DETACH | plugs in and removes a virtual Xbox 360 controller through uinput; TEXT 8 is `no-driver` when `/dev/uinput` cannot be opened |
| CAPTURE_REGION, CAPTURE_SCREEN | Print, which opens the desktop's own screenshot tool where either is picked; tried on an unknown desktop too |
| CAPTURE_RECORD | the GNOME or KDE recording shortcut; dropped and counted on any other desktop. **Unverified** |
| CAPTURE_CANCEL | Escape, only while the screenshot tool opened by Print may still be open (8 seconds). A capture action sent while it may be open presses Escape first. The recording shortcut opens no overlay and a running recording is never touched |
| macro slots (64 to 95) | the macro in that slot of `~/.config/edgepad/macros.txt`, a text file written by the Macros… editor (and still editable by hand): a web address, folder or non-executable file is opened with `xdg-open`, anything else is run as a program with its arguments split on spaces, never through a shell. An empty or missing slot is dropped and counted. The phone sends only the slot number |
| ANNOTATE_*, TOOL_*, SIGN_* (40 to 51) | best effort, below |

Controls are as on Windows, with these exceptions. VOLUME and MIC_LEVEL go through `wpctl`, else `pactl`, and follow the laptop's own volume within half a second. BRIGHTNESS needs logind and a backlight device; where there is none the dial has nothing to show and the phone is not told one. MEDIA_POSITION reads and seeks through MPRIS, as far as the player reports a position and allows seeking. **REFRESH_RATE is not offered:** Linux has no shared way to switch display modes, so TEXT 4 is an empty list and the dial has nothing to show. TEXT 5 lists the names in `macros.txt` and TEXT 6 is never sent: **there are no macro icons on Linux**, and the phone keeps its labels.

**Annotate is best effort.** Avalonia has only an X11 backend on Linux, so on a Wayland session the overlay is an XWayland window: borderless, topmost, never activated, with an ARGB background and an empty X input shape so clicks pass through. A laptop names `annotate` in TEXT 9 only if the window is an X11 one, a compositor is running and the X server took the input shape; otherwise TEXT 9 is `capture` alone and a phone shows no Annotate tile. If showing the layer fails later, annotate is turned off for the rest of the run and the phone is told. Whether the layer stays above native Wayland windows on GNOME, whether clicks reach the window beneath, and where strokes land under fractional scaling are UNKNOWN. TEXT 10 is the primary display in physical pixels, sent again when Avalonia reports the screens changed. SIGN_SAVE writes a transparent PNG cropped to the ink to `Edgepad/signature-<timestamp>.png` in the Pictures folder (`$XDG_PICTURES_DIR`, else `~/.config/user-dirs.dirs`, else `~/Pictures`), never over an existing file, and puts it on the clipboard as `image/png`; TEXT 11 answers `saved`, `empty` or `failed`.

**Capture is per desktop**, as the table says: Linux has no one screenshot or recording shortcut, so the laptop presses the running desktop's own and the phone cannot tell which. TEXT 9 names `capture` always; whether a given press does anything depends on the desktop.

**The pad is uinput.** The controller is a second virtual device that copies what the kernel's `xpad` driver reports for a wired Xbox 360 pad (USB `045e:028e`), with the sticks, triggers, hat and A, B, X, Y laid out as `xpad` lays them out, so PAD_STATE's `XINPUT_GAMEPAD` fields map onto it directly. There is no rumble. It exists only while the phone has the gamepad open and is destroyed with the session.

**Sessions are the logged-in user's.** Edgepad runs as the user and hangs up on the phone while logind says that user's session is not the one in front, so a fast user switch cannot let the phone type into another user's desktop. STATE for volume, microphone and brightness is sent after the handshake and then whenever a poll, twice a second, finds a change.

## The network link (Wi-Fi and USB)

The same frames run over TCP, inside a link layer of their own called EDGL1. It has its own version byte, `linkVersion` (1), independent of the protocol version above: the protocol version is not part of it, and a change to this layer moves `linkVersion` only. Everything below the frames is EDGL1; `FrameStream` and every frame above it are unchanged. `protocol/link-vectors.txt` holds worked values for every derivation here, written by the core test `LinkVectorsOutput` from the same code the laptop runs (CI uploads it as the `edgepad-link-vectors` artifact). The C#, Kotlin and Swift suites must each reproduce every line of it. It is a cross-check between implementations, not a review of the scheme.

Network listening is off until the laptop's owner turns it on. All crypto is platform crypto: P-256 ECDH, HKDF and HMAC over SHA-256, AES-256-GCM.

### Discovery

The laptop listens on TCP port 47321 by default (configurable) and announces the service `_edgepad._tcp` over mDNS, instance name = the laptop's name, with TXT keys `id` (the laptop id, 32 hex digits), `n` (its name), `v` (the protocol version) and `lv` (the link version). A phone may also be given `host:port` by hand. Over USB tethering the phone probes the tether subnet for the port and asks INFO. The port, service name and TXT keys were chosen here; none was checked against a registry.

### Notation

All multi-byte integers are little-endian unless marked BE. `H` is SHA-256. `pkP` and `pkL` are 65-byte X9.63 uncompressed P-256 points (`04 | X | Y`); a receiver rejects any other length, any other first byte and any point off the curve. `nP` and `nL` are 16 random bytes. `phoneId` and `laptopId` are 16 random bytes, kept per install. A name field is `u8 length | UTF-8`, cut at a character boundary to at most 255 bytes, and always used exactly as sent.

Every cleartext message is `u16 length | body`, the length at most 512; a longer one closes the connection. The raw ECDH secret `Z` is the X coordinate of the shared point. HKDF is RFC 5869 with SHA-256; `Expand(prk, label, n)` takes the label as `info`.

### Modes

A phone opens with `"EDGL" | linkVersion u8 | mode u8`. A laptop that does not speak that link version answers status 2 and closes, without reading further.

| Mode | Name | Purpose |
| --- | --- | --- |
| 0 | INFO | Who is this laptop. No secret. |
| 1 | PAIR | First connection: the owner confirms, both ends keep a key. |
| 2 | RESUME | Every later connection: prove the key, fresh session keys. |
| 3 | QR_PAIR | First connection by QR code: a secret read off the laptop's screen stands in for the typed code (below). |

**INFO.**

```
P->L  "EDGL" lv=1 mode=0
L->P  status=0 | laptopId[16] | protocolVersion u8 | name field        then the laptop closes
```

**PAIR.** The phone commits to its key before it sees the laptop's.

```
P->L  "EDGL" lv=1 mode=1 | phoneId[16] | phone name field | commit[32]
        commit = H("EDGL1 commit" | pkP | nP)
L->P  status=0 | laptopId[16] | laptop name field | pkL[65] | nL[16]
        status 1 = busy or pairing locked, 2 = link version unsupported; either is the whole reply, then the laptop closes
P->L  pkP[65] | nP[16]                      the reveal; the laptop checks it against commit, else closes and counts a failure
        both: Z = ECDH; PRK = HKDF-Extract(salt = th, ikm = Z)
        the phone shows SAS; the laptop shows a prompt and waits for the owner to type it
L->P  tagL[32]                              sent ONLY if the typed digits equal the laptop's own SAS
P->L  tagP[32]                              sent only if tagL verifies
        both: PK = Expand(PRK, "EDGL1 pairing key", 32), stored under the peer's id
```

**RESUME.**

```
P->L  "EDGL" lv=1 mode=2 | phoneId[16] | pkP[65] | nP[16]
L->P  status=0 | pkL[65] | nL[16] | tagL[32]
        status 3 = phone unknown (the whole reply; the phone offers to pair again, never silently)
        PRK = HKDF-Extract(salt = th, ikm = Z | PK)
P->L  tagP[32]
```

After the last message of PAIR or RESUME the same TCP connection carries encrypted records.

### Transcript, code and confirmation

```
th (PAIR)   = H("EDGL1 th" | 0x01 | phoneId | laptopId | phoneNameField | laptopNameField | pkP | nP | pkL | nL)
th (RESUME) = H("EDGL1 th" | 0x02 | phoneId | laptopId | pkP | nP | pkL | nL)          no names travel in a resume
SAS         = ( u32_BE( H("EDGL1 sas" | th)[0..4] ) mod 1_000_000 ) as six decimal digits, zero padded
tagL (PAIR)   = HMAC( Expand(PRK, "EDGL1 confirm laptop", 32), "pair" | th )
tagP (PAIR)   = HMAC( Expand(PRK, "EDGL1 confirm phone", 32),  "pair" | th )
tagL (RESUME) = HMAC( Expand(PRK, "EDGL1 confirm laptop", 32), th )
tagP (RESUME) = HMAC( Expand(PRK, "EDGL1 confirm phone", 32),  th )
```

Both names are in the pairing transcript as sent, so a relay that changes either name changes the code. Every tag, commitment and code is compared in constant time.

### Who types the code

**The phone shows the six digits; the owner types them on the laptop.** The laptop shows "Pair <phone name>?" with a field for the code, a Pair button and a Cancel button. Any device on the network that runs the protocol can work out its own code, but only a person at this laptop can type one, and only the code of the phone in their hand matches this laptop's transcript. The phone sends no value that depends on the digits. The laptop's `tagL` goes out only after the typed digits match, so a phone that receives a valid `tagL` knows the owner typed this phone's code for this transcript. The phone's `tagP` follows, and only when the laptop has verified it does the laptop trust the phone (`TrustStore.Grant`) and store PK. A relay between a phone and a laptop gets the same code on both legs with probability about 2^-20, because the phone's commitment fixes `pkP` and `nP` before the relay sees the laptop's; the owner would then type a code that does not match the laptop's leg.

A rogue device on the network can start a pairing, which makes the laptop show a prompt; it cannot complete it, because the owner cannot read its code. Typing their own phone's code into that prompt fails and counts as a failure.

### Pairing by QR code

A 5.4.0 laptop's tray or menu item "Pair a phone" shows a QR code for two minutes; the phone's Devices › Scan QR reads it. Typing the six digits stays as it was, and a laptop that does not send FEATURE `qrpair` never shows a code. The code is the out-of-band channel the typed digits were: only someone who can see this laptop's screen can read it.

```
edgepad://pair?v=1&i=<laptopId>&s=<secret>&p=<port>&h=<hosts>&n=<name>
  i, s   16 bytes each, base64url without padding. s is a fresh random secret, one per window, dead after one right
         proof, after 2 minutes, when the window closes, or when a new code is shown
  p      the link port, decimal 1..65535
  h      1 to 8 IP literals, comma-joined: dotted-quad IPv4 or IPv6 with no zone; never a name to look up. The
         phone keeps only local ones (IPv4 10/8, 172.16/12, 192.168/16, 169.254/16, 100.64/10; IPv6 fe80::/10,
         fc00::/7) and refuses a code with none, so a crafted code cannot send it to a host on the internet
  n      the laptop's name, UTF-8 in base64url, at most 255 bytes; optional
  A reader ignores a key it does not know and refuses a repeated key, any v but 1, or any field out of shape.
```

`protocol/qr-vectors.txt` pins a code's text both ways and the values below. The exchange is PAIR's with mode 3 (QR_PAIR) and no code to type:

```
P->L  "EDGL" lv=1 mode=3 | phoneId[16] | phone name field | commit[32]
L->P  status=0 | laptopId[16] | laptop name field | pkL[65] | nL[16]
        status 4 = no code showing (used, run out or closed): the whole reply, then the laptop closes
        the phone leaves here, revealing nothing, if laptopId is not the code's i
P->L  pkP[65] | nP[16]
        th (QR) = th (PAIR) with mode byte 0x03; PRK = HKDF-Extract(salt = th, ikm = Z)
P->L  proofP[32]    = HMAC(s, "EDGL1 qr phone" | th)
        the laptop compares in constant time and takes s only on a right proof (it is gone from then);
        a wrong proof, or one of the wrong length, closes and counts a failure, and leaves the code showing
L->P  proofL[32]    = HMAC(s, "EDGL1 qr laptop" | th)
        the phone keeps nothing unless proofL verifies
        both: PK = Expand(PRK, "EDGL1 pairing key", 32), stored and trusted exactly as after PAIR
```

Each proof covers this connection's keys and nonces, so a proof seen on one connection is useless on another. A relay in the middle would need `s` to make either proof on its own legs; `s` is 128 bits and never crosses the network, where the code's six digits were 20. The laptop id in the code is no secret (mDNS announces it); it lets the phone stop early at the wrong laptop, and `proofL` is what proves it reached the right one. The laptop logs neither `s` nor the code's text. The same lock as PAIR applies: one pairing at a time, failures counted the same way.

Unlike a typed code, a code read off the screen pairs with no further step at the laptop: whoever photographs it within its two minutes, before the owner's phone does, pairs instead. The window then closes, and the owner's own scan is told the code is used, which is how they find out.

### Session keys and records

```
kP2L = Expand(PRK, "EDGL1 key p2l", 32)      kL2P = Expand(PRK, "EDGL1 key l2p", 32)      iv = Expand(PRK, "EDGL1 iv", 8)
nonce (12 bytes) = prefix[4] | counter u64 BE        prefix = iv[0..4] phone to laptop, iv[4..8] laptop to phone; counters start at 0
record = u16 length | ciphertext | tag[16]          length = ciphertext + 16; at most 16384 bytes of plaintext per record
AES-256-GCM, 16-byte tag, AAD = the 2 length bytes
```

A record carries any bytes; the frame stream above does not know where one ends. A write over 16384 bytes is split into several records. A length of 16 or less, or over 16384 + 16, is an error. A record that fails its tag, arrives out of order, repeats, or is cut short closes the link for good in both directions; nothing is read or sent after the first failure.

### Limits, timeouts and lockout

The phone has 10 seconds for each message the laptop waits on (the request, the reveal, each confirmation); the owner has 60 seconds on the laptop to type the code. At most 32 connections that have not authenticated are open at once, and at most 2 from any one host, each with a 10 second deadline until the link layer finishes. Only one pairing runs at a time; another is answered with status 1. A pairing that fails (a wrong code typed, a wrong QR proof, a commitment that does not open, a confirmation that does not verify, a point off the curve) counts twice. Five from one host lock that host out of pairing for 5 minutes, doubling with every further five and never more than an hour; a host's count is forgotten an hour after its last failure or lock. Twenty from all hosts together lock pairing for everyone on the same ladder, so a guesser gains nothing from using many addresses; an attempt whose address the laptop does not know counts as four of the twenty. A successful pairing clears the global count and that host's count. So one device on the network that sends garbage locks only itself, and it takes twenty failures, from four or more addresses, to lock everyone out for 5 minutes. The owner cancelling, no code typed in time, a phone that goes silent or never confirms, and the link ending under the prompt do not count toward either lock. A phone that hangs up under the prompt has the prompt withdrawn at once; otherwise the laptop waits the owner's 60 seconds plus 5 seconds of grace for the phone's confirmation, which the phone's own minute can outrun. A host whose prompt is cancelled, times out, or ends any other way short of a wrong code or a pairing is refused for 60 seconds, doubling with each repeat in a row to an hour, and at most 10 such prompts are allowed per hour across all hosts. A phone that goes silent before any prompt is shown is refused the same way, but spends none of the hour's prompts. A successful pairing clears that host's streak. Failures and prompts are counted in memory only. Every attempt uses fresh keys, so an old code is useless.

### Trust

After a pairing the laptop calls `TrustStore.Grant("link:<phoneIdHex>")`, where `<phoneIdHex>` is the phone id as 32 lowercase hex digits. The owner has already consented by typing the code, so the handshake finds the phone trusted. The PIN levels, the lock-out and the hand-off rules use the same `link:<hex>` address and run unchanged inside the encrypted channel. The laptop keeps `pairings.txt` beside the trust file (one line per phone: `idHex<TAB>scheme<TAB>base64<TAB>deviceId<TAB>added<TAB>name`), written through the private-folder helper. The scheme says where PK is: `dpapi` sealed for the Windows account, `keychain` in the Mac user's Keychain, `secretservice` sealed (AES-GCM) under a wrapping key kept in the Linux desktop's Secret Service, `plain` in the base64 column itself. `deviceId` is the phone's TEXT 43 id or empty; `added` is the Unix time in seconds the pairing was made or moved here. 5.2.9's `paired-links.txt` (`idHex<TAB>base64(PK)<TAB>name`) is moved into it on the first start, and deleted only once the new file reads back the same pairings; when that fails, the old file keeps serving. A key that cannot be opened makes that phone pair again, and the laptop says so once. A file that exists and cannot be read refuses every network phone; Bluetooth is unaffected. "Forget trusted phones" also forgets paired links. The phone keeps PK wrapped by a non-exportable Android Keystore key.

### What this does not protect

- Someone who copies PK from a phone or a laptop can impersonate that phone to that laptop. This is the same posture as the existing trust file.
- A device on the same network can open sockets and send pairing requests (rate-limited as above), and can see the phone's and the laptop's names, the laptop's id and its port; mDNS shows the same.
- A passive capture of a whole pairing or resume exchange yields nothing that can be tested offline, and the session keys do not depend on the digits.
- The scheme is implemented three times against shared vectors. No cryptographer has reviewed it, and nothing here claims one has.
- The app's own readout showed a median of about 11 ms there and back over Wi-Fi (5-27 ms) and 7 ms over USB (6-7 ms), on one phone and one laptop (24 December 2026).

## Remote access

Not offered by any released app.

A phone already paired in person can reach its Windows laptop from another network through a relay the owner runs (`relay/README.md`). It is off until the owner types the relay's address into the laptop's **Remote access** field: without one neither side ever connects to it.

- **Address:** `https://host[:port]/key`, the key 32 to 128 characters of `A-Z a-z 0-9 _ -`, at most 200 ASCII bytes. It is a secret: never logged, and stored as the pairing data is (DPAPI on the laptop, the Keystore on the phone).
- **To the phone:** TEXT 62, after TEXT 9 and on every change, on a network link only. Empty deletes the stored address.
- **Meeting:** `relayId = HKDF-SHA256(PK, empty salt, "edgepad relay id v1", 16 bytes)`, `token = HKDF-SHA256(PK, empty salt, "edgepad relay token v1", 32 bytes)`, both lower-case hex, from the pairing key `PK`. Vectors: `protocol/relay-vectors.txt`.
- **Request:** TLS with the certificate and host name checked, then `GET /key/v1/wait` (laptop) or `GET /key/v1/join` (phone) with `Connection: Upgrade`, `Upgrade: edgepad-relay`, `Edgepad-Id`, `Edgepad-Token` and `Edgepad-Kind: main|bulk|media`. Status 101, then one byte `0x01`, then the network link's RESUME.
- **Resume only.** INFO, PAIR and pairing by QR code are answered "unsupported" from the relay. The laptop takes only a RESUME of the pairing it was waiting for. Trust, the PIN, holds and Forget apply as on the home network.
- **The laptop** keeps one `main` wait per paired phone, and `bulk` and `media` waits while that phone's relayed main link lives.
- **The phone** tries the laptop's own addresses first (about 5 s in all with a relay address saved), and the relay only when none becomes a link. It starts nothing new in the background.
- **The Wi-Fi way only.** A chosen connection is kept: a laptop picked over Bluetooth never falls back to the relay; pick its Wi-Fi way to reach it from away.
- **What the relay sees:** a fixed id and token for each pairing and, in the RESUME, the phone's id in clear, so its operator can link visits.

## Remote access (direct)

Specified here, not in a release yet. It replaces the relay above when it ships; until then the relay is unchanged. A paired phone reaches its laptop from another network over a direct WebRTC path. A small signalling server only introduces the two: it carries sealed text and cannot read it, forge it or join the connection.

### Shape

```
Phone -- WSS --> Cloudflare Worker -> Durable Object (one per account) <-- WSS -- laptop (kept open while on)
Phone <== ICE/DTLS/SCTP, STUN only, no TURN ==> laptop
```

Inside each data channel: the unchanged EDGL1 RESUME (fresh ECDH, keyed by the six-digit pairing), then the unchanged Edgepad protocol. The phone creates the data channels, labelled `main`, `bulk` and `media` (reliable, ordered) and later `video` (unordered, 200 ms lifetime). ICE uses both IPv4 and IPv6 candidates from the start; neither family is filtered out. Nothing is relayed: with no direct path the phone says so.

An account is a random 16-byte id and a list of device public keys. There is one account per laptop (the laptop and its phones), no shared account secret, no email and no password. Only the laptop's device key can add a device. A laptop that turns remote access off and on again makes a new account id.

### Keys

| Key | Where | Use |
| --- | --- | --- |
| PK (the pairing key) | both devices only | seals signalling; EDGL1 RESUME |
| Device key, ECDSA P-256, non-exportable | Android Keystore; Windows CNG (`ExportPolicy None`) | signs the server's challenge |
| DTLS certificate | one per connection | its fingerprint travels inside the sealed SDP |

A public key on the wire is 65 bytes `04 || X || Y`. A signature is 64 bytes IEEE P1363 (`r || s`); Android converts from DER. All binary values are base64url without padding. Account, device and session ids are 16 random bytes as 32 lowercase hex digits.

### Server messages

`wss://<host>/v1/a/<accountId>`. `<host>` is compiled into both apps; a laptop can never tell a phone which server to use. Messages are JSON text frames of at most 16,384 bytes. An unknown field or type, a missing field, a binary frame or a message in the wrong state closes the socket. A request with an `Origin` header (a browser) gets HTTP 403. `GET /v1/health` answers `{"data":{"ok":true}}`.

| Direction | Message | Who may send |
| --- | --- | --- |
| S->C | `{"t":"hello","v":1,"nonce":"<32 bytes>"}` | server |
| C->S | `{"t":"create","v":1,"dev":"<id>","pk":"<65 bytes>","sig":"<64 bytes>"}` | anyone, only while the account is empty; the sender becomes `laptop` |
| C->S | `{"t":"auth","v":1,"dev":"<id>","sig":"<64 bytes>"}` | a listed device |
| S->C | `{"t":"ok","devices":[{"dev","role","added","seen","online"}]}` | server: after sign-in, and to the laptop after `add` |
| C->S | `{"t":"add","dev","pk"}` | role `laptop` only |
| C->S | `{"t":"remove","dev"}` | any member; removing the laptop deletes the account |
| C->S | `{"t":"msg","to","sid":"<32 hex>","body":"<base64url, at most 8,192 characters>"}` | a member, only laptop to phone or phone to laptop |
| S->C | `{"t":"msg","from","sid","body"}`, `{"t":"removed","dev"}`, `{"t":"err","code"}` | server |
| C->S | `{"t":"ping"}`, answered `{"t":"pong"}` | any socket; a signed-in client keeps itself alive with it. Exactly these bytes: the server answers without waking |

`role` is `laptop` or `phone`. `added` and `seen` are day numbers (days since 1 January 1970, UTC); `seen` 0 means never signed in. `removed` goes to every signed-in socket.

Error codes: `denied`, `offline`, `full`, `rate`, `update` (a `v` other than 1), `bad` (a key that is not a P-256 point, or a `dev` already listed with another key). Close codes: 4001 replaced, 4400 protocol, 4401 denied, 4408 sign-in time over, 4410 removed, 4429 rate.

The signed text is UTF-8, its parts joined with `\n`:

- `auth`: `edgepad-auth-v1`, host, accountId, dev, nonce
- `create`: `edgepad-create-v1`, host, accountId, dev, nonce, pk

`host` is the URL's host, with the port only when it is not 443. The nonce is 32 random bytes per socket, good for one attempt within 30 s. An unknown account, an unknown device and a bad signature get the same answer.

Server socket states: `NEW` (only `auth` or `create`) -> `AUTHED` -> closed. Account states: `EMPTY` -> `ACTIVE` -> `EMPTY`.

### Sealed signalling

The server can neither read nor forge it.

- `k_p2l = HKDF-SHA256(ikm = PK, salt = empty, info = "edgepad remote signal v1 p2l", 32)`; `k_l2p` the same with `l2p`.
- `body = b64url(nonce12 || AES-256-GCM(k, nonce12, json, aad))`; `aad` is `edgepad-signal-v1`, accountId, from, to, sid joined with `\n`; `nonce12` is random.
- Exchange: phone `{"k":"hello","np"}` -> laptop `{"k":"ready","np","nl"}` -> phone `{"k":"offer","np","nl","sdp"}` -> laptop `{"k":"answer","np","nl","sdp"}`. Refusal: `{"k":"no","np","why":"busy"|"off"}`.
- `np` and `nl` are 16 random bytes. `nl` lives 30 s and accepts one offer. One exchange is pending per phone; a second `hello` within 2 s is ignored. A body that does not decrypt is dropped silently. `sdp` is at most 4,096 bytes. No clocks are compared.
- Both apps are checked against `protocol/remote-vectors.txt`, which also holds the signed texts.
- The SDP is sent once, after ICE gathering completes (no trickle). ICE has 15 s.

Phone states: `Idle` -> `Signing in` -> `Hello sent` -> `Offer sent` -> `Channel open` (the WebSocket closes) -> `Connected` -> `Idle`. Failures: `NoDirectPath` (ICE failed or 15 s), `LaptopOffline` (`err offline`), `Removed` (`denied` or `removed`), `Busy`.

Laptop states: `Off` -> `Connecting` -> `Online`; per phone `Idle` -> `Ready` -> `Answering` -> `Connected`. It reconnects after 2 s, doubling to 60 s, and pings every 60 s. After 3 `denied` in a row it stops and shows "Set up again".

### Joining

Only over the existing encrypted network link (Wi-Fi or USB), never over a remote one.

- TEXT 69 `REMOTE_JOIN`, laptop to phone: `1\n<accountId>\n<laptopDev>`. Empty means off for this phone, which deletes its record and device key.
- TEXT 70 `REMOTE_JOINED`, phone to laptop: `<accountId>\n<phoneDev>\n<pk>`, or `no\n<accountId>`.
- The laptop sends 69 only to a phone the owner ticked, never to a guest or a player-2-only phone. A Bluetooth-only phone has no PK and cannot be ticked.
- The phone asks once ("Reach <laptop> from away?"). An account id it already stored is answered at once.
- The laptop's own list is the truth. It sends `add` for a listed phone the server lacks only until the server has listed it once; after that, missing on the server means deleted locally. It removes server devices that are not on its list.

### A remote session

- The laptop needs a PIN to turn remote access on, and every remote session asks for it, at any security level. The existing lock-out applies.
- A remote link never raises "Trust this phone?": a phone that is not trusted, or is player-2-only, is refused before the handshake.
- Remote `bulk` and `media` channels attach only to a remote session, never to a local one.
- Pairing over the internet is impossible: a channel is only ever answered with RESUME.
- Both sides show that the session is from away, and one tap on either ends it.

### Limits

- One laptop and six phones per account.
- One socket per device; the newest wins.
- Four sockets that have not signed in. When another arrives, those older than 10 s are closed, and then the oldest while four remain.
- A message is at most 16,384 bytes.
- Each socket has a token bucket of 20, refilled at 0.5 a second. A message over it is dropped with `rate`; the third closes the socket.
- 30 connections a minute from one IPv4 address or one IPv6 /64.
- The server runs on Cloudflare's free plan. Over its daily quota requests fail until 00:00 UTC, with no bill. Anyone can create an account, so a flood can use up the day. Local use (Wi-Fi, USB, Bluetooth) is not affected.

### Stored and deleted

The server keeps one record per account: the account id and, per device, its random id, role, public key, day added and day last seen. No names, email, IP address, offers, logs or analytics. The rate limiter holds an IP address for about a minute, and Cloudflare's own network still processes IP addresses. Removing a device deletes its entry at once; removing the laptop deletes the account. An account nobody has signed in to for 365 days is deleted without notice, because no contact details are held.

## Dashboard widgets and screens

The trackpad widgets and the System and AI screens show data from the laptop. None of it is a new frame type. It uses CONTROL 12 (what the phone draws), TEXT 27 to 37 (the data), BLOB kind 6 (approvals) and FEATURE tokens. A build that does not know an id drops and counts it.

**The watch.** The phone sends DASH_WATCH (CONTROL 12), a bitmask of what it draws now:

| Bit | Value | Drawn on the phone |
| --- | --- | --- |
| 0 | 1 | widgets that need system numbers: CPU, RAM, GPU, network |
| 1 | 2 | the System screen |
| 2 | 4 | reserved (was the weather widget, removed in 5.2.5) |
| 3 | 8 | an AI widget or the AI screen |
| 4 | 16 | reserved (was the GitHub screen, removed in 5.2.5) |
| 5 | 32 | the Network page, which no phone sends since 5.4.1 (Stats is one page); a laptop still answers it with NET_INFO, and STATS carrying only the gateway ping and loss (every other field -1) unless bit 0 or 1 is also set |

Values are 0 to 63; larger values are dropped and counted. The mask is forgotten when the session ends. With no bit set the laptop sends no dashboard data, and it never samples, reads usage files or polls on its own.

**The data.** Each kind is UTF-8, at most 255 bytes, never split inside a character.

- TEXT 27 STATS, laptop to phone: `cpu/ram/gpu/vram/down/up/ping/loss/ctemp/gtemp/gpower`. Percents 0 to 100, down and up in KiB/s, ping in ms, loss in percent, temperatures in C, gpower in W; -1 is unknown. Sent once a second while bit 0 or bit 1 is set, and not re-sent when identical.
- TEXT 28 STATS_INFO, laptop to phone: `cpuName|ramMiB|gpuName|vramMiB|netName`, names Clean(30). Sent when the watch starts and when it changes.
- TEXT 29 DISKS, laptop to phone: `label:usedPct:totalGiB:freeGiB` entries joined by `|`, label Clean(16), at most 6 disks. Sent while bit 1 is set, re-read every 10 seconds, and only when changed.
- TEXT 30 SESSIONS, laptop to phone: `agent:state:ctx:title` entries joined by `|`, `ctx` the session's context-window fill 0 to 100 (-1 unknown, any other number is read as -1), title Clean(24), newest first, at most 8. Empty means none. Sent on change, whatever the watch. An entry with fewer than four fields or a `ctx` that is not an integer is dropped.
- TEXT 31 PERM_ANSWER, phone to laptop: exactly `id/a` or `id/d`, where id is 12 lowercase hex digits. Anything else, or an unknown or already answered id, is dropped and counted.
- TEXT 32 PERM_GONE, laptop to phone: `id` of an approval answered elsewhere, timed out, or whose request died. The phone dismisses that sheet.
- TEXT 33 LIMITS, laptop to phone: `agent:window:pct:resetAtMin:measuredAtMin` entries joined by `|`. Sent on change, and as a snapshot when bit 3 is set. Absent windows are simply absent.
- TEXT 34 SPEND, laptop to phone: `agent/measuredAtMin/tokToday/centsToday/tok7d/cents7d/tok30d/cents30d/unpriced` entries joined by `|`, integers, nine fields. Today is the local day; 7d and 30d are the last 7 and 30 local days with today counted. Nothing longer is sent, because Claude Code deletes its own history after about 30 days, so a longer total would count only what survives. Tokens are uncached input plus output. Cents are estimates at API list prices; `unpriced` is 1 when some tokens had no price, so the cents are a lower bound. Sent on change, and as a snapshot when bit 3 is set. An entry with another number of fields is dropped.
- TEXT 35 is reserved (was WEATHER, removed in 5.2.5). A build that receives it drops and counts it.
- TEXT 36 NET_INFO, laptop to phone: `kind|band|linkMbps|signalPct|localIp|gateway`. `kind` is `wifi`, `ethernet`, `cellular`, `other` or `none`; `band` is `2.4`, `5`, `6` or `?`; `linkMbps` and `signalPct` (0 to 100) are -1 when unknown (Windows never reports a signal); the two addresses are IPv4 text, Clean(15), empty when none. There is no field for a network name or a hardware address. Sent while bit 5 is set, at most once a second, and only when the text changed.
- TEXT 37 SPEED_RESULT, laptop to phone: `state|downKbps|upKbps|latencyMs|jitterMs|atUnixMin|bytes`. `state` is `running`, `done`, `failed`, `cancelled` or `capped` (a byte cap ended it); the speeds are in Kbit/s and the times in ms, -1 unknown; `atUnixMin` is when the test began, in UTC minutes since the Unix epoch; `bytes` is what the test actually moved, download plus upload (0 while it starts), which the phone shows as the data used; one test moves at most 35000000. The laptop sends it when a test starts, when it ends, and again to a phone that starts watching bit 5 while it holds a result. The test runs only after CONTROL 14 SPEED_TEST is 1, one at a time, against `speed.cloudflare.com` over HTTPS and nowhere else, and stops at about 10 seconds per direction or 25 MB down and 10 MB up, whichever comes first. Latency is the median of ten empty downloads, jitter the mean absolute difference of consecutive ones.
- TEXT 38 is reserved (was GIT_OPEN, removed in 5.2.5). A build that receives it drops and counts it.

**Tokens.** AGENT is `claude`, `codex`, `gemini` or `opencode`. SESSION_STATE is `busy`, `wait` or `idle`. CI is `ok`, `fail`, `pending` or `none`. An unknown token drops its entry.

**Limit windows.** The window field is one of three forms:

- decimal minutes of the limit's window: 300 is 5 hours, 10080 a week, 43200 thirty days; any value from 1 to 525600;
- `ctx`, the context window;
- `~` and a name, Clean(16), for a limit with no duration, such as `~spend_limit`.

Any other window drops that entry. pct is 0 to 100, floats rounded and clamped. Both times are UTC minutes since the Unix epoch, -1 when unknown. The phone works out "resets in" and "updated ago" when it draws.

**Clean.** Clean(n) turns control characters, tab, `|`, `/`, `:`, and the bidi and zero-width characters into a space. It collapses runs of spaces, trims, and cuts to n code points, never inside a surrogate pair. Approval text is cleaned differently: line feeds and tabs are kept, and bidi and zero-width characters are shown as `<U+XXXX>`.

**Developer mode.** CONTROL 13 (DEVELOPER) is 1 or 0, phone to laptop; anything else is dropped and counted. The laptop keeps the value across sessions (unlike NOTIFY) and can change it from its own tray too; either way it re-sends TEXT 9 so the phone follows. The phone never sends it on connect: the laptop is the truth, shown as FEATURE `developer`. Off hides and stops advertising `claude`, `codex` and `github`, and closes the hook channel, so approvals go back to the agent's own prompt. It never deletes a connection, plugin or sign-in.

**Providers.** The AI tools (`claude`, `codex`, `gemini`, `opencode`) are listed once, in display order, as the PROVIDER rows of protocol/actions.txt; each laptop's DevProviders holds the same list and no screen hard-codes it. A tool is named in TEXT 9 by the FEATURE token of the same name. Only `claude` and `codex` have readable local limits. Approvals stay Claude and Codex only. A phone drops an agent or feature token it does not know.

**Features.** TEXT 9 also names `gemini` and `opencode` on the same terms as `claude`: only while that provider is connected on the laptop and developer mode is on. TEXT 9 names `stats`, `netinfo` (while the laptop can read its network too), `claude` and `codex` only while that Integrations switch on the laptop is on and usable. `claude` and `codex` also need developer mode (`developer` is named while it is on). Empty states use TEXT 24 with these reasons: `stats:off` (the switch is off on the laptop, so the phone says where to turn it on; added in 6.0.0, and sent again, empty too, when the switch moves), `clipboard:off`, `notify:off`, `phonenotify:off` and `lapcam:off` (that laptop switch is off; `lapcam` on Windows, `notify` on Windows and Linux), `screen:off` (Windows' **Let phones see this screen**; `screen` is then not named), `claude:off` and `codex:off` (developer mode or that tool's switch is off), `stats:unsupported`, `claude:no-tool`, `codex:no-tool` and `codex:unsupported` (Codex too old). The tokens `weather`, `github`, `gitlab`, `gitea`, `bitbucket` and `gitee` are reserved, removed in 5.2.5; a build that reads one ignores it.

**Approvals.** BLOB 6 carries the ask to every linked phone with the feature. Its body is the agent, the tool name (1 to 24 of `A-Za-z0-9_.-`) and the text, joined by line feeds, at most 4096 bytes. Over that cap the laptop sends `f` 0 and an empty text. The first valid TEXT 31 answer wins. TEXT 32 tells the other phones it was answered elsewhere. Nothing from the phone changes the approval except its `id/a` or `id/d`.

## Local hook channel

This channel is on the laptop only. The plugin's hooks run the Edgepad app itself as `"<app>" --hook <claude|codex> <perm|session|usage>` (no Node or other runtime is needed); that short-lived process hands the agent event to the running app, and the running app answers approvals. It is not the phone link, and the phone never uses it.

- **Transport.** Windows: the named pipe `\\.\pipe\edgepad-hook-<first 16 hex digits of SHA-256 of the user SID>`, with `PipeOptions.CurrentUserOnly` and an explicit ACL for the current user only that denies network access. Linux and macOS: a Unix socket `hook.sock` in a folder the app creates with mode 0700 (Linux `$XDG_RUNTIME_DIR/edgepad/`, with no `/tmp` fallback; macOS `$TMPDIR/edgepad/`). The socket is mode 0600. Owner and mode are checked before bind, and the peer user ID is checked against the app's own before anything is read.
- **Discovery.** A file `hook.json`: `{"v":1,"endpoint":"...","token":"<32 random bytes, base64url>","pid":N}`. Windows: `%LOCALAPPDATA%\Edgepad\hook.json`. macOS: `~/Library/Application Support/Edgepad/hook.json`. Linux: `$XDG_RUNTIME_DIR/edgepad/hook.json`. Mode 0600, or a user-only ACL. The token is new at every app start and whenever an integration is switched on. The app deletes the file on exit and when both agents are disconnected. A client refuses a file the caller does not own, or that group or others can read.
- **Request.** One connection and one JSON line of at most 64 KiB: `{"v":1,"token":"...","agent":"claude|codex","kind":"perm|session|usage|spend","d":{...}}`. The server waits at most 2 seconds for it. The reply for `perm` is one line, `{"v":1,"decision":"allow|deny|defer"}`. Other kinds get `{"v":1,"ok":true}`, and their clients do not wait for it. Malformed input, an unknown kind or agent, or a wrong token closes the connection with no reply.
- **Server limits.** The token is compared in constant time. At most 8 connections and 8 pending approvals at once; an excess ask is deferred. At most 20 asks a minute. JSON depth at most 8. Every string is capped and cleaned before use. No field reaches a process, a file path or a format string. `deny` carries a fixed message. Tool input, commands and text are never logged, only the agent, the kind and the id.
- **Approval flow.** If the integration is off, no phone is linked, or no linked phone has the feature, the answer is `defer` at once and the agent shows its normal prompt. Otherwise BLOB 6 goes to each linked phone, and the first valid TEXT 31 wins. No answer within 30 seconds is `defer`. If the agent closes first, because the owner answered in the terminal, the app sends TEXT 32. A pending approval shows that session as `wait` in SESSIONS.
- **What an approval shows.** Only a whitelisted field: Bash's command, the file of Edit, Write, MultiEdit, Read or NotebookEdit, WebFetch's URL; for Codex the first of command, file and URL. A tool with none of these, or an empty one, is `defer` at once without asking the phone. A Codex array command is joined with spaces, an element that is empty or holds any character outside `A-Za-z0-9_@%+=:,./-` written in POSIX single quotes (each `'` as `'\''`). Control characters other than line feed and tab, and every format character, show as `<U+XXXX>`; nothing is deleted. BLOB 6 is complete (label flag 1, Allow offered) only when no field was cut on the way (the hook client marks a cut with `"truncated":true` in `d`), and both the raw text and the cleaned body fit 4096 bytes with the agent and tool lines. Otherwise the phone offers Deny only. When Claude Code asks to run Bash outside its sandbox, the hook client may add the optional flag `"unsandboxed":true` to `d`, and the approval then says so.
- **Codex on Windows.** Codex runs the hook command through a shell Edgepad cannot know, and a quoted program path followed by arguments breaks PowerShell. The app stamps its path without quotes (its 8.3 short form when the path has spaces) when that path holds only letters, digits and `\ : . _ - ~`, and quoted otherwise. Approvals from Codex on Windows still need a test on a real device. If the command fails, Codex shows its own prompt in the terminal, so the failure is safe.
- **Agent side.** The hook command reads the hook JSON on stdin (perm, session; at most 1 MiB) or as its next argument (usage), connects within 2 seconds and waits at most 35 seconds for a perm decision. It prints a decision only for PermissionRequest. For every other event it prints nothing, because stdout from SessionStart or UserPromptSubmit can be added to the model's context. It always exits 0, since exit 2 would block or change a tool. Every hook but PermissionRequest is declared `"async": true` in both plugins, so Claude Code and Codex never wait for the app to start on a prompt, a reply or a session event; only an approval, which the person is reading anyway, is waited on.
- **Claude spend.** The running app reads token totals from Claude Code's own transcripts (`projects/**/*.jsonl` under `CLAUDE_CONFIG_DIR` or `~/.claude`) while a phone watches the AI screen or widget, so no hook carries spend. Each transcript written in the last 40 days is read once and cached by size and modification time, keeping the responses of the last 30 days by message id; older transcripts are never read. Codex rollouts of the last 30 days are cached per file the same way. The `spend` kind stays accepted for plugin copies stamped before 5.0.0; an `all` period in it is ignored.
- **Session context.** The `usage` kind may carry `cwd`, the folder of the Claude Code session that reports; the app attaches the `context.percent` to the newest session of that folder and keeps the folder on the laptop. The context fill is not a limit window and is no longer sent as `ctx` in LIMITS. Codex's fill is the last `token_count`'s `last_token_usage.total_tokens` over `model_context_window` in that session's rollout.
- **Threat model.** The channel protects against other user accounts and against processes that do not run as the owner. It does NOT protect against malware running as the same user. Such code can read `hook.json` and use the channel. It still cannot allow an approval: only a linked phone's TEXT 31 does that.

## Versions

| Version | Release | Change |
| --- | --- | --- |
| 1 | 0.1.0 | HELLO through STATE; TEXT kinds 0 and 1 arrived in 0.2.0 without a bump |
| 2 | 0.3.0 | TEXT kind 2; a mismatch is refused with the laptop's version |
| 3 | 0.6.0 | TEXT kind 3; actions 31 to 34 arrived in 0.5.0, CONTROL 4, TEXT 4 and 5 and the macro block in 1.1.0, and TEXT 6 and 7 in 2.3.0 |
| 4 | 3.0.0 | PAD_STATE, a new frame type; actions 35 and 36 and TEXT 8 came with it and would not have needed one |
| 5 | 4.0.0 | PIN_REQUEST and PIN_ANSWER, PEN, and FILE_BEGIN, FILE_CHUNK, FILE_END and FILE_RESULT, all new frame types; actions 40 to 55, CONTROL 5 and 6 and TEXT 9 to 12 came with them and would not have needed a bump |
| 6 | 5.0.0 | BULK_HELLO and XFER_BEGIN, XFER_CHUNK, XFER_END and XFER_STATUS, all new frame types (XFER_STATUS 8 PAUSED and 9 RESUME are new statuses in the same release); ACTION 37 and 60 to 62, CONTROL 10 and 11, TEXT 21 to 26 and BLOB kinds 4 and 5 came with them and would not have needed a bump; CONTROL 12 to 14, TEXT 27 to 38, BLOB kinds 6 and 7 (kind 7 is GIT, once GITHUB) and the dashboard FEATURE tokens are new ids in the same release and would not have needed a bump either |
| 7 | 6.0.0 | MEDIA_HELLO and POINT, new frame types, and the media sockets; TEXT 62 and 63 and the `screen`, `pscreen` and `cam` FEATURE tokens are new ids in the same release |

Version 4 was a new frame type. PAD_STATE's type byte `0x23` is
the whole reason: an unknown type closes the connection, so a v3 laptop meeting a v4 phone's PAD_STATE would
hang up mid-session instead of ignoring a feature it does not have. Refusing at the handshake turns that into
a message about which side needs updating. The rest of the gamepad rode along free — PAD_ATTACH, PAD_DETACH
and TEXT 8 are new ids in tables that already existed, and an older build drops and counts them.

Version 5 is the same kind of move, made for new frame types: PIN_REQUEST (`0x03`), PIN_ANSWER (`0x04`), PEN (`0x24`) and the four file frames (`0x50` to `0x53`). A v4 phone meeting a PIN_REQUEST would hang up mid-handshake instead of saying which side is old, and a v4 laptop meeting a PEN would close the link mid-session. From version 5 a v4 peer is refused at HELLO exactly as before: the laptop answers with its own version, then closes. Everything else in 4.0.0 (actions 40 to 55, CONTROL 5 and 6, TEXT 9 to 12, the Linux app) is a new id in a table that already existed, so an older build drops and counts it. Because 4.0.0 is the first release at version 5, a frame added while it was being built was still "version 5": every half in a build comes from one commit. PEN_WIDTH (CONTROL 8), PEN_OPACITY (CONTROL 9) and PEN_RGB (TEXT 17) are new ids in tables that already existed too, so they cost no version: a laptop without them drops and counts them and draws the strokes as it always did.

The blob frames (`0x54` to `0x56`) are new frame types too, and the version stayed 5 because version 5 had not shipped yet: they belong to the same unreleased step as the file frames. CONTROL 7, ACTION 56 and 57 and TEXT 13 to 15 are new ids in existing tables and would not have needed a bump.

Version 6 is the same kind of move again, for the five new frame types `0x05` and `0x57` to `0x5A`. A version 5 laptop meeting an XFER_BEGIN would close the link mid-session, and a version 5 laptop meeting a BULK_HELLO would find no HELLO, so the handshake refuses the mismatch instead: a version 6 phone and a version 5 laptop, or a version 5 phone and a version 6 laptop, answer each other with their own version and close, and both halves of a release must be installed together. The new actions, controls, TEXT kinds and blob kinds are new ids in tables that already existed and cost no version on their own. The Android app, the three laptop apps and the fixtures in `protocol/frames.txt` and `protocol/actions.txt` all move to 6 in the same release.

Version 7 is the same move for MEDIA_HELLO (`0x06`) and POINT (`0x14`): a version 6 laptop meeting either would close the link, so a 6.x half and a 5.x half refuse each other at HELLO.

The refresh-rate dial and the macro buttons both arrived in 1.1.0 **without** a bump, which is the rule
working rather than being broken. An unknown action, control or text kind is dropped and counted, so a
build that predates them meets them by ignoring them. Only a new frame **type** forces a version, because
an unknown type closes the connection. From 1.0 this number moves only in a major release.

The rule from version 2 on: any change to what a frame means, or a new frame type, bumps the version on both sides in the same commit and adds a fixture line.
