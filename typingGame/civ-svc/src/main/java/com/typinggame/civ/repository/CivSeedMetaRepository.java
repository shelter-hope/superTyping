package com.typinggame.civ.repository;

import com.typinggame.civ.entity.CivSeedMeta;
import org.springframework.data.jpa.repository.JpaRepository;

/** 种子版本记录仓储：只需存在性判断与插入（主键冲突即代表其他实例已灌）。 */
public interface CivSeedMetaRepository extends JpaRepository<CivSeedMeta, String> {
}
