cmake_minimum_required(VERSION 3.22.1)
project(qscpicker LANGUAGES CXX)

add_library(qscpicker SHARED
    picker_native.cpp
)

target_compile_features(qscpicker PRIVATE cxx_std_17)

find_library(jnigraphics-lib jnigraphics)

target_link_libraries(qscpicker
    ${jnigraphics-lib}
)
