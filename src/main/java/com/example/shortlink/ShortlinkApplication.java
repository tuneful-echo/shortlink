package com.example.shortlink;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 短链服务启动类。
 *
 * <p>启动方式：{@code mvn spring-boot:run}，无需安装 MySQL / Redis，
 * 数据库使用内嵌 H2（内存模式），缓存使用 Caffeine（进程内）。</p>
 */
@SpringBootApplication
public class ShortlinkApplication {

    public static void main(String[] args) {
        SpringApplication.run(ShortlinkApplication.class, args);
    }
}
