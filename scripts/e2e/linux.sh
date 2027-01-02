#!/usr/bin/env bash
# Linux end to end: Android emulator phone + the Linux laptop app under Xvfb.
#   A  pair with the released OLD_VERSION   B  upgrade to this branch, pairing survives
#   C  fresh pairing on this branch         D  media card: phone tap flips the player's own PlaybackStatus
# Run from the repo root. Needs env GH_TOKEN and OLD_VERSION. Every check writes one line to e2e-out/summary.txt.
# EMU_API picks the phone's Android (default 34). Below 29 (Android 10) OLD_VERSION's phone app cannot install, so A and
# B are recorded as SKIP and C starts from nothing.
# A failed check never stops a later phase that can still run; the exit status is non-zero if any check is FAIL.
set -euo pipefail

OUT="$PWD/e2e-out"
export OUT
mkdir -p "$OUT"
: >"$OUT/summary.txt"
REPO_ROOT="$PWD"
# shellcheck source=scripts/e2e/android.sh
. "$REPO_ROOT/scripts/e2e/android.sh"

OLD_VERSION="${OLD_VERSION:?OLD_VERSION is required}"
RT="${RUNNER_TEMP:-$(mktemp -d)}"
LINK_PORT=47321
EMU_API="${EMU_API:-34}"
IMAGE="system-images;android-$EMU_API;google_apis;x86_64"
OLD_RUNS=1
[ "$EMU_API" -ge 29 ] || OLD_RUNS=0
OLD_SKIP="OLD_VERSION's phone app needs Android 10, this emulator runs API $EMU_API"

# The app gets its own home so it starts as a first run. Only the app runs with it: gradle, dotnet and the
# emulator keep the real HOME for their caches.
E2E_HOME="$RT/home"
E2E_CONFIG="$E2E_HOME/.config"
E2E_CACHE="$E2E_HOME/.cache"
E2E_DATA="$E2E_HOME/.local/share"
CFG="$E2E_CONFIG/edgepad"
LOG="$E2E_DATA/Edgepad/edgepad.log"
KEYS="$RT/keys.txt" # pairing keys seen while redacting; outside e2e-out, only used to prove none leaked

# The protocol versions of the two builds decide phase A. The same: the new phone pairs with the old laptop. Different,
# which connects nothing: the old phone pairs with the old laptop, the new phone is refused by it, and phase B upgrades
# the laptop too.
protocol_of() { sed -nE 's/.*byte Version = ([0-9]+);.*/\1/p'; }
PROTOCOL_FILE=shared/Edgepad.Core/Protocol/ProtocolConstants.cs
NEW_PROTOCOL="$(protocol_of <"$PROTOCOL_FILE")"
OLD_PROTOCOL="$(gh api -H "Accept: application/vnd.github.raw+json" \
  "repos/akshit-bansal11/edgepad/contents/$PROTOCOL_FILE?ref=v$OLD_VERSION" | protocol_of)"
[ -n "$NEW_PROTOCOL" ] && [ -n "$OLD_PROTOCOL" ] || { echo "FAIL protocol-versions: could not read them" >>"$OUT/summary.txt"; exit 1; }

APP_PID=""
XVFB_PID=""
WM_PID=""
MPV_PID=""
KEYRING_PID=""
KEYRING=0
EMU_SETUP_PID=""
HAVE_NEW=0
HAVE_OLD=0
HAVE_PHONE=0
PAIRING_BLOCKED=0
FINISHED=0

app() {
  env HOME="$E2E_HOME" XDG_CONFIG_HOME="$E2E_CONFIG" XDG_CACHE_HOME="$E2E_CACHE" XDG_DATA_HOME="$E2E_DATA" "$@"
}

start_app() { # <binary> <out file>
  # exec: a backgrounded shell function is a subshell, and killing that would leave the app (and its
  # single-instance lock) alive, so the next build would exit with "another copy is running".
  (exec env HOME="$E2E_HOME" XDG_CONFIG_HOME="$E2E_CONFIG" XDG_CACHE_HOME="$E2E_CACHE" \
    XDG_DATA_HOME="$E2E_DATA" "$1") >"$2" 2>&1 &
  APP_PID=$!
}

# stop_app: SIGTERM, up to 15 s for exit, then SIGKILL. The lock is a file held open by the process, so
# the process being gone is the lock being free.
stop_app() {
  [ -n "$APP_PID" ] || return 0
  kill -TERM "$APP_PID" 2>/dev/null || true
  local i
  for i in $(seq 1 15); do
    kill -0 "$APP_PID" 2>/dev/null || break
    sleep 1
  done
  kill -KILL "$APP_PID" 2>/dev/null || true
  wait "$APP_PID" 2>/dev/null || true
  APP_PID=""
  for i in $(seq 1 15); do
    pgrep -x -f "$RT/(old|new)/.*" >/dev/null 2>&1 || break
    sleep 1
  done
}

log_size() {
  if [ -f "$LOG" ]; then wc -c <"$LOG"; else echo 0; fi
}

log_since() { # <offset>: the log from a recorded byte offset, so phases never read each other's lines
  [ -f "$LOG" ] || return 0
  tail -c +$(($1 + 1)) "$LOG" 2>/dev/null || true
}

# wait_log <offset> <ERE> <timeout s> <label>: bounded; on timeout keep the log tail and the phone's screen.
wait_log() {
  local off="$1" pat="$2" secs="$3" label="$4" i
  for i in $(seq 1 "$secs"); do
    # A here-string, not a pipe: with pipefail, grep -q quitting early can fail the writer.
    if grep -qE "$pat" <<<"$(log_since "$off")"; then return 0; fi
    sleep 1
  done
  log_since "$off" | tail -n 60 >"$OUT/logtail-$label.txt" || true
  diag "$label"
  return 1
}

wait_until() { # <timeout s> <command...>
  local secs="$1" i
  shift
  for i in $(seq 1 "$secs"); do
    if "$@" >/dev/null 2>&1; then return 0; fi
    sleep 1
  done
  return 1
}

listening() { ss -ltn | grep -q ":$LINK_PORT "; }

# copy_config_redacted <dest>: only known files; the key column of both pairing formats is never copied.
copy_config_redacted() {
  mkdir -p "$1"
  local f
  for f in network.txt clipboard.txt updates.txt; do
    if [ -f "$CFG/$f" ]; then cp "$CFG/$f" "$1/$f"; fi
  done
  if [ -f "$CFG/paired-links.txt" ]; then # idHex TAB base64(key) TAB name
    { cut -f2 "$CFG/paired-links.txt" | grep -v "^$" >>"$KEYS"; } || true
    awk -F'\t' -v OFS='\t' '{ $2 = "<redacted>"; print }' "$CFG/paired-links.txt" >"$1/paired-links.txt"
  fi
  if [ -f "$CFG/pairings.txt" ]; then # idHex scheme base64 deviceId added name
    { cut -f3 "$CFG/pairings.txt" | grep -v "^$" >>"$KEYS"; } || true
    awk -F'\t' -v OFS='\t' '{ $3 = "<redacted>"; print }' "$CFG/pairings.txt" >"$1/pairings.txt"
  fi
}

seed_config() {
  rm -rf "$CFG"
  mkdir -p -m 0700 "$CFG"
  printf 'enabled=1\nport=%s\n' "$LINK_PORT" >"$CFG/network.txt"
  printf 'off\n' >"$CFG/clipboard.txt"
  printf 'enabled=0\n' >"$CFG/updates.txt"
}

# wait_laptop_up: tray or fallback window, then the listener (no log line exists for the listener).
wait_laptop_up() { # <label>
  if ! wait_until 60 listening; then
    tail -n 60 "$LOG" >"$OUT/logtail-$1.txt" 2>/dev/null || true
    ss -ltn >"$OUT/ss-$1.txt" 2>&1 || true
    return 1
  fi
}

phone_grant() {
  adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
}

phone_launch() {
  adb shell am start -n "$PKG/.MainActivity" >/dev/null
}

# add_by_address <phase>: from the connection picker, add the laptop by the host's address and connect.
add_by_address() {
  local ph="$1"
  tap_text "More ways to connect" "$ph-more-ways" ||
    { rec FAIL "$ph-add-by-address" "More ways to connect not found"; return 1; }
  tap_text "Add by address" "$ph-add-by-address" ||
    { rec FAIL "$ph-add-by-address" "Add by address not found"; return 1; }
  tap_edit "$ph-address-field" || { rec FAIL "$ph-add-by-address" "address field not found"; return 1; }
  type_address 10.0.2.2
  # Below Android 10 the system writes a dialog's buttons in capitals, and uiautomator reads them so.
  local connect=Connect
  [ "$EMU_API" -ge 29 ] || connect=CONNECT
  tap_text "$connect" "$ph-connect" || { rec FAIL "$ph-add-by-address" "Connect button not found"; return 1; }
  rec PASS "$ph-add-by-address"
}

# refused_for_version <phase> <log offset>: across a protocol change the laptop must refuse, and the phone must say which
# half to update and go on saying it.
refused_for_version() {
  local ph="$1" off="$2"
  if wait_log "$off" "Refused link:.*speaks protocol $NEW_PROTOCOL, this laptop $OLD_PROTOCOL" 30 "$ph-refused"; then
    rec PASS "$ph-refused"
  else
    rec FAIL "$ph-refused" "no refusal for protocol $NEW_PROTOCOL in the laptop log in 30 s"
    return 1
  fi
  sleep 5 # the list is drawn again in this time; the sentence must survive it
  if dump | grep -q "is older than this app. Update Edgepad on the laptop"; then rec PASS "$ph-mismatch-message"; else
    diag "$ph-mismatch-message"
    rec FAIL "$ph-mismatch-message" "the phone does not say which half to update (see ui-$ph-mismatch-message.xml)"
  fi
}

# pair_flow <phase> <log offset>: add by address on the phone, type the phone's code on the laptop, confirm.
# Records <phase>-pair-code, <phase>-paired, <phase>-connected. Returns 1 when the phase cannot go on.
pair_flow() {
  local ph="$1" off="$2" code win
  phone_launch
  sleep 3
  diag "$ph-launch" # first-run screens, if any, show up here
  pass_first_run "$ph" ||
    { rec FAIL "$ph-add-by-address" "stuck before the picker (see ui-$ph-first-run.xml)"; return 1; }
  add_by_address "$ph" || return 1

  code=""
  for _ in $(seq 1 30); do
    code="$(code_from_dump)"
    [ -n "$code" ] && break
    sleep 1
  done
  if [ -z "$code" ]; then
    diag "$ph-pairing-code"
    rec FAIL pairing-code "uiautomator returned no content-desc on the FLAG_SECURE screen (see ui-$ph-pairing-code.xml)"
    PAIRING_BLOCKED=1
    return 1
  fi
  rec PASS "$ph-pair-code"

  win="$(timeout 30 xdotool search --sync --name "Pair a phone" 2>/dev/null | head -1 || true)"
  if [ -z "$win" ]; then
    xwd -root -silent 2>/dev/null | convert xwd:- "$OUT/ui-$ph-no-window.png" 2>/dev/null || true
    rec FAIL "$ph-paired" "laptop window 'Pair a phone' did not appear"
    return 1
  fi
  xdotool windowfocus "$win" 2>/dev/null || true
  sleep 1
  xdotool type --delay 80 "$code"
  xdotool key Return
  tap_text "Codes match" "$ph-codes-match" || { rec FAIL "$ph-paired" "Codes match button not found"; return 1; }

  # A phone's address is link:<id>, so the app's "Paired <address>" and "Connected <address>" lines read "Paired link:…".
  if wait_log "$off" 'Paired link:' 30 "$ph-paired"; then rec PASS "$ph-paired"; else
    rec FAIL "$ph-paired" "no 'Paired link:' in the laptop log in 30 s"
    return 1
  fi
  if wait_log "$off" 'Connected link:' 30 "$ph-connected"; then rec PASS "$ph-connected"; else
    rec FAIL "$ph-connected" "no 'Connected link:' in the laptop log in 30 s"
    return 1
  fi
  if pass_post_pair "$ph"; then rec PASS "$ph-surface"; else
    rec FAIL "$ph-surface" "the control surface did not come up after pairing (see ui-$ph-post-pair.xml)"
  fi
}

skip_phases() { # <reason> <checks...>
  local reason="$1" c
  shift
  for c in "$@"; do rec SKIP "$c" "$reason"; done
}

finish() {
  local rc=$?
  [ "$FINISHED" = 1 ] && return 0
  FINISHED=1
  set +e
  if [ "$rc" != 0 ] && ! grep -q '^FAIL' "$OUT/summary.txt"; then
    rec FAIL script "aborted with status $rc"
  fi
  stop_app
  [ -n "$MPV_PID" ] && kill "$MPV_PID" 2>/dev/null
  [ -n "$WM_PID" ] && kill "$WM_PID" 2>/dev/null
  [ -n "$XVFB_PID" ] && kill "$XVFB_PID" 2>/dev/null
  [ -n "$KEYRING_PID" ] && kill "$KEYRING_PID" 2>/dev/null
  [ -n "${DBUS_SESSION_BUS_PID:-}" ] && kill "$DBUS_SESSION_BUS_PID" 2>/dev/null
  cp "$E2E_DATA"/Edgepad/edgepad.log* "$OUT/" 2>/dev/null
  if command -v adb >/dev/null 2>&1; then
    adb logcat -d -b crash >"$OUT/logcat-crash.txt" 2>&1
    adb logcat -d '*:E' >"$OUT/logcat-errors.txt" 2>&1
    # What the app said, warnings and causes included: a failed link is explained nowhere else.
    adb logcat -d | grep -E 'TcpTransport|LaptopLink|LaptopConnections|Edgepad|edgepad|AndroidRuntime' >"$OUT/logcat-app.txt"
    adb emu kill >/dev/null 2>&1
  fi
  [ -f "$REPO_ROOT/emulator.log" ] && cp "$REPO_ROOT/emulator.log" "$OUT/emulator.log"
  loginctl show-session auto >"$OUT/loginctl-session.txt" 2>&1
  # Nothing secret may leave: pairing keys seen while redacting, and the token.
  local leaked
  if [ -s "$KEYS" ]; then
    leaked="$(grep -rlF -f "$KEYS" "$OUT" 2>/dev/null)"
    if [ -n "$leaked" ]; then
      echo "$leaked" | xargs rm -f
      rec FAIL secrets-in-output "a pairing key was found in e2e-out and the file was deleted"
    fi
  fi
  if [ -n "${GH_TOKEN:-}" ]; then
    leaked="$(grep -rlF "$GH_TOKEN" "$OUT" 2>/dev/null)"
    if [ -n "$leaked" ]; then
      echo "$leaked" | xargs rm -f
      rec FAIL secrets-in-output "GH_TOKEN was found in e2e-out and the file was deleted"
    fi
  fi
  if grep -q '^FAIL' "$OUT/summary.txt"; then exit 1; fi
  exit "$rc"
}
trap finish EXIT

# ---- 1. setup -----------------------------------------------------------------------------------------------
sudo apt-get update -y >/dev/null
sudo apt-get install -y --no-install-recommends xvfb xdotool openbox imagemagick x11-apps dbus-x11 mpv mpv-mpris \
  ffmpeg playerctl libfontconfig1 libice6 libsm6 gnome-keyring libsecret-tools >/dev/null
MPRIS_SO="$(dpkg -L mpv-mpris 2>/dev/null | grep -E 'mpris\.so$' | head -1 || true)"
echo "mpv-mpris plugin: ${MPRIS_SO:-not found}" >"$OUT/mpris-plugin.txt"

# ---- 6a. start the emulator now: it downloads and boots while the builds below run; step 6 waits for it ----
EMU_STARTED=0
if [ -e /dev/kvm ]; then
  echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' |
    sudo tee /etc/udev/rules.d/99-kvm4all.rules >/dev/null
  sudo udevadm control --reload-rules
  sudo udevadm trigger --name-match=kvm
  sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
  # avdmanager and the emulator disagree on the default AVD folder (XDG vs ~/.android): pin it for both.
  export ANDROID_AVD_HOME="$HOME/.android/avd"
  mkdir -p "$ANDROID_AVD_HOME"
  export PATH="$ANDROID_HOME/platform-tools:$PATH"
  # In the background, so the system image downloads and the phone boots while the apps build.
  (
    yes | "$sdk/sdkmanager" --licenses >/dev/null 2>&1 || true
    "$sdk/sdkmanager" --install "emulator" "platform-tools" "$IMAGE" >/dev/null &&
      echo no | "$sdk/avdmanager" create avd -n e2e -k "$IMAGE" -d pixel_5 >/dev/null &&
      { nohup "$ANDROID_HOME/emulator/emulator" -avd e2e -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect \
        -no-snapshot >"$REPO_ROOT/emulator.log" 2>&1 & }
  ) >"$OUT/emulator-setup.txt" 2>&1 &
  EMU_SETUP_PID=$!
  EMU_STARTED=1
fi

# ---- 4. build this branch ----
if dotnet publish linux/src/Edgepad.Linux/Edgepad.Linux.csproj -c Release -r linux-x64 --self-contained \
  -p:PublishSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true -p:EnableCompressionInSingleFile=true \
  -o "$RT/new" >"$OUT/build-linux.txt" 2>&1; then
  HAVE_NEW=1
  rec PASS build-linux
else
  tail -n 40 "$OUT/build-linux.txt" >&2 || true
  rec FAIL build-linux "dotnet publish failed, see build-linux.txt"
fi
APK="$REPO_ROOT/android/app/build/outputs/apk/direct/debug/app-direct-debug.apk"
if (cd android && ./gradlew --no-daemon assembleDirectDebug) >"$OUT/build-apk.txt" 2>&1 && [ -f "$APK" ]; then
  rec PASS build-apk
else
  tail -n 40 "$OUT/build-apk.txt" >&2 || true
  rec FAIL build-apk "gradle assembleDirectDebug failed, see build-apk.txt"
fi

# The old phone app is built from its tag, not taken from the release: only an APK signed with this runner's debug key
# can be upgraded to the new one with its data kept.
PHONE_A_APK="$APK"
if [ "$OLD_RUNS" = 1 ] && [ "$OLD_PROTOCOL" != "$NEW_PROTOCOL" ]; then
  PHONE_A_APK="$RT/oldsrc/android/app/build/outputs/apk/debug/app-debug.apk"
  if git fetch --depth 1 origin "refs/tags/v$OLD_VERSION" >"$OUT/build-old-apk.txt" 2>&1 &&
    git worktree add --detach "$RT/oldsrc" FETCH_HEAD >>"$OUT/build-old-apk.txt" 2>&1 &&
    (cd "$RT/oldsrc/android" && ./gradlew --no-daemon assembleDebug -PversionName="$OLD_VERSION") \
      >>"$OUT/build-old-apk.txt" 2>&1 && [ -f "$PHONE_A_APK" ]; then
    rec PASS build-old-apk
  else
    tail -n 40 "$OUT/build-old-apk.txt" >&2 || true
    rec FAIL build-old-apk "gradle assembleDebug of v$OLD_VERSION failed, see build-old-apk.txt"
    PHONE_A_APK=""
  fi
fi

# ---- 5. old build ----
OLD_BIN=""
ASSET="Edgepad-$OLD_VERSION-linux-x64.tar.gz"
mkdir -p "$RT/old"
if [ "$OLD_RUNS" = 0 ]; then
  rec SKIP download-old "$OLD_SKIP"
elif gh release download "v$OLD_VERSION" -R akshit-bansal11/edgepad -p "$ASSET" -D "$RT/old" >/dev/null 2>&1 &&
  tar -xzf "$RT/old/$ASSET" -C "$RT/old" && [ -x "$RT/old/edgepad-$OLD_VERSION/edgepad" ]; then
  OLD_BIN="$RT/old/edgepad-$OLD_VERSION/edgepad"
  HAVE_OLD=1
  rec PASS download-old
else
  gh release view "v$OLD_VERSION" -R akshit-bansal11/edgepad --json assets -q ".assets[].name" \
    >"$OUT/old-assets.txt" 2>&1 || true
  rec FAIL download-old "$ASSET not usable, asset names are in old-assets.txt"
fi

# /dev/uinput, as docs/LINUX.md's udev rule gives an owner: without it the app refuses input and the phone says
# "cannot take input yet". Recorded, never fatal: the pairing and upgrade checks do not need it.
if sudo modprobe uinput && sudo chmod 0666 /dev/uinput; then
  rec PASS uinput
else
  rec SKIP uinput "could not open /dev/uinput to the runner user"
fi

# ---- 6. emulator ----
if [ -f "$APK" ]; then
  if [ "$EMU_STARTED" = 0 ]; then
    rec FAIL emulator "no /dev/kvm on this runner"
  else
    # Started in step 6a; the setup must have finished before adb can wait for the device.
    wait "$EMU_SETUP_PID" || true
    booted=0
    if timeout 120 adb wait-for-device; then
      for _ in $(seq 1 120); do
        if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then booted=1; break; fi
        sleep 3
      done
    fi
    if [ "$booted" = 1 ]; then
      if adb install -r "${PHONE_A_APK:-$APK}" >/dev/null; then
        phone_grant
        adb shell settings put secure immersive_mode_confirmations confirmed || true
        HAVE_PHONE=1
        rec PASS emulator
      else
        rec FAIL emulator "adb install of the debug APK failed"
      fi
    else
      tail -n 60 "$REPO_ROOT/emulator.log" >"$OUT/emulator-tail.txt" || true
      rec FAIL emulator "did not boot in time, see emulator-tail.txt"
    fi
  fi
else
  rec SKIP emulator "no APK was built"
fi

# ---- 2/3. fresh state, display, bus ----
mkdir -p "$E2E_HOME" "$E2E_CACHE" "$E2E_DATA/Edgepad"
seed_config
Xvfb :99 -screen 0 1280x800x24 >"$OUT/xvfb.txt" 2>&1 &
XVFB_PID=$!
export DISPLAY=:99
wait_until 30 xdotool getdisplaygeometry || rec FAIL display "Xvfb did not come up"
eval "$(dbus-launch --sh-syntax)"
# A real Secret Service, unlocked as a desktop login leaves it, so 5.3.0 seals the pairing keys (scheme secretservice).
# The password only unlocks this run's throwaway login keyring; an empty one makes the daemon create no keyring.
export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-$RT/run}"; mkdir -p -m 700 "$XDG_RUNTIME_DIR"
# Its output goes to a file, not $(...): the daemon it leaves running holds that stdout open, so a capture never ends.
# Every keyring call is bounded, so a keyring that does not answer fails keyring-up instead of hanging the job.
# Each step's exit status goes to keyring.txt, so a failure says which step it was.
rc=0
printf %s e2e-throwaway | timeout 20 gnome-keyring-daemon --replace --daemonize --unlock --components=secrets \
  >"$OUT/keyring-env.txt" 2>"$OUT/keyring.txt" || rc=$?
echo "daemon exit $rc; bus ${DBUS_SESSION_BUS_ADDRESS:-none}" >>"$OUT/keyring.txt"
while IFS='=' read -r name value; do
  case "$name" in GNOME_KEYRING_CONTROL | GNOME_KEYRING_PID) export "$name=$value" ;; esac
done <"$OUT/keyring-env.txt"
KEYRING_PID="${GNOME_KEYRING_PID:-$(pgrep -n -u "$(id -u)" gnome-keyring-d || true)}"
echo "daemon pid ${KEYRING_PID:-none}" >>"$OUT/keyring.txt"
rc=0
printf %s probe | timeout 10 secret-tool store --label=e2e-probe app edgepad-e2e 2>>"$OUT/keyring.txt" || rc=$?
probe=$(timeout 10 secret-tool lookup app edgepad-e2e 2>>"$OUT/keyring.txt" || true)
echo "store exit $rc; lookup gave '${probe}'" >>"$OUT/keyring.txt"
if [ "$rc" = 0 ] && [ "$probe" = probe ]; then KEYRING=1; else KEYRING=0; fi
echo "keyring up: $KEYRING" >>"$OUT/keyring.txt"
if [ "$KEYRING" = 1 ]; then rec PASS keyring-up; else rec FAIL keyring-up "gnome-keyring did not store and read back a secret (see keyring.txt)"; fi
openbox >"$OUT/openbox.txt" 2>&1 &
WM_PID=$!
sleep 2

# ---- 7. phase A: pair with the old release ----
A_ID=""
if [ "$HAVE_OLD" = 1 ] && [ "$HAVE_PHONE" = 1 ] && [ -n "$PHONE_A_APK" ]; then
  off=$(log_size)
  start_app "$OLD_BIN" "$OUT/app-old.out"
  if wait_laptop_up a-old-listen; then
    rec PASS a-listener
    if pair_flow a "$off"; then
      A_ID="$(log_since "$off" | sed -nE 's/.*Paired link:([0-9a-f]{32}).*/\1/p' | head -1 || true)"
      if [ -f "$CFG/paired-links.txt" ] && [ "$(wc -l <"$CFG/paired-links.txt")" = 1 ] &&
        [ ! -e "$CFG/pairings.txt" ]; then
        rec PASS a-old-store
      else
        ls -la "$CFG" >"$OUT/a-config-listing.txt" 2>&1 || true
        rec FAIL a-old-store "expected paired-links.txt with 1 line and no pairings.txt"
      fi
      shot a-paired
      # The phone updated first: the old laptop must refuse it, and the phone must say which half to update.
      if [ "$OLD_PROTOCOL" != "$NEW_PROTOCOL" ]; then
        off_new=$(log_size)
        adb shell am force-stop "$PKG" || true
        if adb install -r -d "$APK" >/dev/null; then
          phone_launch
          pass_opening
          refused_for_version a-new-phone "$off_new" || true
        else
          rec FAIL a-new-phone-refused "the new APK did not install over the old one"
        fi
      fi
    fi
  else
    rec FAIL a-listener "nothing listened on port $LINK_PORT within 60 s"
  fi
  copy_config_redacted "$OUT/config-before"
  stop_app
elif [ "$OLD_RUNS" = 0 ]; then
  skip_phases "$OLD_SKIP" a-listener a-add-by-address a-pair-code a-paired a-connected a-old-store
else
  skip_phases "needs the old release and the emulator" a-listener a-add-by-address a-pair-code a-paired a-connected \
    a-old-store
fi

# Phases B and C run the new phone app, whatever phase A got to.
if [ "$HAVE_PHONE" = 1 ] && [ "$PHONE_A_APK" != "$APK" ] && [ -f "$APK" ]; then
  adb install -r -d "$APK" >/dev/null || rec FAIL new-apk "the new APK did not install over the old one"
fi

# ---- 8. phase B: upgrade, pairing survives ----
if [ "$PAIRING_BLOCKED" = 1 ]; then
  skip_phases "pairing code unreadable, see pairing-code" b-migrated b-connected b-no-refusal b-store b-device-id
elif [ -n "$A_ID" ] && [ "$HAVE_NEW" = 1 ]; then
  off=$(log_size)
  start_app "$RT/new/Edgepad.Linux" "$OUT/app-new.out"
  if wait_laptop_up b-listen; then
    # The log must show this branch's build starting, not the old one still holding the lock.
    if wait_log "$off" 'Edgepad [^ ]+ starting' 30 b-new-build-started &&
      ! grep -q 'not started: another copy' <<<"$(log_since "$off")"; then
      if grep -E 'Edgepad [^ ]+ starting' <<<"$(log_since "$off")" | grep -qv "Edgepad $OLD_VERSION starting"; then
        rec PASS b-new-build-started
      else
        rec FAIL b-new-build-started "the log shows only the old version $OLD_VERSION starting"
      fi
    else
      rec FAIL b-new-build-started "no start line, or 'another copy is running' (see app-new.out)"
    fi
    # Only lines written after the start count for the reconnect.
    off2=$(log_size)
    adb shell am force-stop "$PKG" || true
    phone_launch
    pass_opening
    if wait_log "$off2" "Connected link:$A_ID" 60 b-connected; then rec PASS b-connected; else
      rec FAIL b-connected "phone did not reconnect to the migrated pairing in 60 s (see ui-b-connected.xml)"
    fi
    if grep -qE 'Moved 1 paired phone\(s\) from' <<<"$(log_since "$off")"; then rec PASS b-migrated; else
      rec FAIL b-migrated "no 'Moved 1 paired phone(s) from' in the log"
    fi
    if grep -qE 'Refused link:|Paired link:' <<<"$(log_since "$off")"; then
      rec FAIL b-no-refusal "the upgraded laptop refused or re-paired the phone"
    else rec PASS b-no-refusal; fi
    # The phone sends its device id (TEXT 43) right after the handshake.
    got=0
    for _ in $(seq 1 10); do
      if [ -f "$CFG/pairings.txt" ] && cut -f4 "$CFG/pairings.txt" | grep -qE '^[0-9a-f]{32}$'; then got=1; break; fi
      sleep 1
    done
    if [ "$got" = 1 ]; then rec PASS b-device-id; else
      rec FAIL b-device-id "column 4 is not a 32-hex device id in 10 s"
    fi
    # secretservice: the run starts an unlocked GNOME Keyring, so the key must end up sealed. A keyring too slow to answer
    # at start (seen on a loaded runner) leaves the moved key plain, and the laptop waits 10 s before asking it again; the
    # next lookup after that seals it. So a plain key here gets one reconnect past that wait, as a real phone would.
    # plain only when the keyring did not start.
    scheme=$(cut -f2 "$CFG/pairings.txt" 2>/dev/null || true)
    if [ "$scheme" = plain ] && [ "$KEYRING" = 1 ]; then
      echo "[e2e] key still plain after a slow keyring; reconnecting once past the 10 s wait" >&2
      sleep 11
      off3=$(log_size)
      adb shell am force-stop "$PKG" || true
      phone_launch
      pass_opening
      wait_log "$off3" "Connected link:$A_ID" 60 b-reseal || true
      scheme=$(cut -f2 "$CFG/pairings.txt" 2>/dev/null || true)
    fi
    if [ -f "$CFG/pairings.txt" ] && [ ! -e "$CFG/paired-links.txt" ] && [ "$(wc -l <"$CFG/pairings.txt")" = 1 ] &&
      { [ "$scheme" = secretservice ] || { [ "$KEYRING" = 0 ] && [ "$scheme" = plain ]; }; } && cut -f5 "$CFG/pairings.txt" | grep -qE '^[0-9]+$'; then
      rec PASS b-store "scheme $scheme"
    else
      rec FAIL b-store "expected pairings.txt, 1 line, scheme secretservice, or plain with no keyring (got '$scheme', keyring $KEYRING), numeric added time, and no paired-links.txt"
    fi
    shot b-resumed
  else
    rec FAIL b-listen "nothing listened on port $LINK_PORT within 60 s"
  fi
  copy_config_redacted "$OUT/config-after"
  stop_app
elif [ "$OLD_RUNS" = 0 ]; then
  skip_phases "$OLD_SKIP" b-migrated b-connected b-no-refusal b-store b-device-id
else
  skip_phases "phase A did not pair, or the new build is missing" \
    b-migrated b-connected b-no-refusal b-store b-device-id
fi

# ---- 9. phase C: fresh pairing on this branch ----
C_OK=0
if [ "$PAIRING_BLOCKED" = 1 ]; then
  skip_phases "pairing code unreadable, see pairing-code" c-add-by-address c-pair-code c-paired c-connected
elif [ "$HAVE_NEW" = 1 ] && [ "$HAVE_PHONE" = 1 ]; then
  rm -f "$CFG/pairings.txt" "$CFG/trusted-phone.txt" "$CFG/paired-links.txt"
  adb shell pm clear "$PKG" >/dev/null || true
  phone_grant
  off=$(log_size)
  start_app "$RT/new/Edgepad.Linux" "$OUT/app-new-c.out"
  if wait_laptop_up c-listen; then
    if pair_flow c "$off"; then
      C_OK=1
      sleep 2
      shot c-paired # only after "Codes match": the code screen itself is black (FLAG_SECURE)
    fi
  else
    rec FAIL c-listen "nothing listened on port $LINK_PORT within 60 s"
  fi
else
  skip_phases "needs the new build and the emulator" c-add-by-address c-pair-code c-paired c-connected
fi

# ---- controls ----
# The panel lies inside the screen: its window touches neither side.
panel_inside() { # <check>
  local w x1 x2
  read -r w _ <<<"$(phone_screen_size)"
  if ! wait_until 10 node_shown Controls; then
    diag "$1"
    rec FAIL "$1" "Controls is not open"
    return 1
  fi
  read -r x1 _ x2 _ <<<"$(dump | sed 's/<node /\n<node /g' | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p' | head -1)"
  if [ "$x1" -gt 0 ] && [ "$x2" -lt "$w" ]; then rec PASS "$1"; else
    diag "$1"
    rec FAIL "$1" "the panel spans $x1-$x2 of a screen $w wide"
  fi
}
node_shown() { node_bounds "$1" | grep -q .; }

if [ "$C_OK" = 1 ]; then
  adb shell settings put system accelerometer_rotation 0
  adb shell settings put system user_rotation 0
  sleep 2
  read -r X1 Y1 X2 _ <<<"$(surface_bounds)"
  DPI="$(adb shell wm density | tr -d '\r' | sed -nE 's/.*: ([0-9]+).*/\1/p' | tail -1)"
  # Controls is the first of the four buttons along the top: 72 dp left of the middle, 60 dp down.
  adb shell input tap $(((X1 + X2) / 2 - 72 * DPI / 160)) $((Y1 + 60 * DPI / 160))
  for screen in Keyboard Gamepad; do
    name="$(echo "$screen" | tr 'A-Z' 'a-z')"
    if ! tap_text "$screen" "controls-$name"; then
      rec FAIL "controls-back-$name" "no $screen tile"
      break
    fi
    sleep 4
    adb shell input keyevent 4
    sleep 4
    panel_inside "controls-back-$name" || break
  done
  adb shell input keyevent 4
  sleep 2
else
  skip_phases "phase C did not pair" controls-back-keyboard controls-back-gamepad
fi

# ---- 10. media ----
if [ "$C_OK" = 1 ]; then
  ffmpeg -loglevel error -f lavfi -i "sine=frequency=440:duration=600" -metadata title="Edgepad E2E Song" \
    -metadata artist="Edgepad" "$RT/e2e.ogg" || true
  start_mpv() { # [extra mpv args]
    mpv --no-video --ao=null --force-window=no --idle=no "$@" "$RT/e2e.ogg" >"$OUT/mpv.out" 2>&1 &
    MPV_PID=$!
  }
  playing() { [ "$(playerctl -p mpv status 2>/dev/null)" = Playing ]; }
  paused() { [ "$(playerctl -p mpv status 2>/dev/null)" = Paused ]; }
  start_mpv
  if ! wait_until 15 playing && [ -n "$MPRIS_SO" ]; then # the plugin may not autoload on this image
    kill "$MPV_PID" 2>/dev/null || true
    start_mpv "--script=$MPRIS_SO"
  fi
  if wait_until 15 playing; then
    rec PASS media-player-playing
    sleep 5
    shot d-media-card
    diag d-media-card
    # The transport row sits at (0.5, 0.9) of the control surface (MediaPiece.kt TRANSPORT). Use the surface's
    # own bounds from the dump rather than the screen size, and refuse a blind tap when it is not up.
    read -r X1 Y1 X2 Y2 <<<"$(surface_bounds)"
    if [ -z "${X1:-}" ]; then
      rec FAIL media-card-visible "the control surface is not on screen (see ui-d-media-card.xml, d-media-card.png)"
      rec SKIP media-tap-pause "no surface"
      rec SKIP media-tap-play "no surface"
    else
      rec PASS media-card-visible
      # Below Android 10 uiautomator ends a full-screen app where the hidden navigation bar would start, while the app
      # draws, and takes touches, to the foot of the screen.
      [ "$EMU_API" -ge 29 ] || read -r _ Y2 <<<"$(phone_screen_size)"
      TX=$(((X1 + X2) / 2))
      TY=$((Y1 + (Y2 - Y1) * 9 / 10))
      adb shell input tap "$TX" "$TY"
      if wait_until 5 paused; then rec PASS media-tap-pause; else
        rec FAIL media-tap-pause "status not Paused after the tap at $TX,$TY (surface $X1,$Y1-$X2,$Y2)"
      fi
      # Playing all along would say nothing about a second tap.
      if ! paused; then
        rec SKIP media-tap-play "the first tap did not pause"
      else
        adb shell input tap "$TX" "$TY"
        if wait_until 5 playing; then rec PASS media-tap-play; else
          rec FAIL media-tap-play "status did not become Playing after the second tap"
        fi
      fi
    fi
  else
    playerctl -l >"$OUT/playerctl-list.txt" 2>&1 || true
    rec FAIL media-player-playing "mpv is not Playing on the session bus within 15 s (see playerctl-list.txt)"
    rec SKIP media-tap-pause "no player"
    rec SKIP media-tap-play "no player"
  fi
else
  skip_phases "phase C did not pair" media-player-playing media-tap-pause media-tap-play
fi
rec SKIP media-next-prev "the test file is a single track"
rec SKIP media-seek "setting off by default, path not mapped"
rec SKIP back-forward "not feasible, Xvfb does not read uinput"

# ---- 11. finish: the EXIT trap collects logs and sets the exit status ----
