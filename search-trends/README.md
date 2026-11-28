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

## 운영 주소 및 배포

운영 주소는 https://logosbox-search-trends.search-trends.workers.dev/v1/trends 이다. `wrangler.toml`에는 운영 데이터베이스 연결이 설정돼 있다.

```sh
npx wrangler login --scopes account:read user:read workers:write workers_scripts:write d1:write
npx wrangler deploy
```

새 계정에 별도로 설치할 때는 D1 데이터베이스를 생성하고 `wrangler.toml`의 ID를 교체한 뒤 `npx wrangler d1 execute logosbox-search-trends --remote --file schema.sql`로 스키마를 초기화한다.

APK는 운영 주소를 기본으로 사용한다. 다른 서버를 연결할 때는 APK 패치 시 `LOGOSBOX_TRENDS_URL`에 HTTPS 주소를 지정한다. 빈 값으로 설정하면 순위 화면을 비활성화한다.
