package com.fixforward.matching.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Provides the Jackson 2 mapper used by the persisted JSONB result reader.
 * Spring Boot 4's default web stack does not automatically expose this legacy
 * mapper as an application bean when only jackson-databind is declared directly.
 */
@Configuration(proxyBeanMethods = false)
public class MatchingJacksonConfiguration {

    @Bean
    @ConditionalOnMissingBean(ObjectMapper.class)
    ObjectMapper matchingObjectMapper() {
        return new ObjectMapper().findAndRegisterModules();
    }

    @Bean
    @ConditionalOnMissingBean(RestClient.Builder.class)
    RestClient.Builder matchingRestClientBuilder() {
        return RestClient.builder();
    }
}
