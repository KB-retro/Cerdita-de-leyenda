# libmain.so = zelda3 (third_party/zelda3, con tools/patches) + puente Android; libSDL2.so = SDL2.
cmake_minimum_required(VERSION 3.22)
project(cerdita C)

set(ROOT ${CMAKE_CURRENT_SOURCE_DIR}/../../../../..)
set(Z3 ${ROOT}/third_party/zelda3)
if(NOT EXISTS ${Z3}/src/main.c)
  message(FATAL_ERROR "Faltan las dependencias: ejecuta tools/fetch_deps.sh")
endif()

set(SDL_STATIC OFF CACHE BOOL "" FORCE)
set(SDL_SHARED ON CACHE BOOL "" FORCE)
set(SDL_TEST OFF CACHE BOOL "" FORCE)
add_subdirectory(${ROOT}/third_party/SDL ${CMAKE_BINARY_DIR}/SDL)

file(GLOB Z3_SRC ${Z3}/src/*.c ${Z3}/snes/*.c)
add_library(main SHARED
  ${Z3_SRC}
  ${Z3}/third_party/gl_core/gl_core_3_1.c
  ${Z3}/third_party/opus-1.3.1-stripped/opus_decoder_amalgam.c
  port_main.c)
target_include_directories(main PRIVATE ${Z3})
target_compile_definitions(main PRIVATE SYSTEM_VOLUME_MIXER_AVAILABLE=0)
target_compile_options(main PRIVATE -O2 -fno-strict-aliasing -Wno-everything)
target_link_libraries(main PRIVATE SDL2::SDL2 log m)
