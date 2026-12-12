package com.typinggame.civ.config;

import com.typinggame.civ.service.CivTreeService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 启动种子入口：仅委托 ensureSeed，幂等性由服务层负责。
 */
class CivSeedRunnerTest {

    @Test
    void runEnsuresSeed() {
        CivTreeService treeService = mock(CivTreeService.class);

        new CivSeedRunner(treeService).run(null);

        verify(treeService).ensureSeed();
    }
}
