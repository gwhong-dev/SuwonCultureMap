-- V13: 가게(shop) + 가게 인스타 게시물(shop_post) — 12/02 결정 (PR 본문, 11/02 인스타 결정을 대체)
-- - 가게 = 홍경우가 고른 수원 식당 · 술집 · 빵집의 인스타 "비즈니스" 계정. 개인 · 인플루언서 계정은 넣지 않음
--   등록은 이 테이블에 행을 넣는 마이그레이션 PR 로 (V14__shop_seed 처럼). 코드는 이 표에 있는 계정만 Meta API 로 부름
-- - kind: RESTAURANT(식당) · PUB(술집) · BAKERY(빵집)
-- - active = FALSE 면 수집 · 표시 안 함 (가게가 내려 달라고 하면 끄거나 행을 지움 → shop_post 도 같이 지워짐)
-- - shop_post: 최근 게시물 몇 개의 "사진 + 원문 링크"만. 캡션은 저장하지 않음. 스토리는 Business Discovery 로 못 받음
--   image_url = 받아 둔 사진(/media/insta/{media_id}.jpg) 또는 원래 주소. 가게마다 최근 N개만 남기고 오래된 건 지움
--
-- 되돌리기(필요할 때 수동):
--   DROP TABLE shop_post; DROP TABLE shop;
--   DELETE FROM flyway_schema_history WHERE version = '13';

CREATE TABLE shop (
  id                  BIGINT         NOT NULL AUTO_INCREMENT,
  instagram_username  VARCHAR(30)    NOT NULL,
  name                VARCHAR(100)   NOT NULL,
  kind                VARCHAR(20)    NOT NULL,
  address             VARCHAR(255),
  latitude            DOUBLE,
  longitude           DOUBLE,
  active              BOOLEAN        NOT NULL DEFAULT TRUE,
  created_at          DATETIME(6)    NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_shop_instagram UNIQUE (instagram_username)
);

CREATE TABLE shop_post (
  id          BIGINT         NOT NULL AUTO_INCREMENT,
  shop_id     BIGINT         NOT NULL,
  media_id    VARCHAR(64)    NOT NULL,
  permalink   VARCHAR(500)   NOT NULL,
  image_url   VARCHAR(1000),
  media_type  VARCHAR(30),
  posted_at   DATETIME(6),
  fetched_at  DATETIME(6)    NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_shop_post_media UNIQUE (media_id),
  CONSTRAINT fk_shop_post_shop FOREIGN KEY (shop_id) REFERENCES shop (id) ON DELETE CASCADE
);

CREATE INDEX idx_shop_post_shop ON shop_post (shop_id, posted_at);
