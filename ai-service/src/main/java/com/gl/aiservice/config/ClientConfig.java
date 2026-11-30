package com.gl.aiservice.config;

import org.springframework.context.annotation.*;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class ClientConfig {
    // External provider traffic must not use Consul service discovery.
    @Bean
    @Primary
    @Scope("prototype")
    RestClient.Builder externalClientBuilder() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(30000);
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    @LoadBalanced
    RestClient.Builder serviceClientBuilder() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(10000);
        return RestClient.builder().requestFactory(factory);
    }
}
