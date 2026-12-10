package com.typinggame.civ.repository;

import com.typinggame.civ.entity.CivDomain;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CivDomainRepository extends JpaRepository<CivDomain, String> {
    List<CivDomain> findAllByOrderBySortOrderAsc();
}
