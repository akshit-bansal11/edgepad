#!/usr/bin/env bash
# Mac end to end: pair a fake phone with the released 5.2.9 app, upgrade to the app built from this checkout, check the
# pairing moved to the Keychain. Run from the repo root on a macOS runner. Env: GH_TOKEN, OLD_VERSION.
# Every check writes exactly one line to e2e-out/summary.txt: PASS, FAIL or SKIP, so nothing is silently omitted.
# The key never reaches e2e-out: the state file stays in RUNNER_TEMP, copies are redacted, `security` never gets -w.
set -euo pipefail

root="$(pwd)"
out="$root/e2e-out"
tmp="${RUNNER_TEMP:-$(mktemp -d)}"
old_version="${OLD_VERSION:?OLD_VERSION is not set}"
support="$HOME/Library/Application Support/Edgepad"
log="$HOME/Library/Logs/Edgepad/edgepad.log"
state="$tmp/phone-state.txt"
code_file="$tmp/code.txt"
keys="$tmp/keys.txt" # pairing keys seen while redacting; outside e2e-out, only used to prove none leaked
port=47321
bundle_id=me.akshitbansal.edgepad
failed=0

mkdir -p "$out/logs"
: > "$out/summary.txt"

say() { echo "$1" >> "$out/summary.txt"; echo "$1"; }
pass() { say "PASS $1"; }
fail() { say "FAIL $1: $2"; failed=1; }
skip() { say "SKIP $1: $2"; }

# Last lines of a file on one line, for a FAIL reason.
tail1() { tail -n "$2" "$1" | tr '\n' ' '; }

tail_log() { tail -n 40 "$log" 2>/dev/null | sed 's/^/  log| /' || true; }

# Polls "$@" every second for $1 seconds; on timeout dumps the log tail so the run explains itself.
wait_for() {
  local limit="$1" what="$2"; shift 2
  local i
  for ((i = 0; i < limit; i++)); do
    if "$@" >/dev/null 2>&1; then return 0; fi
    sleep 1
  done
  echo "timed out after ${limit}s waiting for: $what"; tail_log
  return 1
}

# lsof can miss a listener it may not inspect; a connect to the port cannot.
listening() { nc -z 127.0.0.1 "$port" || lsof -nP -iTCP:"$port" -sTCP:LISTEN; }

# What the machine says when an app is up but silent: nothing in here holds a key.
diagnose() {
  local tag="$1" d="$out/diag-$1"
  mkdir -p "$d"
  shot "diag-$tag"
  ls -la "$support" > "$d/support-ls.txt" 2>&1 || true
  ps -ax -o pid,etime,stat,command | grep -i "[E]dgepad" > "$d/ps.txt" 2>&1 || true
  netstat -an | grep -E "LISTEN|$port" > "$d/netstat.txt" 2>&1 || true
  defaults read me.akshitbansal.edgepad > "$d/defaults.txt" 2>&1 || true
  log show --last 2m --predicate 'process == "Edgepad"' > "$d/os-log.txt" 2>&1 || true
}
shot() { screencapture -x "$out/$1.png" 2>/dev/null && [ -s "$out/$1.png" ] || rm -f "$out/$1.png"; }

quit_app() {
  # Capped: with a permission prompt up the app never answers, and osascript would sit out the 2-minute
  # Apple event timeout before pkill below did the job anyway.
  perl -e 'alarm 10; exec @ARGV' osascript -e 'tell application "Edgepad" to quit' >/dev/null 2>&1 || true
  sleep 2
  pkill -x Edgepad >/dev/null 2>&1 || true
  wait_for 10 "Edgepad to exit" bash -c '! pgrep -x Edgepad' || true
}

# Support folder with the key columns blanked: paired-links.txt has it in column 2, pairings.txt in column 3.
redacted_copy() {
  local dest="$1" f
  mkdir -p "$dest"
  for f in "$support"/*; do
    [ -f "$f" ] || continue
    case "$(basename "$f")" in
      paired-links.txt) { cut -f2 "$f" | grep -v "^$" >> "$keys"; } || true
        awk -F'\t' -v OFS='\t' '{ $2 = "<redacted>"; print }' "$f" > "$dest/paired-links.txt" ;;
      pairings.txt) { cut -f3 "$f" | grep -v "^$" >> "$keys"; } || true
        awk -F'\t' -v OFS='\t' '{ $3 = "<redacted>"; print }' "$f" > "$dest/pairings.txt" ;;
      *) cp "$f" "$dest/" ;;
    esac
  done
}

# Grants a TCC service to the app the way a user's Allow would, by writing the row into one TCC.db. The schema moves
# between macOS versions, so only the columns this one has are written (its .schema goes to e2e-out/tcc-schema.txt).
tcc_insert() {
  local db="$1" service="$2" cols have names="" values="" c v
  have="$(sudo sqlite3 "$db" "select name from pragma_table_info('access')" 2>/dev/null)" || return 1
  [ -n "$have" ] || return 1
  for c in service client client_type auth_value auth_reason auth_version indirect_object_identifier flags \
    last_modified; do
    case "$c" in
      service) v="'$service'" ;;
      client) v="'$bundle_id'" ;;
      client_type|auth_reason|flags) v=0 ;;
      auth_value) v=2 ;;
      auth_version) v=1 ;;
      indirect_object_identifier) v="'UNUSED'" ;;
      last_modified) v="$(date +%s)" ;;
    esac
    if grep -qx "$c" <<<"$have"; then names+="${names:+,}$c"; values+="${values:+,}$v"; fi
  done
  sudo sqlite3 "$db" "insert or replace into access ($names) values ($values)" >>"$out/tcc-grant.txt" 2>&1
}

# Pre-grants Bluetooth, Accessibility and event posting before an app is launched, so no permission prompt stacks up
# in front of it and holds the main thread. Writes the tcc-grant line.
tcc_grant() {
  local user_db="$HOME/Library/Application Support/com.apple.TCC/TCC.db"
  local system_db="/Library/Application Support/com.apple.TCC/TCC.db"
  : > "$out/tcc-grant.txt"
  { sudo sqlite3 "$user_db" .schema; sudo sqlite3 "$system_db" .schema; } > "$out/tcc-schema.txt" 2>&1 || true
  if tcc_insert "$user_db" kTCCServiceBluetoothAlways \
    && tcc_insert "$system_db" kTCCServiceAccessibility \
    && tcc_insert "$system_db" kTCCServicePostEvent; then
    sudo killall tccd >/dev/null 2>&1 || true
    sleep 2
    pass "tcc-grant: Bluetooth, Accessibility and PostEvent written to TCC.db for $bundle_id"
  else
    skip "tcc-grant" "TCC.db not writable, see tcc-grant.txt and tcc-schema.txt; prompts may block the apps"
  fi
}

# Fallback for a prompt still on screen: presses Allow in whichever process shows one. Bounded: one pass, no loop.
click_allow() {
  shot "prompts-before"
  perl -e 'alarm 30; exec @ARGV' osascript >>"$out/click-allow.txt" 2>&1 <<'OSA' || true
tell application "System Events"
  repeat with p in (every process whose background only is false or name is "UserNotificationCenter")
    try
      repeat with w in windows of p
        if exists button "Allow" of w then click button "Allow" of w
      end repeat
    end try
  end repeat
end tell
OSA
  shot "prompts-after"
}

# Local Network privacy is not in TCC.db, so its "find devices on local networks" prompt cannot be
# pre-granted. A background clicker presses Allow in any process showing one every 2 s, until the EXIT trap.
prompt_script='tell application "System Events"
  set done to ""
  repeat with p in (every process whose background only is false or name is "UserNotificationCenter")
    try
      repeat with w in windows of p
        if exists button "Allow" of w then
          click button "Allow" of w
          set done to done & (name of p) & " / " & (name of w) & linefeed
        end if
      end repeat
    end try
  end repeat
  return done
end tell'
prompts_visible() {
  perl -e 'alarm 15; exec @ARGV' osascript -e 'tell application "System Events"
  repeat with p in (every process whose background only is false or name is "UserNotificationCenter")
    try
      repeat with w in windows of p
        if exists button "Allow" of w then return "yes"
      end repeat
    end try
  end repeat
  return "no"
end tell' 2>/dev/null | grep -q yes
}
prompt_clicker() {
  while true; do
    perl -e 'alarm 15; exec @ARGV' osascript -e "$prompt_script" 2>/dev/null \
      | sed '/^$/d; s/^/'"$(date +%T)"' /' >> "$out/prompt-clicks.txt" || true
    sleep 2
  done
}
# Up to 20 s for every Allow prompt to go, then a screenshot, before a fake phone's 10 s handshake window starts.
settle_prompts() {
  local i
  for ((i = 0; i < 10; i++)); do prompts_visible || break; sleep 2; done
  shot "prompts-settled-$1"
}

# The fake phone is the xunit fact in shared/Edgepad.Core.Tests/E2ePhone.cs.
phone() {
  local mode="$1"; shift
  env EDGEPAD_E2E_MODE="$mode" EDGEPAD_E2E_HOST="127.0.0.1:$port" EDGEPAD_E2E_STATE="$state" "$@" \
    dotnet test --project shared/Edgepad.Core.Tests -c Release --filter-class "*E2ePhone"
}

# 1. Probes: recorded, never fatal.
sip="$(csrutil status 2>&1 | head -1 || true)"
ax=0
# macOS has no timeout(1); alarm keeps a TCC prompt from hanging the probe.
ax_cmd='tell application "System Events" to get name of every process'
if perl -e 'alarm 20; exec @ARGV' osascript -e "$ax_cmd" >/dev/null 2>&1; then ax=1; fi
pass "probe: AX_OK=$ax; $(sw_vers -productVersion 2>/dev/null || echo unknown macOS); $sip"

# 2. The old app. gh downloads carry no quarantine attribute, so Gatekeeper stays out of the way.
old="$tmp/old"
mkdir -p "$old"
if gh release download "v$old_version" -R akshit-bansal11/edgepad -p "Edgepad-*mac*.zip" -D "$old" >"$tmp/gh.txt" 2>&1 \
  && ditto -x -k "$old"/Edgepad-*mac*.zip "$old" && [ -d "$old/Edgepad.app" ]; then
  if [ -n "$(xattr -r "$old/Edgepad.app" 2>/dev/null | grep 'com.apple.quarantine' || true)" ]; then
    fail "old-app-$old_version" "download carries a quarantine attribute"
  else
    pass "old-app-$old_version"
  fi
else
  fail "old-app-$old_version" "download or unzip failed: $(tr '\n' ' ' < "$tmp/gh.txt" | cut -c1-200)"
fi

# 3. The new app, built from this checkout exactly as ci.yml does.
if bash macos/bundle.sh 0.0.0-dev "$tmp/new" >"$out/bundle.txt" 2>&1 && [ -d "$tmp/new/Edgepad.app" ]; then
  pass "build-new-app"
else
  fail "build-new-app" "macos/bundle.sh failed, bundle.txt ends: $(tail1 "$out/bundle.txt" 3)"
fi

# 4. network.txt: 5.2.9 reads the same file as 5.3.0 (checked against the v5.2.9 tag). Without it the link stays off.
mkdir -p "$support"
chmod 700 "$support"
printf 'enabled=1\nport=%s\n' "$port" > "$support/network.txt"
chmod 600 "$support/network.txt"

# 4b. First launch, before any permission is granted: macOS puts up its Bluetooth (and Accessibility) prompts and
# nobody answers them. 5.3.0 must listen for Wi-Fi phones all the same; 5.2.9, which published its Bluetooth record
# first, is run too, to show the cause the 5.3.0 change removes.
first_launch() {
  local tag="$1" app="$2" r
  open -n "$app"
  if wait_for 20 "the $tag app to listen with its prompts unanswered" listening; then r=0; else r=1; fi
  shot "first-launch-$tag"
  quit_app
  return "$r"
}
if [ -d "$old/Edgepad.app" ]; then
  if first_launch "$old_version" "$old/Edgepad.app"; then
    skip "cause-$old_version" "5.2.9 listened with its prompts up, so the prompt did not hold it on this runner"
  else
    pass "cause-$old_version: no listener while the Bluetooth prompt was unanswered (first-launch-$old_version.png)"
  fi
fi
if [ -d "$tmp/new/Edgepad.app" ]; then
  if first_launch new "$tmp/new/Edgepad.app"; then
    pass "first-launch-listens: Wi-Fi up with the prompts unanswered (first-launch-new.png)"
  else
    fail "first-launch-listens" "no listener in 20 s while the prompts were unanswered (first-launch-new.png)"
  fi
fi
# Back to what phase A expects: only network.txt, and no Keychain item from the runs above.
find "$support" -mindepth 1 ! -name network.txt -exec rm -rf {} + 2>/dev/null || true
security delete-generic-password -s me.akshitbansal.edgepad -a pairing-keys >/dev/null 2>&1 || true

tcc_grant
: > "$out/prompt-clicks.txt"
prompt_clicker &
clicker_pid=$!
trap 'kill "$clicker_pid" 2>/dev/null || true' EXIT

# Types the code the fake phone wrote into the Pair a phone window, as an owner would. True once it went in.
type_code() {
  local code="$1" _
  for _ in 1 2 3 4 5 6 7 8 9 10; do
    if osascript >/dev/null 2>&1 <<OSA
tell application "System Events"
  tell process "Edgepad"
    set frontmost to true
    tell window "Pair a phone"
      set focused of text field 1 to true
    end tell
    keystroke "$code"
    delay 0.5
    keystroke return
  end tell
end tell
OSA
    then return 0; fi
    sleep 2
  done
  return 1
}

# Loopback capture around a pairing: lo0-<tag>.pcap and a one-line-per-segment lo0-<tag>.txt (sizes show whether the
# phone's confirmation and its HELLO shared a segment). The pcap holds ciphertext and public values only.
cap_start() {
  sudo tcpdump -i lo0 -n -U -w "$out/lo0-$1.pcap" "tcp port $port" >/dev/null 2>&1 &
  cap_pid=$!
  sleep 1
}
cap_stop() {
  sleep 1
  sudo pkill -x tcpdump >/dev/null 2>&1 || true
  wait "$cap_pid" 2>/dev/null || true
  sudo chmod a+r "$out/lo0-$1.pcap" 2>/dev/null || true
  tcpdump -r "$out/lo0-$1.pcap" -nn -q > "$out/lo0-$1.txt" 2>&1 || true
}

# 5. Phase A: pair with 5.2.9.
paired=0
if [ ! -d "$old/Edgepad.app" ]; then
  skip "pair-$old_version" "no old app (see old-app-$old_version)"
elif [ "$ax" -eq 0 ]; then
  skip "pair-$old_version" "no Accessibility on this runner (AX_OK=0)"
else
  open -n "$old/Edgepad.app"
  wait_for 15 "the old app to listen on $port" listening >/dev/null || click_allow
  if wait_for 60 "the old app to listen on $port" listening || { diagnose old; false; }; then
    shot mac-a-start
    settle_prompts a
    cap_start a
    phone pair EDGEPAD_E2E_CODE_OUT="$code_file" >"$out/phone-pair.txt" 2>&1 &
    phone_pid=$!
    if wait_for 90 "the pairing code file" test -s "$code_file"; then
      code="$(tr -dc '0-9' < "$code_file")"
      typed=1
      type_code "$code" || typed=0
      shot mac-a-pairing
      if [ "$typed" -eq 0 ]; then fail "pair-$old_version" "could not type into the Pair a phone window"; fi
    else
      fail "pair-$old_version" "the fake phone never produced a code"
    fi
    if wait "$phone_pid"; then phone_rc=0; else phone_rc=$?; fi
    cap_stop a
    shot mac-a-paired
    # A phone's address is link:<id>, so the app's "Paired <address>" and "Connected <address>" lines read "Paired link:…".
    if [ "$phone_rc" -ne 0 ]; then
      if grep -q EndOfStream "$out/phone-pair.txt" && grep -q "Refused link:" "$log" \
        && grep -q 'Paired link:' "$log" && [ -s "$state" ] \
        && [ "$(wc -l < "$support/paired-links.txt" 2>/dev/null || echo 0)" -eq 1 ]; then
        # 5.2.9 freed the link's decryption before the phone's HELLO came (fixed in 5.3.0, NetworkServer.swift
        # awaitFirstFrame), so its session never starts. The pairing is stored all the same, and that is what the
        # upgrade needs.
        pass "pair-$old_version: stored in paired-links.txt"
        skip "session-$old_version" "5.2.9 drops a phone's HELLO after pairing, the bug 5.3.0 fixes"
        paired=1
      elif grep -q EndOfStream "$out/phone-pair.txt" && grep -q "Refused link:" "$log"; then
        fail "pair-$old_version" "laptop got no HELLO after the handshake (see lo0-a.txt, prompt-clicks.txt)"
      else
        fail "pair-$old_version" "fake phone exited $phone_rc, phone-pair.txt ends: $(tail1 "$out/phone-pair.txt" 5)"
      fi
    elif ! grep -q 'Paired link:' "$log" || ! grep -q 'Connected link:' "$log"; then
      fail "pair-$old_version" "no 'Paired link:' and 'Connected link:' lines in the log"; tail_log
    elif [ "$(wc -l < "$support/paired-links.txt" 2>/dev/null || echo 0)" -ne 1 ] \
      || [ -e "$support/pairings.txt" ]; then
      fail "pair-$old_version" "expected one line in paired-links.txt and no pairings.txt"
    else
      pass "pair-$old_version"; paired=1
    fi
  else
    fail "pair-$old_version" "the old app never listened on $port"
  fi
  quit_app
fi

# 6. Phase B: upgrade to the new app, resume with the same phone.
cp "$log" "$out/logs/edgepad-after-a.log" 2>/dev/null || true
before="$(wc -l < "$log" 2>/dev/null || echo 0)"
if [ "$paired" -eq 0 ]; then
  reason="nothing to upgrade: pair-$old_version did not pass"
  skip "upgrade-moved" "$reason"
  skip "upgrade-resume" "$reason"
  skip "keychain-item" "$reason"
  skip "fn+N" "$reason"
elif [ ! -d "$tmp/new/Edgepad.app" ]; then
  reason="no new app (see build-new-app)"
  skip "upgrade-moved" "$reason"
  skip "upgrade-resume" "$reason"
  skip "keychain-item" "$reason"
  skip "fn+N" "$reason"
else
  redacted_copy "$out/support-before"
  mkdir -p "$tmp/new-app"
  rm -rf "$tmp/new-app/Edgepad.app"
  cp -R "$tmp/new/Edgepad.app" "$tmp/new-app/Edgepad.app"
  open -n "$tmp/new-app/Edgepad.app"
  shot mac-b-start
  wait_for 15 "the new app to listen on $port" listening >/dev/null || click_allow
  if wait_for 60 "the new app to listen on $port" listening || { diagnose new; false; }; then
    # Action 23 is NOTIFICATIONS, which the Mac answers with fn+N.
    settle_prompts b
    if phone resume EDGEPAD_E2E_ACTION=23 >"$out/phone-resume.txt" 2>&1; then phone_rc=0; else phone_rc=$?; fi
    shot mac-b-after
    new_log="$(tail -n +"$((before + 1))" "$log")"
    if [ "$phone_rc" -eq 0 ] && grep -q 'Connected link:' <<<"$new_log" && ! grep -q 'Refused' <<<"$new_log"; then
      pass "upgrade-resume"
    else
      fail "upgrade-resume" "phone exit $phone_rc, or no Connected, or a Refused; $(tail1 "$out/phone-resume.txt" 5)"
      tail_log
    fi
    sleep 3
    device_id="$(sed -n 4p "$state")"
    if ! grep -q 'Moved 1 paired phone(s) from' <<<"$new_log"; then
      fail "upgrade-moved" "no 'Moved 1 paired phone(s) from' line"
    elif [ -e "$support/paired-links.txt" ]; then
      fail "upgrade-moved" "paired-links.txt is still there"
    elif [ "$(awk -F'\t' 'NR==1{print $2}' "$support/pairings.txt" 2>/dev/null)" != "keychain" ]; then
      fail "upgrade-moved" "pairings.txt column 2 is not keychain"
    elif [ "$(awk -F'\t' 'NR==1{print length($3)}' "$support/pairings.txt")" -eq 44 ]; then
      fail "upgrade-moved" "pairings.txt column 3 still holds a 44 character key"
    elif [ "$(awk -F'\t' 'NR==1{print $4}' "$support/pairings.txt")" != "$device_id" ]; then
      fail "upgrade-moved" "pairings.txt column 4 is not the fake phone's device id"
    else
      pass "upgrade-moved"
    fi
    # Never -w: it would print the key and may raise a prompt.
    kc=(security find-generic-password -s me.akshitbansal.edgepad -a pairing-keys)
    if "${kc[@]}" >/dev/null 2>&1; then rc=0; else rc=$?; fi
    if [ "$rc" -eq 0 ]; then pass "keychain-item: security exit 0"; else fail "keychain-item" "security exit $rc"; fi
    # 7. fn+N: posting a chord needs the app to be Accessibility trusted, which a runner rarely grants.
    if grep -q 'accessibility=false' <<<"$new_log"; then
      skip "fn+N" "app not Accessibility-trusted on this runner"
    else
      shot mac-b-notifications
      skip "fn+N" "app is trusted but a runner cannot assert the notification panel; see mac-b-notifications.png"
    fi
    redacted_copy "$out/support-after"
  else
    for c in upgrade-resume upgrade-moved keychain-item fn+N; do fail "$c" "the new app never listened on $port"; done
  fi
  quit_app
fi

# 7b. Phase new: 5.3.0 on its own, fresh Support folder (the Keychain item is left alone), so the Mac is tested
# whether or not the 5.2.9 leg passed.
new_checks="new-pair new-resume new-keychain new-device-id new-fnN"
if [ ! -d "$tmp/new/Edgepad.app" ]; then
  for c in $new_checks; do skip "$c" "no new app (see build-new-app)"; done
elif [ "$ax" -eq 0 ]; then
  for c in $new_checks; do skip "$c" "no Accessibility on this runner (AX_OK=0)"; done
else
  aside="$tmp/support-aside"
  rm -rf "$aside"
  [ ! -d "$support" ] || mv "$support" "$aside"
  mkdir -p "$support"
  chmod 700 "$support"
  printf 'enabled=1\nport=%s\n' "$port" > "$support/network.txt"
  chmod 600 "$support/network.txt"
  rm -f "$code_file"
  rm -rf "$tmp/new-app/Edgepad.app"
  mkdir -p "$tmp/new-app"
  cp -R "$tmp/new/Edgepad.app" "$tmp/new-app/Edgepad.app"
  start_mark="$(wc -l < "$log" 2>/dev/null || echo 0)"
  before="$start_mark"
  open -n "$tmp/new-app/Edgepad.app"
  if wait_for 60 "the new app to listen on $port" listening || { diagnose new2; false; }; then
    settle_prompts new
    cap_start new
    phone pair EDGEPAD_E2E_CODE_OUT="$code_file" >"$out/phone-new-pair.txt" 2>&1 &
    phone_pid=$!
    if wait_for 90 "the pairing code file" test -s "$code_file"; then
      type_code "$(tr -dc '0-9' < "$code_file")" || fail "new-pair" "could not type into the Pair a phone window"
    fi
    if wait "$phone_pid"; then phone_rc=0; else phone_rc=$?; fi
    cap_stop new
    shot mac-new-paired
    slice="$(tail -n +"$((before + 1))" "$log")"
    if [ "$phone_rc" -eq 0 ] && grep -q 'Paired link:' <<<"$slice" && grep -q 'Connected link:' <<<"$slice"; then
      pass "new-pair"
    elif grep -q EndOfStream "$out/phone-new-pair.txt" && grep -q 'Refused link:' <<<"$slice"; then
      fail "new-pair" "laptop got no HELLO after the handshake (see lo0-new.txt)"
    else
      fail "new-pair" "phone exit $phone_rc; $(tail1 "$out/phone-new-pair.txt" 5)"
    fi
    before="$(wc -l < "$log")"
    if phone resume EDGEPAD_E2E_ACTION=23 >"$out/phone-new-resume.txt" 2>&1; then phone_rc=0; else phone_rc=$?; fi
    shot mac-new-after
    slice="$(tail -n +"$((before + 1))" "$log")"
    if [ "$phone_rc" -eq 0 ] && grep -q 'Connected link:' <<<"$slice" && ! grep -q 'Refused' <<<"$slice"; then
      pass "new-resume"
    else
      fail "new-resume" "phone exit $phone_rc, or no Connected, or a Refused; $(tail1 "$out/phone-new-resume.txt" 5)"
    fi
    sleep 3
    kc=(security find-generic-password -s me.akshitbansal.edgepad -a pairing-keys)
    if "${kc[@]}" >/dev/null 2>&1; then rc=0; else rc=$?; fi
    scheme="$(awk -F'\t' 'NR==1{print $2}' "$support/pairings.txt" 2>/dev/null || true)"
    if [ "$rc" -ne 0 ]; then
      fail "new-keychain" "security exit $rc"
    elif [ "$scheme" != "keychain" ]; then
      fail "new-keychain" "pairings.txt scheme is '$scheme', not keychain"
    else
      pass "new-keychain: security exit 0, scheme keychain"
    fi
    if [ "$(awk -F'\t' 'NR==1{print $4}' "$support/pairings.txt" 2>/dev/null)" = "$(sed -n 4p "$state")" ]; then
      pass "new-device-id"
    else
      fail "new-device-id" "pairings.txt column 4 is not the fake phone's device id"
    fi
    if tail -n +"$((start_mark + 1))" "$log" | grep -q 'accessibility=false'; then
      skip "new-fnN" "app not Accessibility-trusted on this runner"
    else
      shot mac-new-notifications
      skip "new-fnN" "trusted, but a runner cannot assert the notification panel; see mac-new-notifications.png"
    fi
    redacted_copy "$out/support-new"
  else
    for c in $new_checks; do fail "$c" "the new app never listened on $port"; done
  fi
  quit_app
fi

# 8. Finish: logs only, no key. The state file stays in RUNNER_TEMP.
cp "$HOME"/Library/Logs/Edgepad/edgepad.log* "$out/logs/" 2>/dev/null || true
pkill -x Edgepad >/dev/null 2>&1 || true
# Nothing secret may leave: pairing keys seen while redacting, and the token.
# Empty lines are left out above: an empty pattern would match every file (a Keychain row's key column is empty).
leaked=""
if [ -s "$keys" ]; then
  leaked="$(grep -rlF -f "$keys" "$out" 2>/dev/null || true)"
  if [ -n "$leaked" ]; then
    echo "$leaked" | xargs rm -f
    fail "secrets-in-output" "a pairing key was found in e2e-out and the file was deleted"
  fi
fi
if [ -n "${GH_TOKEN:-}" ]; then
  leaked="$(grep -rlF "$GH_TOKEN" "$out" 2>/dev/null || true)"
  if [ -n "$leaked" ]; then
    echo "$leaked" | xargs rm -f
    fail "secrets-in-output" "GH_TOKEN was found in e2e-out and the file was deleted"
  fi
fi
if grep -q '^FAIL' "$out/summary.txt"; then failed=1; fi
exit "$failed"
