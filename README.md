# 나고캘린더

체크하는 달력. 안드로이드 앱과 홈 화면 위젯입니다. (안드로이드 8.0 이상)

- **일정 = 할일**: 모든 일정을 체크할 수 있고, 매주·매월·매년 반복은 회차마다 따로 체크합니다. 31일 반복은 짧은 달에 말일로 갑니다.
- **한 줄 입력**: `내일 병원 10시`, `1/5 치과`, `매월 10일 보험`
- **위젯 5종**: 올인원, 시계·날씨, 달력, 할일, 뮤직. 위젯마다 테마·밝기·투명도·시계 모양을 따로 고릅니다.
- **테마 6종 × 라이트/다크 × 강조색 6가지**: 플래너 글래스, 소프트 뉴모피즘, 컬러 대시보드, 프로스트 클라우드, 스모크 글래스, 비전 글래스
- **뮤직 컨트롤**: 폰에서 재생 중인 음악의 재생/이전/다음. `full` 버전은 곡 제목·앨범 그림·탐색까지(알림 접근 권한 필요).
- **날씨**: Open-Meteo (키 없음, 지역 좌표만 보냄)
- **알림**: 일정별 알림과 아침 요약
- **폰 캘린더 함께 보기**: 구글·삼성 캘린더를 읽어서 보여주고, 체크는 앱에만 남깁니다.
- **함께 보는 일정**: `.ics` 파일로 보냅니다. 서버가 없으므로 자동으로 맞춰지지는 않습니다.
- **백업**: JSON 내보내기/가져오기. 웹앱 "체크 달력"의 문서 형식도 읽습니다.

## 빌드

두 가지 버전이 있습니다. 데이터와 서명은 같습니다.

- `basic`: 폰에서 APK를 바로 열어 설치하는 버전. 곡 정보는 읽지 않습니다.
- `full`: 곡 정보까지 읽는 버전. "알림 접근"을 선언해서, 폰에서 파일로 설치하면 Google Play 프로텍트의 사기 방지 기능이 막습니다. PC의 adb로 설치합니다.

안드로이드 스튜디오에서 열거나 Gradle 8.9 이상으로 `gradle assembleBasicRelease`. 서명 키는 저장소에 없습니다. `KEYSTORE`(파일 경로), `KEYSTORE_PASS` 환경변수로 주고 별칭은 `nago`입니다. **같은 키로 서명해야** 이미 깔린 앱 위에 업데이트됩니다.

안드로이드 SDK를 받을 수 없는 곳에서는 `tools/`의 스크립트로 만듭니다. 필요한 도구는 각 파일 첫머리에 적혀 있습니다.

| 스크립트 | 하는 일 |
|---|---|
| `tools/build_offline.sh` | aapt2 → kotlinc → R8 → 서명된 APK (`classes`를 붙이면 컴파일만, `FLAVOR=full`이면 full 버전) |
| `tools/test_offline.sh 클래스` | Robolectric 테스트. `ShotTest`는 화면 그림을 `build/offline/shots`에 남김 (`ONLY=w-neu`처럼 고를 수 있음) |
| `tools/smoke_offline.sh` | R8로 줄인 코드로 앱과 위젯을 켜 보는 테스트 |
| `tools/widget_layouts.py`, `tools/icons.py` | 위젯 레이아웃과 아이콘 XML 생성 |

`testImplementation`은 Gradle 파일에 연결해 두지 않았습니다. 테스트는 위 스크립트로 돌립니다.

## 구조 (`app/src/main/java/kr/nago/calendar`)

| 폴더 | 내용 |
|---|---|
| `data` | 일정, 반복 계산, 공휴일(2024~2050, 대체휴일 포함), 한 줄 입력, 저장, 백업, 폰 캘린더 |
| `theme` | 팔레트 6종, 그림자·유리 그리기, 날씨 그림, 달력 그리기. 앱과 위젯이 함께 씀 |
| `ui` | 화면과 시트 |
| `widget` | 위젯(RemoteViews). 구역마다 그림 한 장 + 누르는 칸 |
| `music`, `weather`, `remind` | 뮤직 컨트롤, 날씨, 알림 |

## 라이선스

글꼴 [Pretendard](https://github.com/orioncactus/pretendard) (OFL 1.1), 아이콘 [Lucide](https://lucide.dev) (ISC), 날씨 자료 [Open-Meteo](https://open-meteo.com) (CC BY 4.0). 전문은 `app/src/main/assets/licenses`.
