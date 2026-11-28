# 로고스박스 실시간 검색 순위

Cloudflare Workers와 D1 무료 플랜에서 운영한다. `GET /v1/trends`는 최근 24시간 동안 세 기기 이상에서 검색한 공개 영상 제목 관련 검색어를 최대 10개 반환한다. 순위는 검색한 기기 수로 정하며 응답은 1분간 캐시된다.

앱에서 집계 참여는 기본으로 꺼져 있다. 참여를 켠 사용자가 실제 검색을 실행해 공개 영상 제목과 일치하는 결과를 찾으면, 앱은 해당 제목에서 검색어와 일치하는 부분과 7일마다 바뀌는 임의 식별값을 보낸다. 서버는 교회 공개 영상 목록에서 검색어를 확인한다. 동일 검색어를 반복한 기기는 한 번만 집계하며 한 시간이 지날 때마다 24시간이 지난 기록을 정리한다.

## 로컬 실행

이 폴더에서 다음 명령을 실행한다.

```sh
node --test worker.test.mjs
npx wrangler d1 execute logosbox-search-trends --local --file schema.sql
npx wrangler dev
```

## 배포 및 앱 연결

무료 계정에 Wrangler로 로그인한 뒤 D1 데이터베이스를 만든다. 생성된 데이터베이스 ID를 `wrangler.toml`의 `database_id`에 적용한 뒤 스키마를 초기화하고 Worker를 배포한다.

```sh
npx wrangler login
npx wrangler d1 create logosbox-search-trends
npx wrangler d1 execute logosbox-search-trends --remote --file schema.sql
npx wrangler deploy
```

새로 디코딩한 APK를 패치할 때 배포 주소의 `https://…/v1/trends` 전체를 `LOGOSBOX_TRENDS_URL` 환경 변수에 넣는다. 이 설정이 있으면 영상 검색 첫 화면에서 순위를 표시한다.
