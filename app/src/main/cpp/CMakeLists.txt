cmake_minimum_required(VERSION 3.22.1)
project(yaime_rime LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

if(NOT DEFINED YAIME_PREBUILT_DIR)
    message(FATAL_ERROR "YAIME_PREBUILT_DIR must be set to third_party/fcitx5-prebuilt")
endif()

if(NOT EXISTS "${YAIME_PREBUILT_DIR}/librime/${ANDROID_ABI}/lib/librime.a")
    message(FATAL_ERROR "Missing prebuilt librime at ${YAIME_PREBUILT_DIR}. Run ./scripts/fetch_librime_prebuilt.sh first.")
endif()

set(PREBUILT_ABI_ROOT "${YAIME_PREBUILT_DIR}")

function(yaime_add_static_lib target_name sub_dir lib_file)
    add_library(${target_name} STATIC IMPORTED)
    set_target_properties(${target_name} PROPERTIES
        IMPORTED_LOCATION "${PREBUILT_ABI_ROOT}/${sub_dir}/${ANDROID_ABI}/lib/${lib_file}"
    )
endfunction()

yaime_add_static_lib(prebuilt_rime librime librime.a)
yaime_add_static_lib(prebuilt_lua lua liblua_static.a)
yaime_add_static_lib(prebuilt_opencc opencc libopencc.a)
yaime_add_static_lib(prebuilt_marisa marisa libmarisa.a)
yaime_add_static_lib(prebuilt_yaml_cpp yaml-cpp libyaml-cpp.a)
yaime_add_static_lib(prebuilt_leveldb leveldb libleveldb.a)
yaime_add_static_lib(prebuilt_glog glog libglog.a)
yaime_add_static_lib(prebuilt_boost_iostreams boost libboost_iostreams.a)
yaime_add_static_lib(prebuilt_boost_container boost libboost_container.a)
yaime_add_static_lib(prebuilt_boost_random boost libboost_random.a)

if(NOT DEFINED YAIME_DISTRIBUTION_VERSION OR YAIME_DISTRIBUTION_VERSION STREQUAL "")
    set(YAIME_DISTRIBUTION_VERSION "unknown")
endif()

add_library(yaime_rime SHARED
    yaime_rime_jni.cpp
)

target_compile_definitions(yaime_rime PRIVATE
    YAIME_DISTRIBUTION_VERSION="${YAIME_DISTRIBUTION_VERSION}"
)

target_include_directories(yaime_rime PRIVATE
    "${PREBUILT_ABI_ROOT}/librime/${ANDROID_ABI}/include"
)

# Force whole-archive on librime.a so RIME_MODULE_INITIALIZER constructors (core, dict, gears, lua) are retained.
target_link_libraries(yaime_rime
    -Wl,--whole-archive
    prebuilt_rime
    -Wl,--no-whole-archive
    prebuilt_lua
    prebuilt_opencc
    prebuilt_marisa
    prebuilt_yaml_cpp
    prebuilt_leveldb
    prebuilt_glog
    prebuilt_boost_iostreams
    prebuilt_boost_container
    prebuilt_boost_random
    z
    log
    android
)
