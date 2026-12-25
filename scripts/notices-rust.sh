#!/bin/sh
# Appends the licence notices of every crate built into the desktop app to a notices file.
#
#   scripts/notices-rust.sh <out file, appended to>
#
# Every crate cargo resolves for the Windows target, build tools included (a notice too many costs nothing):
# its licence, authors and source, then the licence files its package carries. A package with none gets the
# standard text of its licence. The MPL-2.0 crates are unchanged from crates.io, where their source is, and
# each entry says where. A crate whose text cannot be had fails the script. Needs jq and cargo.
set -eu

out=$1
target=x86_64-pc-windows-msvc
meta=$(mktemp)
list=$(mktemp)
trap 'rm -f "$meta" "$list"' EXIT
(cd desktop && cargo metadata --format-version 1 --locked --filter-platform "$target") >"$meta"
# Fields are split by the unit separator: unlike a tab, it keeps an empty field.
jq -r '[.resolve.nodes[].id] as $ids
    | .packages[] | select(.source != null and (.id as $id | $ids | index($id)))
    | [.name, .version, (.license // ""), (.manifest_path | gsub("\\\\"; "/")), (.repository // ""), (.authors | join(", "))]
    | join("\u001f")' "$meta" | tr -d '\r' | sort >"$list"

# The first packaged file of this name among all the crates: for a licence whose text never varies.
borrow() {
    cut -d "$(printf '\037')" -f 4 "$list" | while read -r manifest; do
        dir=$(dirname "$(cygpath -u "$manifest" 2>/dev/null || printf '%s' "$manifest")")
        found=$(find "$dir" -maxdepth 1 -type f -iname "$1" | head -n 1)
        if [ -n "$found" ] && grep -q "$2" "$found"; then
            printf '%s\n' "$found"
            break
        fi
    done
}
apache=$(borrow 'licen[cs]e*' 'TERMS AND CONDITIONS FOR USE, REPRODUCTION')
mpl=$(borrow 'licen[cs]e*' 'Mozilla Public License Version 2.0')
[ -n "$apache" ] && [ -n "$mpl" ] || {
    echo "notices-rust.sh: no crate carries the Apache-2.0 or the MPL-2.0 text" >&2
    exit 1
}

mit() {
    echo "Copyright (c) ${1:-the authors of the crate}"
    echo
    cat <<'MIT'
Permission is hereby granted, free of charge, to any person obtaining a copy of this software and
associated documentation files (the "Software"), to deal in the Software without restriction, including
without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the
following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial
portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT
LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO
EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER
IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE
USE OR OTHER DEALINGS IN THE SOFTWARE.
MIT
}

count=0
while IFS=$(printf '\037') read -r name ver licence manifest repo authors; do
    dir=$(dirname "$(cygpath -u "$manifest" 2>/dev/null || printf '%s' "$manifest")")
    echo "================================================================================"
    echo "$name $ver (Rust crate, in the desktop app)"
    echo "Licence: ${licence:-see below}"
    [ -z "$authors" ] || echo "$authors"
    echo "https://crates.io/crates/$name/$ver"
    [ -z "$repo" ] || echo "$repo"
    case $licence in
    *MPL-2.0*)
        echo "Used unchanged. Source code: https://crates.io/api/v1/crates/$name/$ver/download"
        ;;
    esac
    echo
    files=$(find "$dir" -maxdepth 1 -type f \( -iname 'licen[cs]e*' -o -iname 'copying*' -o -iname '*notice*' -o -iname 'unlicense*' \) | sort)
    if [ -n "$files" ]; then
        printf '%s\n' "$files" | while read -r f; do
            cat "$f"
            echo
        done
    else
        case $licence in
        *Apache-2.0*) cat "$apache" ;;
        *MIT*) mit "$authors" ;;
        *MPL-2.0*) cat "$mpl" ;;
        *)
            echo "notices-rust.sh: $name $ver ($licence) carries no licence file and has no standard text here" >&2
            exit 1
            ;;
        esac
        echo
    fi
    count=$((count + 1))
done <"$list" >>"$out"

[ "$(grep -c '(Rust crate, in the desktop app)' "$out")" -gt 100 ] || {
    echo "notices-rust.sh: fewer crates than the app is built from" >&2
    exit 1
}
{
    echo "================================================================================"
    echo "Rust standard library (in the desktop app)"
    echo "Licence: MIT OR Apache-2.0"
    echo "https://github.com/rust-lang/rust"
    echo
    cat "$apache"
} >>"$out"
echo "notices: $(grep -c '(Rust crate, in the desktop app)' "$out") crates added to $out"
