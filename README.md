# 잠깐만

결제하기 전에 10초 멈추고 내 기록을 보여 주는 앱.

- **웹앱** (맨 위 폴더): 직접 열어서 쓴다.
- **안드로이드 앱** (`android/`): 배달의민족·네이버·웹툰·게임 등 고른 앱의 결제 화면에서 저절로 뜬다. 화면과 기록은 웹앱을 그대로 넣어 쓴다.

안드로이드 앱은 접근성 권한으로 고른 앱의 화면 글자만 읽는다. 인터넷 권한이 없어 읽은 내용을 밖으로 보낼 수 없다.

## 웹앱

- 열기: `index.html`을 더블클릭하거나, `python -m http.server 8000`을 켜고 http://localhost:8000 접속
- 계산 테스트: `node --test tests/logic.test.js`
- 폰에 설치: https://math3king-pixel.github.io/pause-app/ 을 크롬으로 열고 메뉴(⋮)에서 "홈 화면에 추가"
- 기록은 브라우저의 IndexedDB에만 저장된다. 주소가 바뀌면 기록도 따로 쌓이므로 설정의 내보내기·불러오기로 옮긴다.

| 파일 | 하는 일 |
|---|---|
| `logic.js` | 날짜·합계·주간 요약 계산, 팝업 문구 |
| `db.js` | 저장 |
| `app.js` | 화면과 버튼 동작 |
| `sw.js` | 인터넷 없이 열기 |

## 안드로이드 앱

- 빌드: `cd android && ./gradlew :app:assembleRelease` (JDK는 안드로이드 스튜디오의 `jbr`)
- 감지 테스트: `./gradlew :app:testDebugUnitTest`
- `Detector.kt`: 화면 글자로 결제 직전인지 판단하는 규칙. 새 앱에서 안 뜨면 여기를 고친다.
- `PayWatchService.kt`: 화면 읽기, `Screens.kt`: 화면과 웹앱 연결
- `fakeshop/`: 가상 폰에서 시험할 때 쓰는 가짜 가게
