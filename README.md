# 잠깐만

웹툰과 게임 결제 전에 10초 멈추고 내 기록을 보여 주는 웹앱. 계획서의 0단계(기준값)와 1단계(웹앱)를 만든 것이다.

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
