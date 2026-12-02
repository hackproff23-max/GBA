cmake_minimum_required(VERSION 3.10)
project(gba)
add_library(gba SHARED emulator.cpp)
target_link_libraries(gba dl log jnigraphics)
