#!/usr/bin/env bash
# FLAVOR=full build_offline.sh classes 를 먼저 돌린 뒤(뮤직 테스트가 full 버전의 서비스를 쓴다) Robolectric 테스트를 실행한다. 인자: 테스트 클래스 이름들
# TOOLS/rl 에 robolectric jar(lib/), 구글 저장소가 막힌 곳에서 쓰는 androidx.test 대역(stubc/), 프레임워크(sdk/)가 있어야 한다.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd); TOOLS=${TOOLS:-/opt/nago}; OUT=${OUT:-$ROOT/build/offline}; RL=$TOOLS/rl
CP="$OUT/kt:$OUT/r:$TOOLS/kotlinc/lib/kotlin-stdlib.jar:$RL/stubc:$(echo "$RL"/lib/*.jar | tr ' ' ':')"
if [ "${SKIP:-}" != 1 ]; then
  rm -rf "$OUT/test"; mkdir -p "$OUT/test/com/android/tools"
  "$TOOLS/kotlinc/bin/kotlinc" -nowarn -jvm-target 17 -no-reflect -cp "$CP:$TOOLS/android-all-14.jar" -d "$OUT/test" "$ROOT/app/src/test/java" 2>&1 | grep -v "^Picked up" || true
  printf 'android_merged_assets=%s\nandroid_merged_manifest=%s\nandroid_resource_apk=%s\nandroid_custom_package=kr.nago.calendar\n' "$ROOT/app/src/main/assets" "$OUT/AndroidManifest.xml" "$OUT/base.apk" > "$OUT/test/com/android/tools/test_config.properties"
fi
java -Xmx3g -cp "$OUT/test:$CP:$TOOLS/android-all-14.jar" -Drobolectric.offline=true -Drobolectric.dependency.dir="$RL/sdk" -Drobolectric.usePreinstrumentedJars=false -Drobolectric.graphicsMode=NATIVE \
  -Dshots="${SHOTS:-$OUT/shots}" -Donly="${ONLY:-}" -Dwall="${WALL:-}" --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED --add-opens java.base/java.io=ALL-UNNAMED org.junit.runner.JUnitCore "${@:-kr.nago.calendar.LogicTest}" 2>&1 | grep -v "^Picked up"
