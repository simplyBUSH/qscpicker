cmake_minimum_required(VERSION 3.22.1)
project(cpicker LANGUAGES CXX)

add_library(cpicker SHARED
    picker_native.cpp
)

target_compile_features(cpicker PRIVATE cxx_std_17)

find_library(jnigraphics-lib jnigraphics)

target_link_libraries(cpicker
    ${jnigraphics-lib}
)
