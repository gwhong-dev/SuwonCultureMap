# 수원 문화지도 — Claude Code 지침

> 개발 규칙의 유일한 원본. claude.ai 지침 · 메모리와 다르면 이 파일을 따른다. 바꿀 땐 이 파일을 고치는 PR 로.
> 12/2 "가볍게 만들고 쓰면서 고치기"로 줄임 ([결정 기록](docs/decisions/2026-12-02-lean-workflow.md)). 옛 절차는 git 이력에.

## 1. 프로젝트
- 수원문화재단 공공 API(XML) 행사를 MySQL 에 동기화해 카카오맵에 보여 주는 웹. 운영 https://suwonbible.com (EC2 + Docker Compose, `docs/deploy-ec2.md`)
- 1인 개발 · 포트폴리오. iOS 앱(gwhong-dev/SuwonCultureMap-ios)이 이 웹을 감싼다
- 스택: Java 17 · Spring Boot 4 · Maven · JPA · Flyway · MySQL · 화면은 `src/main/resources/static/` (HTML · CSS · JS + Kakao Maps) · 로그인은 카카오 · 구글 · 네이버 OAuth 직접 구현, 세션 기반
- 코드: `src/main/java/com/suwon/festival/` (config · controller · dto · entity · repository · security · service), DB 스크립트 `src/main/resources/db/migration/`

```bash
./mvnw spring-boot:run                 # 로컬 → http://localhost:8080
./mvnw test                            # 테스트 (H2, MySQL 불필요)
./mvnw test -Dtest=클래스명            # 관련 시험만
node --test "src/test/js/*.test.js"    # 화면 규칙 · 훅 시험
```

## 2. 일하는 방식 (가볍게 만들고, 쓰면서 고치기)
- 사용자는 앱을 쓰다가 문제 · 아이디어를 노션 '해야할일'에 메모하고, 채팅에 붙여넣으며 "메모 처리해" 라고 한다. 붙여넣은 메모를 묶어 한 세션에서 처리 (Claude 는 노션을 MCP 로 읽거나 쓰지 않는다)
- 흐름: `git pull` → 브랜치(`feat/` `fix/` `chore/` `docs/`) → 구현 + 시험 → **관련 시험만** 실행 → push → PR → 자동 머지 걸고 끝
  - 자동 머지: `gh pr merge <N> --auto --merge`. CI 가 통과하면 GitHub 이 머지한다. **CI 를 기다리거나 조회하지 않는다**
  - CI 실패는 앱의 Auto-fix 알림으로 온다 → 그때 고친다
  - Java · 설정 · DB 스크립트를 바꿨으면 그 기능 시험 클래스, 화면만 바꿨으면 `node --test`. 전체 `mvn test` 는 CI 가 한다
- 머지 뒤 배포 · 헬스 확인, 실행 화면 확인은 하지 않는다. 사용자가 실제로 써 보며 확인한다
- **사용자 "머지" 승인이 필요한 것 = DB 마이그레이션(`db/migration/`)이 든 PR 만**. 훅(`.claude/hooks/guard-l-merge.js`)이 머지 명령에서 묻는다. 나머지는 묻지 않고 자동 머지
- 검증 에이전트: **로그인 · 보안(`security/`) · DB(entity · migration) 변경일 때만** 1회, `model: sonnet`, 바뀐 줄만 보고 PR 댓글 1개. 그 밖엔 쓰지 않는다
- 새 기능에는 시험을 같이 넣는다 (test 프로필 = H2 + 가짜 키)
- 화면 모양이 크게 바뀌는 새 화면은 개발 전에 Claude Design 시안으로 사용자 확인. 버그 수정 · 문구 · 작은 조정은 바로 만든다
- 한 PR = 한 목적. 메모 여러 개가 서로 관계없으면 PR 을 나누되 한 세션에서 차례로

## 3. 기록 (12/02 변경 — 전역 `~/.claude/CLAUDE.md` 와 같음, 클라우드 세션용으로 여기에도 둠)
- 완료 · 의도 = PR 본문만: 한 일 · 결정 과정(홍경우 요청 원문 → Claude 제안 → 홍경우가 바꾼 점과 이유 → 최종) · 남은 것
- 세션 끝에 '노션 개발 기록에 붙여넣을 텍스트' 블록 하나를 준다: `[MM/DD · 기능 · PR #번호]` + PR 한 줄씩 + PR 없이 이야기로만 정한 결정 + 최종. 결정이 날 때마다 따로 주지 않는다. 자동 요약 직전 · 15만 토큰 전에는 먼저 준다. 끝난 메모 줄은 보고에 적어 사용자가 노션에서 지운다
- `PROGRESS-LOG.md` · `docs/decisions/` 에 줄 · 파일을 추가하지 않는다 (12/02 까지의 기록). `PROGRESS.md` 는 다음 세션에 넘길 메모용으로만
- 통합문서(Claude Docs) 는 12/02 로 갱신을 멈춘다. suwon-artifact-tree 스킬은 쓰지 않는다
- 저장소가 공개라 캡처에 이메일 · 이름 · 토큰 · 주소창 `code=` 를 넣지 않는다

## 4. 안전
- 비밀값(DB 비밀번호 · API 키 · client-secret)은 커밋 · 출력 금지 (키 이름만). `application-dev.properties` 는 실행에만, 내용 출력 금지
- 실행 전 사용자 확인: 파일 · 폴더 삭제, `git reset --hard` · `push --force` · `git clean`, DB 데이터 삭제 · DROP · TRUNCATE · 전체 DELETE, PC 전역 설정 변경
- main 직접 수정 금지. 같은 브랜치를 두 PC 에서 동시에 고치지 않는다
- 작업 PC 2대(집 · 밖). git 으로만 이어 간다. 문서 · 스크립트에 절대 경로를 적지 않는다
- 요청한 저장소가 이 저장소와 다르면 손대지 말고 그 프로젝트 세션에서 하라고 알린다

## 5. 답변
- 사용자에게 보이는 글은 전부 한국어 (커밋 메시지 · PR 본문 · 명령 설명 포함). 훅 `lang-check.js` 가 영어 답변을 막는다
- 사용자: 개발 입문자. 짧고 핵심 먼저. **보고는 3줄**: 한 일 · PR 링크 · 사용자가 써 볼 것
- 에러는 "원인 한 줄 → 해결 → 이유"
- CI 진행 · 알림마다 답하지 않는다
- 사용자에게 시킬 때(소셜 로그인 등)는 어디서 → 무엇을 → 성공 기준 순서로

## 6. 토큰
- 기본 모델 Sonnet (전역 설정). 설계 · 어려운 버그는 사용자가 "opus로" 라고 하면 바꾼다
- 주제가 바뀌면 새 세션. 메인 대화가 15만 토큰을 넘으면 하던 PR 끝에 새 세션으로 넘긴다 (훅 `session-length.js` 가 알림 · 20만에서 막음). 자동 요약 상한 20만(`.claude/settings.json`)
- 500줄 넘는 파일은 통째로 읽지 않는다: `grep -n` 으로 찾고 그 범위만. diff 는 `--stat` 먼저
- 분기 세션 · 병렬 에이전트 · 워크플로는 사용자가 요청할 때만
- 노션 · 포트폴리오 작업은 이 코딩 세션과 분리
