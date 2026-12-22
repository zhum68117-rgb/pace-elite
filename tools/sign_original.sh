#!/bin/bash
# Produce an update specifically for the supplied v3.6.0 APK, only with its original local key.
set -euo pipefail
if [[ $# -lt 1 ]]; then echo "用法: bash sign_original.sh 标准版.apk [原版debug.keystore路径]"; exit 2; fi
apk="$1"
store="${2:-$HOME/.android/debug.keystore}"
expected=6452e98cdce1069e9bafa9f47611a03e370e6b43bcf48863dbeb32f867ecc9e0
if [[ -d /tmp/pace36tools/jdk/Contents/Home && -d /tmp/pace36tools/sdk/build-tools/36.0.0 ]]; then
  export JAVA_HOME="${JAVA_HOME:-/tmp/pace36tools/jdk/Contents/Home}"
  export ANDROID_HOME="${ANDROID_HOME:-/tmp/pace36tools/sdk}"
fi
export PATH="${JAVA_HOME:-}/bin:${ANDROID_HOME:-}/build-tools/36.0.0:$PATH"
for tool in keytool apksigner aapt2 shasum; do command -v "$tool" >/dev/null || { echo "缺少工具 $tool"; exit 1; }; done
[[ -f "$apk" && -f "$store" ]] || { echo "缺少标准 APK 或原始签名库。"; exit 1; }
identity() { aapt2 dump badging "$1" | sed -n "s/^package: name='\\([^']*\\)' versionCode='\\([0-9]*\\)'.*/\\1 \\2/p"; }
read -r package code <<< "$(identity "$apk")"
[[ "$package" == com.pace.elite && "$code" -gt 35 ]] || { echo "必须使用高于 3.6.0 的标准包"; exit 1; }
apksigner verify "$apk"
tmp=$(mktemp -d)
trap 'rm -f "$tmp/cert.der" "$tmp/signed.apk" "$tmp/signed.apk.idsig"; rmdir "$tmp"' EXIT
# Only the public fingerprint is exported. The signing key never leaves the local keystore.
aliasName="${PACE_KEY_ALIAS:-androiddebugkey}"
export PACE_STORE_PASS="${PACE_STORE_PASS:-android}"
keytool -exportcert -alias "$aliasName" -keystore "$store" -storepass:env PACE_STORE_PASS -file "$tmp/cert.der"
hash=$(shasum -a 256 "$tmp/cert.der" | awk '{print $1}')
if [[ "$hash" != "$expected" ]]; then
  echo "证书与交接的 v3.6.0 不符，已停止，未生成覆盖包。"
  exit 1
fi
apksigner sign --ks "$store" --ks-key-alias "$aliasName" --ks-pass env:PACE_STORE_PASS --out "$tmp/signed.apk" "$apk"
[[ "$(apksigner verify --print-certs "$tmp/signed.apk" | awk '/certificate SHA-256 digest:/{print $NF}')" == "$expected" ]] || { echo "签名或包名校验不通过，已停止。"; exit 1; }
[[ "$(identity "$tmp/signed.apk")" == "$package $code" ]] || { echo "签名或包名校验不通过，已停止。"; exit 1; }
dest="${apk%.apk}-original-verified.apk"
mv "$tmp/signed.apk" "$dest"
echo "已确认原版签名、包名与递增版本号，覆盖包位于 $dest"
