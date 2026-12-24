#!/usr/bin/env bash
# Android SDK(dl.google.com) 없이 APK를 만든다. 필요한 것:
#   aapt2, zipalign, apksigner (Ubuntu: apt install aapt zipalign apksigner), JDK 17+
#   TOOLS 폴더: kotlinc/ (GitHub 릴리스), r8.jar (storage.googleapis.com/r8-releases), android-all-14.jar (Maven Central, org.robolectric)
# 서명: KEYSTORE, KEYSTORE_PASS 환경변수. 같은 키로 서명해야 기존 앱 위에 업데이트된다.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd); TOOLS=${TOOLS:-/opt/nago}; OUT=${OUT:-$ROOT/build/offline}
# android-all 에는 java.* 이 빠져 있어 R8에는 JDK도 함께 알려 준다
JDK=${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")}
SRC=$ROOT/app/src/main; ANDROID=$TOOLS/android-all-14.jar
V=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' "$ROOT/app/build.gradle.kts"); C=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' "$ROOT/app/build.gradle.kts")
rm -rf "$OUT"; mkdir -p "$OUT"/{gen,kt,r,dex}
sed -e 's/<manifest /<manifest package="kr.nago.calendar" /' -e 's/${applicationId}/kr.nago.calendar/' "$SRC/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
# FLAVOR=full 이면 곡 정보를 읽는 서비스를 매니페스트에 더한다
FLAVOR=${FLAVOR:-basic}
if [ "$FLAVOR" = full ]; then python3 - "$OUT/AndroidManifest.xml" "$ROOT/app/src/full/AndroidManifest.xml" <<'P'
import re, sys
f = sys.argv[1]; s = open(f).read(); add = re.search(r'<application>(.*)</application>', open(sys.argv[2]).read(), re.S).group(1)
open(f, 'w').write(s.replace('</application>', add + '</application>'))
P
fi
aapt2 compile --dir "$SRC/res" -o "$OUT/res.zip"
aapt2 link -I "$ANDROID" --manifest "$OUT/AndroidManifest.xml" -A "$SRC/assets" --java "$OUT/gen" --proguard "$OUT/keep.txt" \
  --min-sdk-version 26 --target-sdk-version 34 --version-code "$C" --version-name "$V" --auto-add-overlay -o "$OUT/base.apk" "$OUT/res.zip"
"$TOOLS/kotlinc/bin/kotlinc" -nowarn -jvm-target 17 -no-reflect -Xlambdas=class -Xsam-conversions=class -cp "$ANDROID" -d "$OUT/kt" "$SRC/java" "$OUT/gen" 2>&1 | grep -v "^Picked up\|^warning:" || true
[ -f "$OUT/kt/kr/nago/calendar/App.class" ] || { echo "컴파일 실패"; exit 1; }
javac -nowarn --release 17 -d "$OUT/r" $(find "$OUT/gen" -name '*.java') 2>&1 | grep -v "^Picked up" || true
[ "${1:-}" = classes ] && exit 0
(cd "$OUT/kt" && zip -qr "$OUT/app.jar" . && cd "$OUT/r" && zip -qr "$OUT/app.jar" .)
java -cp "$TOOLS/r8.jar" com.android.tools.r8.R8 --release --min-api 26 --lib "$ANDROID" --lib "$JDK" --pg-conf "$OUT/keep.txt" --pg-conf "$ROOT/app/proguard-rules.pro" \
  --pg-map-output "$OUT/mapping.txt" --output "$OUT/dex" "$OUT/app.jar" "$TOOLS/kotlinc/lib/kotlin-stdlib.jar" 2>&1 | grep -v "^Picked up" || true
cp "$OUT/base.apk" "$OUT/un.apk"; (cd "$OUT/dex" && zip -q "$OUT/un.apk" classes*.dex)
zipalign -f 4 "$OUT/un.apk" "$OUT/aligned.apk"
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KEYSTORE_PASS" --ks-key-alias nago --min-sdk-version 26 --out "$OUT/nago-calendar-$V-$FLAVOR.apk" "$OUT/aligned.apk"
apksigner verify --min-sdk-version 26 "$OUT/nago-calendar-$V-$FLAVOR.apk"; ls -la "$OUT/nago-calendar-$V-$FLAVOR.apk"
