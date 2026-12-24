cmake_minimum_required(VERSION 3.22.1)

project(exerenrz_SAMPMOBILE)

option(PERF "Build with performance instrumentation enabled" OFF)
option(PERF_LOG "Build with per-frame perf log to file enabled (implies PERF)" OFF)

if (PERF_LOG)
    set(PERF ON)
endif()

add_subdirectory(exerenrz_SAMPMOBILE)
add_subdirectory(SocialClub)
