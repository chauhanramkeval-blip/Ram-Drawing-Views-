cmake_minimum_required(VERSION 3.22.1)
project(dwg2dxf_jni LANGUAGES C CXX)

# Optional NDK CMake recipe for bundling open-source LibreDWG (GPLv3).
# Not wired into app/build.gradle.kts by default so standard Gradle and GitHub Actions
# builds succeed without requiring pre-compiled native LibreDWG libraries.
#
# To enable offline native AC1000–AC1032 DWG decoding:
#   1. Cross-compile LibreDWG (`libredwg.a` / `libredwg.so`) for arm64-v8a / armeabi-v7a / x86_64
#      and place headers under `${CMAKE_CURRENT_SOURCE_DIR}/third_party/libredwg/include`
#      and libs under `${CMAKE_CURRENT_SOURCE_DIR}/third_party/libredwg/lib/${ANDROID_ABI}`.
#   2. Add `externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }`
#      in `app/build.gradle.kts`.

set(LIBREDWG_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/third_party/libredwg")

add_library(libredwg SHARED IMPORTED)
set_target_properties(libredwg PROPERTIES
    IMPORTED_LOCATION "${LIBREDWG_ROOT}/lib/${ANDROID_ABI}/libredwg.so"
)

add_library(dwg2dxf_jni SHARED
    libredwg_jni.cpp
)

target_include_directories(dwg2dxf_jni PRIVATE
    "${LIBREDWG_ROOT}/include"
)

find_library(log-lib log)

target_link_libraries(dwg2dxf_jni
    libredwg
    ${log-lib}
)
