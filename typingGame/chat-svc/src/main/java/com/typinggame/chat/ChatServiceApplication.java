package com.typinggame.chat;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = {"com.typinggame.chat", "com.typinggame.common"})
// 保留期清理任务由 @ConditionalOnProperty 控制是否注册，开启调度本身无副作用
@EnableScheduling
@EntityScan(basePackages = { "com.typinggame.chat.entity" })
@EnableJpaRepositories(basePackages = "com.typinggame.chat.repository")
@EnableDiscoveryClient
public class ChatServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChatServiceApplication.class, args);
    }
}
