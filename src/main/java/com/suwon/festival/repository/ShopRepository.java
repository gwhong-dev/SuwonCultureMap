package com.suwon.festival.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.suwon.festival.entity.Shop;

public interface ShopRepository extends JpaRepository<Shop, Long> {

  List<Shop> findByActiveTrueOrderByNameAsc();
}
