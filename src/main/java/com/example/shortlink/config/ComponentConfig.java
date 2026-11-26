package com.example.shortlink.config;

import com.example.shortlink.bloom.BloomFilter;
import com.example.shortlink.codec.CodeScrambler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 把无状态的算法组件注册成 Spring Bean。
 */
@Configuration
public class ComponentConfig {

    @Bean
    public BloomFilter bloomFilter(ShortLinkProperties properties) {
        return new BloomFilter(properties.getBloomExpectedInsertions(),
                properties.getBloomFalsePositiveRate());
    }

    @Bean
    public CodeScrambler codeScrambler(ShortLinkProperties properties) {
        return new CodeScrambler(properties.getCodeLength());
    }
}
