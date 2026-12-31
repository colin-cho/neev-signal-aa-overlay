# NEEV 신호등 v0.3.0 — AA 오버레이 허용 수정본 (비상업용 개인 빌드)

> NEEV 신호등 v0.3.0
> 원본 소스 <https://github.com/neev-c5g/neev-signal/tree/v0.3.0>

## 변경 내역
- `car/src/kr/neev/signalcar/SignalReceiver.java`:
  - `onMap()`에서 `"com.mnsoft.navi"` 전면 앱 체크를 제거하고 `power != null && power.isScreenOn()`만 검사하도록 수정.
  - 화면이 켜져 있으면 순정 내비뿐 아니라 안드로이드 오토(`당근파일럿뷰어` 등) 화면 위에도 신호등 팝업이 표시되도록 변경.
  - 상태 안내 문구 `"순정 내비에서 표시"` → `"전체 화면 표시(AA 포함)"`.
- `car/src/kr/neev/signalcar/SignalPopup.java`, `MainActivity.java`:
  - `위치 이동 (드래그)` 버튼 추가: 누르면 설정 창을 뒤로 내려 AA/내비 실제 화면 위에 드래그 가능한 샘플 신호등과 하단 저장 바(`이 위치에 저장` / `기본 위치` / `취소`)를 표시.
  - 저장된 `(x, y)` 좌표를 `SharedPreferences("link")`에 영구 저장(재부팅 후 유지), 평소 주행 중에는 `FLAG_NOT_TOUCHABLE`로 터치 통과 유지.
- `.github/workflows/build-car-dev.yml`:
  - GitHub Actions에서 JDK 17 + Android SDK로 `python3 build.py car --dev`를 자동 빌드해 `NEEV-Signal-Car.apk`와 `NEEV-Signal-NEMESIS-USB.zip`을 Artifact로 추출.

## 사용 전 주의사항
1. **비상업적 개인 용도로만** 사용하세요 (원본 `LICENSE.md` 조건 동일).
2. 기존 `kr.neev.signalcar` 정식 배포본과 서명 키가 다르므로(`--dev` 자체 서명), 설치 전에 **기존 차량용 NEEV 신호등이 깔려 있다면 먼저 삭제** 후 설치하세요.
3. 차량 미디어가 **블루투스 오디오 재생 중**이어야 통신되며, 휴대폰은 **네이버 지도 안전운행**이 전면에 켜져 있어야 합니다(스크린 커튼 활용 가능).
4. **시험용 빌드**입니다. 차량 펌웨어(예: Gen5W V039) 및 AA 출력 레이어에 따라 팝업이 AA 위에 보이거나 가려질 수 있으며, 운전 중에는 반드시 실제 도로 신호를 따르세요.
