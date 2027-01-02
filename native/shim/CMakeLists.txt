cmake_minimum_required(VERSION 3.24)
project(edgepad_rtc LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# The library and the test side by side, whatever the generator.
set(CMAKE_RUNTIME_OUTPUT_DIRECTORY "${EDGEPAD_DIST}")
set(CMAKE_LIBRARY_OUTPUT_DIRECTORY "${EDGEPAD_DIST}")
set(CMAKE_RUNTIME_OUTPUT_DIRECTORY_RELEASE "${EDGEPAD_DIST}")
set(CMAKE_LIBRARY_OUTPUT_DIRECTORY_RELEASE "${EDGEPAD_DIST}")

add_subdirectory("${LIBDATACHANNEL_DIR}" libdatachannel EXCLUDE_FROM_ALL)

add_library(edgepad_rtc SHARED edgepad_rtc.cpp)
target_compile_definitions(edgepad_rtc PRIVATE EDGEPAD_RTC_BUILD)
# SYSTEM, so the strict warnings below are about the shim and not about the library's headers.
target_include_directories(edgepad_rtc SYSTEM PRIVATE "${LIBDATACHANNEL_DIR}/include")
target_link_libraries(edgepad_rtc PRIVATE datachannel-static)
set_target_properties(edgepad_rtc PROPERTIES CXX_VISIBILITY_PRESET hidden VISIBILITY_INLINES_HIDDEN ON)

add_executable(two_peer_test two_peer_test.cpp)
target_link_libraries(two_peer_test PRIVATE edgepad_rtc)

if(MSVC)
    target_compile_options(edgepad_rtc PRIVATE /W4 /WX /sdl /external:W0)
    target_compile_options(two_peer_test PRIVATE /W4 /WX)
    target_link_options(edgepad_rtc PRIVATE /guard:cf /CETCOMPAT /DYNAMICBASE /NXCOMPAT /HIGHENTROPYVA)
    target_compile_definitions(edgepad_rtc PRIVATE NOMINMAX WIN32_LEAN_AND_MEAN)
    target_link_libraries(edgepad_rtc PRIVATE bcrypt)
else()
    target_compile_options(edgepad_rtc PRIVATE -Wall -Wextra -Werror)
    target_compile_options(two_peer_test PRIVATE -Wall -Wextra -Werror)
    # Nothing of the static libraries is visible from outside: only the shim's own exports.
    if(ANDROID)
        target_sources(edgepad_rtc PRIVATE jni.cpp)
        target_link_options(edgepad_rtc PRIVATE "-Wl,--version-script=${CMAKE_CURRENT_SOURCE_DIR}/exports-android.map")
    else()
        target_link_options(edgepad_rtc PRIVATE "-Wl,--version-script=${CMAKE_CURRENT_SOURCE_DIR}/exports.map")
    endif()
endif()
