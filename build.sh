#!/bin/bash
# Build APK manual: aapt2 + kotlinc + d8 + zipalign + apksigner (tanpa Gradle)
set -e
cd "$(dirname "$0")"
export JAVA_HOME="$HOME/workspace/tools/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="$HOME/workspace/tools/android-sdk"
BT="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-35/android.jar"
KOTLINC="$HOME/workspace/tools/kotlinc/bin/kotlinc"
KOTLIN_LIB="$HOME/workspace/tools/kotlinc/lib/kotlin-stdlib.jar"
OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes"

echo "== aapt2 compile+link =="
"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml --java "$OUT/gen" "$OUT/res.zip"

echo "== kotlinc =="
mkdir -p "$OUT/shim"
"$JAVA_HOME/bin/javac" -d "$OUT/shim" src/androidx/collection/ArraySet.java
"$KOTLINC" -classpath "$ANDROID_JAR:libs/tunnel-aar/classes.jar" -d "$OUT/classes.jar" \
  src/com/ploy/musemultiakun/MainActivity.kt src/com/ploy/musemultiakun/BrankasLogika.kt src/com/ploy/musemultiakun/CadanganLogika.kt src/com/ploy/musemultiakun/RilisLogika.kt src/com/ploy/musemultiakun/UnduhanLogika.kt src/com/ploy/musemultiakun/PenyediaFile.kt

echo "== d8 =="
"$BT/d8" --release --min-api 26 --lib "$ANDROID_JAR" \
  --output "$OUT" "$OUT/classes.jar" "$KOTLIN_LIB" libs/tunnel-aar/classes.jar "$OUT/shim/androidx/collection/ArraySet.class"

echo "== masukkan dex + align + sign =="
cp -r libs/tunnel-aar/jni "$OUT/lib"
cd "$OUT" && zip -q unsigned.apk classes.dex && zip -qr unsigned.apk lib && cd ..
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
# Kata sandi keystore TIDAK ditulis di skrip ini (repo publik).
# Sumbernya: env AKUNDECK_KS_PASS, atau file lokal .keystore-pass (diabaikan git).
KS_PASS="${AKUNDECK_KS_PASS:-}"
if [ -z "$KS_PASS" ] && [ -f .keystore-pass ]; then
  KS_PASS="$(tr -d '\r\n' < .keystore-pass)"
fi
if [ -z "$KS_PASS" ]; then
  echo "Kata sandi keystore belum ada. Set env AKUNDECK_KS_PASS atau buat file .keystore-pass (satu baris)." >&2
  exit 1
fi
if [ ! -f keystore.jks ]; then
  # JANGAN buat keystore baru diam-diam: APK bertanda tangan kunci lain
  # tidak bisa install-over versi terpasang (pengguna harus uninstall,
  # sesi login hilang). Pulihkan keystore.jks asli dari tempat aman.
  echo "==============================================================" >&2
  echo "BERHENTI: keystore.jks TIDAK DITEMUKAN." >&2
  echo "Build dibatalkan agar tidak membuat kunci tanda tangan baru" >&2
  echo "diam-diam. APK dengan kunci lain tidak bisa memperbarui" >&2
  echo "AkunDeck yang sudah terpasang di HP pengguna." >&2
  echo "Pulihkan file keystore.jks asli, lalu build lagi." >&2
  echo "Hanya untuk pengembangan baru yang memang belum pernah rilis:" >&2
  echo "  AKUNDECK_BUAT_KEYSTORE_BARU=1 ./build.sh" >&2
  echo "==============================================================" >&2
  if [ "${AKUNDECK_BUAT_KEYSTORE_BARU:-}" != "1" ]; then
    exit 1
  fi
  echo "PERINGATAN: membuat keystore BARU atas permintaan eksplisit." >&2
  keytool -genkeypair -keystore keystore.jks -alias musemultiakun \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -dname "CN=AkunDeck, O=Ploy, C=ID"
fi
"$BT/apksigner" sign --ks keystore.jks --ks-pass "pass:$KS_PASS" \
  --key-pass "pass:$KS_PASS" --out muse-multi-akun.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose muse-multi-akun.apk | head -5
ls -lh muse-multi-akun.apk
