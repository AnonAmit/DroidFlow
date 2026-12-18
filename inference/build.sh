#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
ndk="${ANDROID_NDK_HOME:-$sdk/ndk/28.2.13676358}"
export PATH="$sdk/cmake/3.22.1/bin:$PATH"
mkdir -p vendor
if [[ ! -d vendor/llama.cpp ]]; then
  curl --fail --location --retry 3 https://codeload.github.com/ggml-org/llama.cpp/tar.gz/refs/tags/v1.2.0 -o vendor/llama.tar.gz
  echo "37b7738ab4410424bc0534720c39b9cfd0157f2ee99f971b2428f512c386f895  vendor/llama.tar.gz" | sha256sum -c -
  tar xzf vendor/llama.tar.gz -C vendor
  mv vendor/llama.cpp-1.2.0 vendor/llama.cpp
fi
for abi in ${ABIS:-arm64-v8a x86_64}; do
  out="build/$abi"
  cmake -S . -B "$out" -G Ninja -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_static
  cmake --build "$out" --target droidflow --parallel "${JOBS:-2}"
  mkdir -p "build/libs/$abi"
  "$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded \
    -o "build/libs/$abi/libdroidflow.so" "$out/libdroidflow.so"
done
