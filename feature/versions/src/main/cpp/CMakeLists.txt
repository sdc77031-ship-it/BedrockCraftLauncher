cmake_minimum_required(VERSION 3.22.1)
project(bcl_loader LANGUAGES CXX)

add_library(bcl_loader SHARED bcl_loader.cpp)

target_compile_features(bcl_loader PRIVATE cxx_std_20)
target_compile_options(bcl_loader PRIVATE -Wall -Wextra -fPIC)

# Enforce 16KB ELF PT_LOAD alignment for Android 15/16 compatibility and drop DWARF debug sections
target_link_options(bcl_loader PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,--strip-debug")

find_library(LOG_LIB log REQUIRED)
find_library(DL_LIB dl REQUIRED)
find_library(ANDROID_LIB android REQUIRED)

target_link_libraries(bcl_loader PRIVATE
    ${LOG_LIB}
    ${DL_LIB}
    ${ANDROID_LIB}
)
