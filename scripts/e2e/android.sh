#!/usr/bin/env bash
# Phone-side helpers for the end-to-end scripts. Sourced, never run. Drives the emulator through adb and
# uiautomator only: the app is not modified for tests.
# shellcheck shell=bash

OUT="${OUT:-e2e-out}"
PKG=me.akshitbansal.edgepad
SUMMARY="$OUT/summary.txt"

# rec PASS|FAIL|SKIP <check> [reason]: one line per check, so nothing is omitted silently.
rec() {
  local verdict="$1" check="$2" reason="${3:-}"
  if [ -n "$reason" ]; then
    echo "$verdict $check: $reason" >>"$SUMMARY"
  else
    echo "$verdict $check" >>"$SUMMARY"
  fi
  echo "[e2e] $verdict $check${reason:+: $reason}" >&2
}

# The raw accessibility tree. Bounded: a hung adb must not eat the job's timeout.
dump() {
  timeout 30 adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 || true
  timeout 30 adb exec-out cat /sdcard/u.xml 2>/dev/null | tr -d '\r' || true
}

shot() {
  timeout 30 adb exec-out screencap -p >"$OUT/$1.png" 2>/dev/null || true
}

# diag <label>: what a person would want to see after a timeout. Callers add their own log tail.
diag() {
  dump >"$OUT/ui-$1.xml"
  shot "ui-$1"
}

# node_bounds <needle> [class]: "x1 y1 x2 y2" of the first node whose text or content-desc equals the needle,
# or (with a class and an empty needle) the first node of that class.
node_bounds() {
  local needle="$1" class="${2:-}"
  dump | sed 's/<node /\n<node /g' | awk -v t="$needle" -v c="$class" '
    c != "" && index($0, "class=\"" c "\"") { print; exit }
    c == "" && (index($0, "text=\"" t "\"") || index($0, "content-desc=\"" t "\"")) { print; exit }' |
    sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p' || true
}

# tap_bounds "x1 y1 x2 y2": tap the middle.
tap_bounds() {
  local x1 y1 x2 y2
  read -r x1 y1 x2 y2 <<<"$1"
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}

# tap_text <text> <label>: up to 20 tries, 1 s apart. On failure: dump + screenshot, return 1.
tap_text() {
  local text="$1" label="$2" b i
  for i in $(seq 1 20); do
    b="$(node_bounds "$text")"
    if [ -n "$b" ]; then
      tap_bounds "$b"
      return 0
    fi
    sleep 1
  done
  diag "$label"
  return 1
}

# tap_edit <label>: tap the first EditText (the address dialog has one).
tap_edit() {
  local b i
  for i in $(seq 1 20); do
    b="$(node_bounds "" android.widget.EditText)"
    if [ -n "$b" ]; then
      tap_bounds "$b"
      return 0
    fi
    sleep 1
  done
  diag "$1"
  return 1
}

# type_address <host>: adb input text takes dots; spaces would need %s, so none are used.
type_address() {
  adb shell input text "$1"
}

# code_from_dump: the six digits from the content-desc "Pairing code: 1 2 3 4 5 6", or nothing.
# The screen is FLAG_SECURE, so a screenshot is black; the accessibility tree is the only source.
code_from_dump() {
  local c
  c="$(dump | grep -oE 'content-desc="Pairing code: [0-9 ]+"' | head -1 | sed -E 's/.*: //; s/"//; s/ //g' || true)"
  if printf '%s' "$c" | grep -qE '^[0-9]{6}$'; then
    printf '%s\n' "$c"
  fi
}

# phone_screen_size: "W H", portrait-or-landscape as the device reports it now.
phone_screen_size() {
  adb shell wm size | tr -d '\r' | sed -nE 's/.*: ([0-9]+)x([0-9]+).*/\1 \2/p' | tail -1
}

# pass_first_run <label>: get from a fresh launch to the connection picker. Handles the opening splash
# ("Tap anywhere to continue"), the intro guide (Skip / Next / Done) and the notification permission dialog.
# Dump + screenshot after every step so a stuck screen is visible in the artifact. Bounded: 25 steps.
pass_first_run() {
  local label="$1" n b t
  for n in $(seq 1 25); do
    b="$(node_bounds "More ways to connect")"
    if [ -n "$b" ]; then return 0; fi
    # An emulator that booted under load can put up "System UI isn't responding" over the app: Android's own shell, not
    # Edgepad, so wait it out. "Edgepad isn't responding" is never tapped away: that is a real failure.
    if node_bounds "System UI isn't responding" | grep -q . && b="$(node_bounds Wait)" && [ -n "$b" ]; then
      diag "$label-step$n"
      echo "[e2e] first-run step $n: System UI was not responding, tapping 'Wait'" >&2
      tap_bounds "$b"
      sleep 2
      continue
    fi
    # The splash has GitHub and Discord buttons: tap only the hint text's own bounds.
    for t in "Tap anywhere to continue" Skip Done Next "While using the app" Allow; do
      b="$(node_bounds "$t")"
      if [ -n "$b" ]; then
        diag "$label-step$n"
        echo "[e2e] first-run step $n: tapping '$t'" >&2
        tap_bounds "$b"
        break
      fi
    done
    sleep 2
  done
  diag "$label-first-run"
  return 1
}

# pass_opening: the opening screen shows once per version (an update shows it again, and so does a launch after one that
# skipped it). Tap past it if it is up within 5 s; otherwise go on.
pass_opening() {
  local b i
  for i in 1 2 3 4 5; do
    b="$(node_bounds "Tap anywhere to continue")"
    if [ -n "$b" ]; then
      echo "[e2e] tapping past the opening screen" >&2
      tap_bounds "$b"
      return 0
    fi
    sleep 1
  done
}

# surface_bounds: "x1 y1 x2 y2" of the laptop control surface (its content-desc starts "Laptop control
# surface", with an optional sound-output suffix), or nothing while another screen is up.
surface_bounds() {
  local nodes
  nodes="$(dump | sed 's/<node /\n<node /g')"
  # The CI dump showed the surface as a bare android.view.View with no content-desc. So when no node on screen
  # has any text, the last plain View is the surface.
  { awk 'index($0, "content-desc=\"Laptop control surface") { print; exit }' <<< "$nodes"
    if ! grep -qE 'text="[^"]+"' <<< "$nodes"; then grep 'class="android.view.View"' <<< "$nodes" | tail -n 1; fi
  } | head -n 1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p' || true
}

# pass_post_pair <label>: after "Codes match" the phone shows "Before you start" (switches, then Start).
# Tap Start or Continue until the control surface is up. Dump + screenshot per step. Bounded: 15 steps.
pass_post_pair() {
  local label="$1" n b
  for n in $(seq 1 15); do
    if [ -n "$(surface_bounds)" ]; then return 0; fi
    b="$(node_bounds Start)"
    [ -n "$b" ] || b="$(node_bounds Continue)"
    if [ -n "$b" ]; then
      diag "$label-post-step$n"
      echo "[e2e] post-pair step $n: tapping Start or Continue" >&2
      tap_bounds "$b"
    fi
    sleep 2
  done
  diag "$label-post-pair"
  return 1
}
