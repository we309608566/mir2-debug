cmake_minimum_required(VERSION 3.22.1)
project(mir2engine LANGUAGES CXX)

add_library(mir2engine SHARED
    NativeEngine.cpp
    EngineCore.cpp
    EngineGraphics.cpp
    engine/assets/ResourceArchive.cpp
    engine/assets/MapAsset.cpp
    engine/assets/DecodeScheduler.cpp
    engine/render/GpuResourceRegistry.cpp
    engine/core/EngineRuntime.cpp
    engine/scene/AndroidFlowScene.cpp
)

target_compile_features(mir2engine PRIVATE cxx_std_17)

find_library(log-lib log)
find_library(gles-lib GLESv2)
target_link_libraries(mir2engine PRIVATE ${gles-lib} ${log-lib})
