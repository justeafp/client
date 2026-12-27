project(libsodium C)

file(GLOB_RECURSE LIBSODIUM_SRC
        CONFIGURE_DEPENDS
        "src/libsodium/*.c")

file(GLOB_RECURSE LIBSODIUM_HDR
        CONFIGURE_DEPENDS
        "src/libsodium/include/*.h")

add_library(sodium STATIC ${LIBSODIUM_SRC} ${LIBSODIUM_HDR})

target_include_directories(sodium PUBLIC
        "${CMAKE_CURRENT_SOURCE_DIR}/src/libsodium/include"
        "${CMAKE_CURRENT_SOURCE_DIR}/src/libsodium/include/sodium")

target_compile_definitions(sodium PUBLIC SODIUM_STATIC=1)

target_compile_options(sodium PRIVATE
        -w
        -O2
        -fstack-protector)
