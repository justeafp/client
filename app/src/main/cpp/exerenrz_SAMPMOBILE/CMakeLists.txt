project(exerenrz_SAMPMOBILE)

set(CMAKE_CXX_STANDARD 20)

if (${ANDROID_ABI} STREQUAL "armeabi-v7a")
    add_definitions(-DVER_x32=true)
elseif (${ANDROID_ABI} STREQUAL "arm64-v8a")
    add_definitions(-DVER_x32=false)
endif ()

file(GLOB INCLUDE_FILES CONFIGURE_DEPENDS
        *.h
        Game/*.h
        Game/**/*.h
        Java/*.h
        Net/*.h
        UI/*.h
        UI/**/*.h
        UI/**/**/*.h
        Voice/*.h
        Voice/**/*.h
        Voice/**/**/*.h
        CEF/*.h
)

file(GLOB SOURCE_FILES CONFIGURE_DEPENDS
        *.cpp
        Game/*.cpp
        Game/AdjustableHUDHook.cpp
        Game/**/*.cpp
        Java/*.cpp
        Net/*.cpp
        UI/*.cpp
        UI/**/*.cpp
        UI/**/**/*.cpp
        Voice/*.cpp
        Voice/**/*.cpp
        Voice/**/**/*.cpp
        CEF/*.cpp
)

add_library(${PROJECT_NAME} SHARED
        ${INCLUDE_FILES}
        ${SOURCE_FILES})

target_link_libraries(${PROJECT_NAME} PRIVATE
        android
        EGL
        GLESv2
        Memory
        GameSA
        imgui
        rapidjson
        RakNet
        Encoding
        opus
        obfuscator
        bass
        opencv
        sodium
        kcp
        tiny_aes
        z
        spdlog::spdlog)

target_compile_options(${PROJECT_NAME} PRIVATE
        -w # Disable warnings
        -O3 # Optimize
        -fexceptions # Enable exceptions
        -fstack-protector # Stack protector
#        -fvisibility=hidden # Hide symbols
#        -fvisibility-inlines-hidden # Hide inline symbols
)

target_compile_definitions(${PROJECT_NAME} PRIVATE RAKSAMP_CLIENT)

target_link_options(${PROJECT_NAME} PRIVATE
        "-Wl,-z,max-page-size=16384")

if (PERF)
    target_compile_definitions(${PROJECT_NAME} PRIVATE EXRN_PERF=1)
endif()
if (PERF_LOG)
    target_compile_definitions(${PROJECT_NAME} PRIVATE EXRN_PERF_LOG=1)
endif()

# Discord Social SDK (proprietary, tidak di-commit). Aktifkan bila header & library
# tersedia di app/libs/discord_sdk/include/discordpp.h dan app/libs/discord_sdk/<ABI>/libdiscord_partner_sdk.so.
set(EXSAMP_DISCORD_SDK_DIR "${CMAKE_SOURCE_DIR}/../../../libs/discord_sdk" CACHE PATH "Optional Discord Social SDK C++ package")
if (EXISTS "${EXSAMP_DISCORD_SDK_DIR}/include/discordpp.h")
    target_include_directories(${PROJECT_NAME} PRIVATE "${EXSAMP_DISCORD_SDK_DIR}/include")
    target_compile_definitions(${PROJECT_NAME} PRIVATE EXSAMP_HAS_DISCORD_SDK=1)
    target_link_libraries(${PROJECT_NAME} PRIVATE "${EXSAMP_DISCORD_SDK_DIR}/${ANDROID_ABI}/libdiscord_partner_sdk.so")
    message(STATUS "Discord Social SDK enabled from ${EXSAMP_DISCORD_SDK_DIR}")
else()
    message(STATUS "Discord Social SDK not found; Discord bridge built as no-op stub")
endif()

add_subdirectory(Memory)
add_subdirectory(Deps)
add_subdirectory(GameSA)