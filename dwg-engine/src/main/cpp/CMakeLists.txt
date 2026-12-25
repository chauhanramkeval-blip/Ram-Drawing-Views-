cmake_minimum_required(VERSION 3.22.1)
project(dwgengine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Build toggles passed from dwg-engine/build.gradle.kts:
#   -PenableOdaNative=true -PodaSdkDir=/absolute/path/to/oda/sdk
#   -PenableLibreDwgNative=true -PlibreDwgDir=/absolute/path/to/libredwg
option(ENABLE_ODA_SDK "Link against a licensed local ODA Drawings SDK Android package" OFF)
option(ENABLE_LIBREDWG "Link against a local GPLv3 LibreDWG Android build" OFF)

set(ODA_SDK_DIR "" CACHE PATH "Path to licensed ODA Drawings SDK root directory")
set(LIBREDWG_DIR "" CACHE PATH "Path to prebuilt LibreDWG Android prefix directory")

add_library(dwgengine SHARED
    native-lib.cpp
    dwg-engine-bridge.cpp
)

target_compile_options(dwgengine PRIVATE -fvisibility=hidden -Wall -Wextra)

find_library(LOG_LIB log)
find_library(ANDROID_LIB android)

target_link_libraries(dwgengine PRIVATE
    ${LOG_LIB}
    ${ANDROID_LIB}
)

if(ENABLE_ODA_SDK)
    if(ODA_SDK_DIR STREQUAL "" OR NOT EXISTS "${ODA_SDK_DIR}")
        message(FATAL_ERROR
            "ENABLE_ODA_SDK is ON, but ODA_SDK_DIR ('${ODA_SDK_DIR}') does not exist. "
            "Supply your licensed ODA Drawings SDK Android package via -PodaSdkDir=/path/to/sdk."
        )
    endif()
    message(STATUS "Configuring dwgengine bridge with ODA Drawings SDK at: ${ODA_SDK_DIR}")
    target_compile_definitions(dwgengine PRIVATE DWG_ENGINE_USE_ODA_SDK=1)
    # Include directories and library link entries must match your exact ODA release layout.
    # Add your licensed ODA Drawing/Kernel include dirs and imported .so/.a libraries here.
    target_include_directories(dwgengine PRIVATE
        "${ODA_SDK_DIR}/Kernel/Include"
        "${ODA_SDK_DIR}/Drawing/Include"
    )
    set(ODA_LIB_DIR "${ODA_SDK_DIR}/lib/${ANDROID_ABI}")
    if(EXISTS "${ODA_LIB_DIR}")
        target_link_directories(dwgengine PRIVATE "${ODA_LIB_DIR}")
    else()
        message(WARNING
            "ODA library directory not found for ABI '${ANDROID_ABI}': ${ODA_LIB_DIR}. "
            "Ensure your licensed ODA binaries match abiFilters."
        )
    endif()
elseif(ENABLE_LIBREDWG)
    if(LIBREDWG_DIR STREQUAL "" OR NOT EXISTS "${LIBREDWG_DIR}")
        message(FATAL_ERROR
            "ENABLE_LIBREDWG is ON, but LIBREDWG_DIR ('${LIBREDWG_DIR}') does not exist. "
            "Supply your cross-compiled GPLv3 LibreDWG directory via -PlibreDwgDir=/path/to/libredwg."
        )
    endif()
    message(STATUS "Configuring dwgengine bridge with LibreDWG (GPLv3) at: ${LIBREDWG_DIR}")
    target_compile_definitions(dwgengine PRIVATE DWG_ENGINE_USE_LIBREDWG=1)
    target_include_directories(dwgengine PRIVATE "${LIBREDWG_DIR}/include")
    set(LIBREDWG_SO "${LIBREDWG_DIR}/lib/${ANDROID_ABI}/libredwg.so")
    if(EXISTS "${LIBREDWG_SO}")
        add_library(redwg SHARED IMPORTED)
        set_target_properties(redwg PROPERTIES IMPORTED_LOCATION "${LIBREDWG_SO}")
        target_link_libraries(dwgengine PRIVATE redwg)
    else()
        message(FATAL_ERROR
            "Expected LibreDWG shared library not found for ABI '${ANDROID_ABI}': ${LIBREDWG_SO}"
        )
    endif()
else()
    message(STATUS "Configuring dwgengine unlinked diagnostic bridge (no native CAD SDK enabled).")
    target_compile_definitions(dwgengine PRIVATE DWG_ENGINE_UNLINKED=1)
endif()
