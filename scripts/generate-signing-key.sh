#!/usr/bin/env bash
set -euo pipefail

repo_root=$(cd "$(dirname "$0")/.." && pwd)
signing_dir="$repo_root/.signing"
keystore="$signing_dir/libretv-mobile-release.p12"
properties="$signing_dir/signing.properties"
alias_name="libretv-mobile"

if [ -e "$keystore" ] || [ -e "$properties" ]; then
  echo "Signing material already exists under $signing_dir; refusing to overwrite." >&2
  exit 1
fi

mkdir -p "$signing_dir"
chmod 700 "$signing_dir"
umask 077
password=$(openssl rand -hex 24)

keytool -genkeypair \
  -keystore "$keystore" \
  -storetype PKCS12 \
  -alias "$alias_name" \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -storepass "$password" \
  -keypass "$password" \
  -dname "CN=LibreTV Mobile,OU=Personal,O=LibreTV Mobile,L=Shanghai,ST=Shanghai,C=CN"

cat > "$properties" <<PROPERTIES
keystore=$keystore
storePassword=$password
keyAlias=$alias_name
keyPassword=$password
PROPERTIES
chmod 600 "$keystore" "$properties"

cat <<EOF
Generated signing material:
  keystore: $keystore
  properties: $properties

Back up these files outside the repository. The password is not printed.

GitHub Actions Secrets to configure:
  ANDROID_KEYSTORE_BASE64
  ANDROID_KEYSTORE_PASSWORD
  ANDROID_KEY_ALIAS
  ANDROID_KEY_PASSWORD
