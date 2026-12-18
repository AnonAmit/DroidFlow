cmake_minimum_required(VERSION 3.22)
project(droidflow)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
foreach(opt BUILD_SHARED_LIBS GGML_NATIVE GGML_OPENMP GGML_LLAMAFILE GGML_CPU_KLEIDIAI
        LLAMA_BUILD_COMMON LLAMA_BUILD_TESTS LLAMA_BUILD_EXAMPLES LLAMA_BUILD_TOOLS
        LLAMA_BUILD_SERVER LLAMA_BUILD_MTMD GGML_BUILD_TESTS GGML_BUILD_EXAMPLES)
    set(${opt} OFF CACHE BOOL "" FORCE)
endforeach()
add_subdirectory(vendor/llama.cpp EXCLUDE_FROM_ALL)
add_library(droidflow SHARED bridge.cpp)
target_link_libraries(droidflow PRIVATE llama android log)
target_link_options(droidflow PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,--exclude-libs,ALL")
