package com.suwon.festival.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.suwon.festival.entity.ShopPost;

public interface ShopPostRepository extends JpaRepository<ShopPost, Long> {

  Optional<ShopPost> findByMediaId(String mediaId);

  // 새 글 → 옛 글 (게시 시각이 없으면 맨 뒤)
  List<ShopPost> findByShopIdOrderByPostedAtDescIdDesc(Long shopId);

  List<ShopPost> findByShopIdInOrderByPostedAtDescIdDesc(Collection<Long> shopIds);

  // 인스타 사진 정리 때 지우면 안 되는 사진 (InstagramSyncService.cleanupImages)
  @Query("select p.imageUrl from ShopPost p where p.imageUrl is not null")
  List<String> findImageUrls();
}
