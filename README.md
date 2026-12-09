# 로고스박스

연세중앙교회 TV(스마트 TV v1.0.7)를 개인 테스트용으로 패치한 폰 앱이다. 저장소 이름 `codex-automation-workspace`는 예전 작업 공간 이름이고, 제품 이름은 로고스박스다.

폰 APK의 현재 줄은 [`logosbox/android`](https://github.com/skypsj032-code/codex-automation-workspace/tree/logosbox/android)다. 버전은 `church-tv-mod/logosbox_version.properties` 하나다. 지금 **5.26.97 / 10955**.

GitHub 기본 브랜치 `main`은 2026-11-11 스냅샷이다. `ios/`, `search-trends/`, 지금 플레이어가 없다. 클론할 때 브랜치를 지정한다.

```sh
git clone -b logosbox/android https://github.com/skypsj032-code/codex-automation-workspace.git
```

이어서 작업하기 전에 루트의 [AGENTS.md](AGENTS.md)를 읽는다.

| 경로 | 역할 |
|---|---|
| `church-tv-mod/` | 안드로이드 APK. 소스, 패치, 빌드 |
| `ios/` | SwiftUI 초안. APK와 따로 간다 |
| `search-trends/` | 검색 순위 Cloudflare Worker |
| `.github/workflows/` | 예전 QA. 요청 없이 추가하지 않는다 |
