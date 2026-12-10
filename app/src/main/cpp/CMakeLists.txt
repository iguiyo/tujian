cmake_minimum_required(VERSION 3.22.1)
project(llama_jni CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# 需要将 llama.cpp 源码放在 app/src/main/cpp/llama.cpp（git submodule 或手动解压）
add_subdirectory(${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp ${CMAKE_CURRENT_BINARY_DIR}/llama.cpp)

find_library(log-lib log)

add_library(llama_jni SHARED llama_jni.cpp)
target_link_libraries(llama_jni llama ${log-lib})
