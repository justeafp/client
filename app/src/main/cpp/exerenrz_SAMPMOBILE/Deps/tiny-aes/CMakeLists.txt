project(tiny_aes C)

add_library(tiny_aes STATIC aes.c aes.h)

target_include_directories(tiny_aes PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")

target_compile_options(tiny_aes PRIVATE -w -O2)
