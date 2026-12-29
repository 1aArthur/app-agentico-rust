# Ponte JNI entre o shell Kotlin e as bibliotecas Rust (agent-core/agent-3d).
# Requer NDK. O .so do Rust e gerado com:
#   cargo ndk -t aarch64-linux-android build --release
# e copiado para jniLibs/arm64-v8a/libagent_3d.so (ver README).
cmake_minimum_required(VERSION 3.22.1)
project(agent_3d_bridge)

add_library(agent_3d SHARED bridge.cpp)

find_library(log-lib log)
target_link_libraries(agent_3d ${log-lib})
