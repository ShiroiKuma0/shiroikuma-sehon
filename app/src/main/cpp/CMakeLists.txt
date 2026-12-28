# The Kindle bridge of 白い熊 製本: libmobi (LGPL-3.0-or-later) and sehon_mobi.c, as one library.
# libmobi is built without its decryption: no USE_ENCRYPTION, and encryption.c is not among the sources.
cmake_minimum_required(VERSION 3.22.1)
project(sehonmobi C)

file(GLOB MOBI_SOURCES ${CMAKE_CURRENT_SOURCE_DIR}/libmobi/*.c)
add_library(sehonmobi SHARED sehon_mobi.c ${MOBI_SOURCES})
target_include_directories(sehonmobi PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/libmobi)
target_compile_definitions(sehonmobi PRIVATE USE_XMLWRITER USE_MINIZ)
set_target_properties(sehonmobi PROPERTIES C_STANDARD 99)
# Pages of 16 KiB, for the phones that have them; only the JNI entry is seen from outside.
target_link_options(sehonmobi PRIVATE -Wl,-z,max-page-size=16384)
target_link_libraries(sehonmobi m)
