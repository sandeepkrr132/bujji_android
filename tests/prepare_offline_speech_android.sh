#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p app/libs/.downloads app/src/main/assets/offline-speech
get() {
    local hash="$1" url="$2" output="$3"
    if [ -f "$output" ] && printf '%s  %s\n' "$hash" "$output" | sha256sum -c --status; then return; fi
    curl -fL --retry 3 --max-time 300 "$url" -o "$output.part"
    printf '%s  %s\n' "$hash" "$output.part" | sha256sum -c
    mv "$output.part" "$output"
}
sherpa=https://github.com/k2-fsa/sherpa-onnx
speech=https://huggingface.co/csndhanasekar/sherpa-onnx-indicconformer-te-int8/resolve/638940e6fe0302e50042e865a26d5e45579ebce5
get 7744a3a8f08f017d59c2d8ed8d9b700345561f5abe9f4e06dc6eaef3a0b977b4 "$sherpa/releases/download/v2.0.3/sherpa-onnx-static-link-onnxruntime-2.0.3.aar" app/libs/.downloads/sherpa-onnx-2.0.3.aar
# The static AAR still ships a separate ONNX runtime for 32-bit x86 only.
# Exclude that unsupported ABI before AGP merges native libs.
cp app/libs/.downloads/sherpa-onnx-2.0.3.aar app/libs/sherpa-onnx-2.0.3.aar
zip -qd app/libs/sherpa-onnx-2.0.3.aar 'jni/x86/*' 'jni/x86/'
get 076cce7dfc7103d35776323c29cb13422be914d58018f625c08cbb0471683359 "$speech/model.int8.onnx?download=true" app/src/main/assets/offline-speech/model.int8.onnx
get 02488cdcc1e893b392b1ba24f47508e7b7c64b117be249a0d09c5d8b65ecdfcb "$speech/tokens.txt" app/src/main/assets/offline-speech/tokens.txt
curl -fL --retry 3 "$speech/LICENSE" -o app/src/main/assets/offline-speech/model-license.txt
curl -fL --retry 3 https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/v2.0.3/LICENSE -o app/src/main/assets/offline-speech/sherpa-license.txt
