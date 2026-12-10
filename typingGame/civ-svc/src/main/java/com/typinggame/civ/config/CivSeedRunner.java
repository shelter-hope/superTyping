package com.typinggame.civ.config;

import com.typinggame.civ.service.CivTreeService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 启动时确保文明树种子已存在（空库才写入）。 */
@Component
public class CivSeedRunner implements ApplicationRunner {
    private final CivTreeService treeService;

    public CivSeedRunner(CivTreeService treeService) {
        this.treeService = treeService;
    }

    @Override
    public void run(ApplicationArguments args) {
        treeService.ensureSeed();
    }
}
