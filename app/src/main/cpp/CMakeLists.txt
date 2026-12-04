cmake_minimum_required(VERSION 3.22.1)
project(capcero_native C CXX)

# Stable Diffusion runs locally through stable-diffusion.cpp. The CI workflow checks
# out this upstream source before invoking CMake.
set(SD_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(SD_BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(SD_WEBP OFF CACHE BOOL "" FORCE)
set(SD_WEBM OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)

add_subdirectory(stable-diffusion.cpp)

add_library(capcero_diffusion SHARED sdjni.cpp)
target_compile_features(capcero_diffusion PRIVATE cxx_std_17)
find_library(log-lib log)
target_link_libraries(capcero_diffusion PRIVATE stable-diffusion ${log-lib})
