package com.typinggame.game;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = {"com.typinggame.game", "com.typinggame.common"})
// 保留期清理任务由 @ConditionalOnProperty 控制是否注册，开启调度本身无副作用
@EnableScheduling
// Phase 3.1 领域分包后实体/仓储分散在 domain.<领域>.entity / domain.<领域>.repository，
// 扫描根统一指到 domain 包，避免指向已清空的旧包导致启动期 bean 缺失
@EntityScan(basePackages = { "com.typinggame.game.domain" })
@EnableJpaRepositories(basePackages = "com.typinggame.game.domain")
@EnableDiscoveryClient
public class GameCoreServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(GameCoreServiceApplication.class, args);
    }
}
