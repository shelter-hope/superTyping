package com.typinggame.civ.repository;

import com.typinggame.civ.entity.CivEra;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CivEraRepository extends JpaRepository<CivEra, String> {
    List<CivEra> findAllByOrderBySortOrderAsc();
}
