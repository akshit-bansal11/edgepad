#!/bin/sh
# Appends the licence notices of the direct connection's library to a notices file, when the library is there to ship.
#
#   scripts/notices-native.sh <out file, appended to>
#
# The texts are the ones the Android app carries too.
set -eu

out=$1
[ -f windows/src/Edgepad/desktop/edgepad_rtc.dll ] || exit 0
licences=android/app/src/main/assets/licenses
for entry in \
    'libdatachannel 0.25.1 and libjuice (MPL-2.0), https://github.com/paullouisageneau/libdatachannel|libdatachannel-libjuice-MPL-2.0.txt' \
    'usrsctp (BSD-3-Clause), https://github.com/paullouisageneau/usrsctp|usrsctp-BSD-3-Clause.txt' \
    'plog (MIT), https://github.com/SergiusTheBest/plog|plog-MIT.txt' \
    'Mbed TLS 3.6.8 (Apache-2.0), https://github.com/Mbed-TLS/mbedtls|MbedTLS-Apache-2.0.txt'; do
    echo "================================================================================"
    echo "${entry%|*}"
    echo
    cat "$licences/${entry#*|}"
    echo
done >>"$out"
