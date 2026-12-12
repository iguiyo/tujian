cmake_minimum_required(VERSION 3.22.1)
project(llama_jni CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# 只构建 llama + mtmd（多模态 libmtmd），不构建 CLI/server/tests 等工具，控制 so 体积
set(LLAMA_BUILD_COMMON   OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER   OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP      OFF CACHE BOOL "" FORCE)
# mtmd 必须显式开启：LLAMA_BUILD_TOOLS=OFF 时不会自动加入 tools/mtmd
set(LLAMA_BUILD_MTMD     ON  CACHE BOOL "" FORCE)
# 视频输入依赖 ffmpeg 可执行文件，Android 上没有，关闭以省体积
set(MTMD_VIDEO           OFF CACHE BOOL "" FORCE)

# 需要将 llama.cpp 源码放在 app/src/main/cpp/llama.cpp（git submodule 或手动解压）
add_subdirectory(${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp ${CMAKE_CURRENT_BINARY_DIR}/llama.cpp)

find_library(log-lib log)

add_library(llama_jni SHARED llama_jni.cpp)
target_include_directories(llama_jni PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp/tools/mtmd)
target_link_libraries(llama_jni llama mtmd ${log-lib})
