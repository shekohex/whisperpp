#!/usr/bin/env bash
# Builds app/src/main/jniLibs/arm64-v8a/libwhisperppasr.so from tinyasr and tinylid (GPL-3.0-or-later) and
# whisperpp_asr.c. The result is committed, so only a change to the engine or the bridge needs this.
# Needs git, a Rust toolchain with the aarch64-linux-android target, and the Android NDK.
# The engine is arm64 only; the app reports on-device dictation as unavailable on the other ABIs.
set -euo pipefail

# The commits Telegram for Android builds (its TMessagesProj/jni/tinyasr and tinylid submodules).
TINYASR_COMMIT=70dc7786290e6481693242ab9f296b6e446576e1
TINYLID_COMMIT=5fea3f090665ecec763589a5b1c5af43595e3e6d
# The app's minSdk.
API=24

here=$(cd "$(dirname "$0")" && pwd)
android=$(cd "$here/../.." && pwd)
work=${TINYASR_WORK:-$android/build/speech}
ndk=${ANDROID_NDK_HOME:-/opt/homebrew/share/android-commandlinetools/ndk/27.1.12297006}
tools=$(echo "$ndk"/toolchains/llvm/prebuilt/*/bin)
out=$android/app/src/main/jniLibs/arm64-v8a

# The sources of one library at its commit, code only: tinyasr's repository holds hundreds of MB of models.
fetch() { # name commit
    local repo=$work/repos/$1
    [ -d "$repo/.git" ] || git clone --quiet --filter=blob:none --no-checkout "https://github.com/dkaraush/$1" "$repo"
    rm -rf "${work:?}/$1"
    mkdir -p "$work/$1"
    git -C "$repo" archive "$2" Cargo.toml include src | tar x -C "$work/$1"
}
fetch tinyasr "$TINYASR_COMMIT"
fetch tinylid "$TINYLID_COMMIT"
rm -rf "${work:?}/bundle"
cp -R "$here/bundle" "$work/bundle"

export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=$tools/aarch64-linux-android$API-clang
export AR_aarch64_linux_android=$tools/llvm-ar
# Panic messages carry source paths; keep the builder's own directories out of the binary.
export RUSTFLAGS="--remap-path-prefix=$work=. --remap-path-prefix=${CARGO_HOME:-$HOME/.cargo}=cargo"
cargo build --manifest-path "$work/bundle/Cargo.toml" --target-dir "$work/target" \
    --release --target aarch64-linux-android

mkdir -p "$out"
"$tools/aarch64-linux-android$API-clang" -shared -fPIC -O2 -Wall -Wextra -Werror \
    -I "$work/tinyasr/include" -I "$work/tinylid/include" "$here/whisperpp_asr.c" \
    "$work/target/aarch64-linux-android/release/libwhisperppspeech.a" \
    -llog -lm -ldl \
    -Wl,-z,max-page-size=16384 -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,--build-id=sha1 \
    -o "$out/libwhisperppasr.so"
"$tools/llvm-strip" --strip-unneeded "$out/libwhisperppasr.so"
ls -l "$out/libwhisperppasr.so"
