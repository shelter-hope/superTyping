package com.typinggame.civ;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * 文明树服务入口：只读的技术文明时间轴数据（时代 / 领域 / 技术节点）。
 */
@SpringBootApplication(scanBasePackages = {"com.typinggame.civ", "com.typinggame.common"})
@EntityScan(basePackages = "com.typinggame.civ.entity")
@EnableJpaRepositories(basePackages = "com.typinggame.civ.repository")
@EnableDiscoveryClient
public class CivServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CivServiceApplication.class, args);
    }
}
