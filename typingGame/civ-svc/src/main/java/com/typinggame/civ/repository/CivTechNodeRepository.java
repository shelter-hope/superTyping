package com.typinggame.civ.repository;

import com.typinggame.civ.entity.CivTechNode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CivTechNodeRepository extends JpaRepository<CivTechNode, String> {
    List<CivTechNode> findAllByOrderBySortOrderAsc();
}
