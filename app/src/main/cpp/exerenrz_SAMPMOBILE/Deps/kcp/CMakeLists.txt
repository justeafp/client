project(kcp C)

add_library(kcp STATIC ikcp.c ikcp.h)

target_include_directories(kcp PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")

target_compile_options(kcp PRIVATE -w -O2)
