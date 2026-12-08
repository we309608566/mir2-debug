cmake_minimum_required(VERSION 3.22)
project(mir2_engine_core_tests LANGUAGES CXX)

enable_testing()
add_executable(mir2_engine_core_tests
    ../android-engine/app/src/main/cpp/EngineCore.cpp
    EngineCoreTests.cpp
)
target_compile_features(mir2_engine_core_tests PRIVATE cxx_std_17)
target_include_directories(mir2_engine_core_tests PRIVATE
    ../android-engine/app/src/main/cpp
)
if(MSVC)
    target_compile_options(mir2_engine_core_tests PRIVATE /W4)
else()
    target_compile_options(mir2_engine_core_tests PRIVATE -Wall -Wextra -Wpedantic)
endif()
add_test(NAME mir2_engine_core_tests COMMAND mir2_engine_core_tests)
