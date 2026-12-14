cmake_minimum_required(VERSION 3.22.1)
project(mir2engine LANGUAGES CXX)

add_library(mir2engine SHARED native_engine.cpp)
target_compile_features(mir2engine PRIVATE cxx_std_17)
target_compile_options(mir2engine PRIVATE -Wall -Wextra -Werror)
find_library(log-lib log)
find_library(gles-lib GLESv2)
target_link_libraries(mir2engine PRIVATE ${log-lib} ${gles-lib})
