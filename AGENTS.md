# 로고스박스 — 다음 세션이 읽을 것

제품은 로고스박스다. 이 저장소 이름은 바꾸지 않는다. 폰 수정은 **`logosbox/android`에서만** 한다. `main`에서 시작하지 않는다.

## 지금 상태

- 브랜치: `logosbox/android`
- 최신 수정: `logosbox/android` 5.26.85. 호출되지 않는 진단 코드는 넣지 않는다.
- 버전 파일: `church-tv-mod/logosbox_version.properties`
- `versionCode`와 `versionName`은 같이 올린다. 자바에 버전을 하드코딩하지 않는다. `patch.py`가 이 파일을 읽어 매니페스트와 `apktool.yml`에 넣는다.

## 브랜치

고치지 말고 읽기만 한다. 사용자가 그 브랜치 이름을 말하기 전에는 이어서 커밋하지 않는다.

| 브랜치 | 언제 | 취급 |
|---|---|---|
| `logosbox/android` | 현재 폰 APK. 5.26.85 | 여기만 수정 |
| `main` | 2026-11-11 | GitHub 기본 화면. 옛 스냅샷 |
| `cursor/design-audit-5-26-64-8fe0` | 2026-12-02, 5.26.77 | android보다 뒤처진 UI 실험 |
| `cursor/ios-logosbox-polish-96eb` | 2026-12-02 | iOS 로딩 표시만 |
| `docs/logosbox-planning-team-*` | 2026-12-05 | 기획 메모. 코드 아님 |
| `feature/*` `fix/*` `qa/*` `cursor/phase*` | 2026-11 전후 | 이미 지나간 스냅샷 |

`logosbox/cloud-audio-qa`, `logosbox/windows-playback`도 폰 플레이어 줄이 아니다.

## 어디를 여나

패키지는 `com.church.recordmod`. 소스는 `church-tv-mod/src/com/church/recordmod/`.

| 파일 | 역할 |
|---|---|
| `MobileHomeActivity.java` | 홈 |
| `MobilePlayerActivity.java` | 폰 영상 화면. 인라인 컨트롤 `videoChrome` |
| `PersistentVideoSurface.java` | SurfaceView. 재생은 여기서 끝내지 않음 |
| `PlaybackSessionService.java` | MediaPlayer 소유. 위치·길이의 기준 |
| `FullscreenPlayer.java` | 전체화면만의 시크와 제스처 |
| `PlaybackSizeGesture.java` | 짧은 탭은 `performClick`. 밀면 전체화면 |
| `RecordingService.java` `RecordingLibraryActivity.java` | 녹화·보관함 |
| `RecordedMediaActivity.java` | 저장 영상. 아직 별도 MediaController |
| `patch.py` | 디코드된 원본 APK의 smali·매니페스트·버전 |
| `build_linux.sh` | apktool → patch → javac → d8 |

`ios/`는 `LogosBox.xcodeproj`. 폰 APK에 넣지 않는다. `search-trends/`는 Worker이고 운영 주소는 그 폴더 README에 있다.

## 플레이어 규칙

2026-12-08에 고친 버그: 시스템 `MediaController`가 영상 밖 두 번째 창이라 시크가 `00:04` / `00:03`으로 갈라졌다.

- `MobilePlayerActivity`에 `MediaController`를 다시 달지 않는다.
- 영상 위 컨트롤은 `videoChrome` 하나. 10초, 재생, 시크. 시간은 `video.getCurrentPosition()` 하나.
- `listenTimeline`은 듣기 모드에서만 보인다.
- 전체화면·작은 화면·라이브에서는 `videoChrome`을 숨긴다. 전체화면 시크는 `FullscreenPlayer`만.
- 영상 아래 **재생** 버튼은 시크가 아니다. 그대로 둔다.
- `RecordedMediaActivity`의 MediaController는 다른 화면이다. 폰 재생 화면 버그를 거기서 고치지 않는다.

## 빌드

`church-tv-mod/build_linux.sh`. `work/original.apk`와 `work/apktool.jar`는 스크립트 안의 sha256과 맞아야 한다. `ANDROID_HOME`과 Wear용 gradle이 필요하다. 원본 APK와 서명 키는 저장소에 없다.

개인 테스트용이다. DRM이나 비공개 인증을 우회하는 변경은 하지 않는다 (`patch.py` 첫머리).

## 고칠 때

한 가지 증상만 고친다. 버전을 올리면 properties의 두 값을 같이 올린다. 커밋은 `logosbox/android`에만 푸시한다. QA 워크플로를 증상과 무관하게 추가하지 않는다.
