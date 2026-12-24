#!/usr/bin/env bash
# R8로 줄인 결과를 클래스 파일로도 뽑아 SmokeTest를 돌린다. build_offline.sh 전체 빌드와 test_offline.sh 뒤에 실행한다.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd); TOOLS=${TOOLS:-/opt/nago}; REL=${REL:-$ROOT/build/offline}; T=${T:-$ROOT/build/offline/test}; RL=$TOOLS/rl
JDK=${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")}; A=$TOOLS/android-all-14.jar
java -cp "$TOOLS/r8.jar" com.android.tools.r8.R8 --classfile --release --lib "$A" --lib "$JDK" --pg-conf "$REL/keep.txt" --pg-conf "$ROOT/app/proguard-rules.pro" --output "$REL/small0.jar" "$REL/app.jar" "$TOOLS/kotlinc/lib/kotlin-stdlib.jar" 2>&1 | grep -v "^Picked up" || true
java -cp "$(echo "$RL"/lib/asm*.jar | tr ' ' ':')" "$ROOT/tools/Relocate.java" "$REL/small0.jar" "$REL/small.jar" 2>&1 | grep -v "^Picked up" || true
CP="$REL/small.jar:$REL/r:$RL/stubc:$(echo "$RL"/lib/*.jar | tr ' ' ':'):$A"
rm -rf "$REL/smoke"; mkdir -p "$REL/smoke"; cp -r "$T/com" "$REL/smoke/"
javac -nowarn -d "$REL/smoke" -cp "$CP" "$ROOT/app/src/test/java/kr/nago/calendar/SmokeTest.java" 2>&1 | grep -v "^Picked up\|^Note" || true
java -Xmx2g -cp "$REL/smoke:$CP" -Drobolectric.offline=true -Drobolectric.dependency.dir="$RL/sdk" -Drobolectric.usePreinstrumentedJars=false \
  --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED --add-opens java.base/java.io=ALL-UNNAMED org.junit.runner.JUnitCore kr.nago.calendar.SmokeTest 2>&1 | grep -v "^Picked up"
