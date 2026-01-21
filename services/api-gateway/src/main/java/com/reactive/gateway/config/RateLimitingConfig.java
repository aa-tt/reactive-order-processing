package com.reactive.gateway.config;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Rate Limiting Configuration for API Gateway
 * Provides key resolver for Redis-based rate limiting
 */
@Configuration
public class RateLimitingConfig {

    /**
     * User key resolver for rate limiting
     * Uses client IP address as the key for rate limiting
     */
    @Bean(name = "userKeyResolver")
    @org.springframework.context.annotation.Primary
    public KeyResolver userKeyResolver() {
        return exchange -> Mono.just(getClientIp(exchange));
    }

    /**
     * IP-based rate limiting key resolver
     */
    @Bean(name = "ipKeyResolver")
    public KeyResolver ipKeyResolver() {
        return exchange -> Mono.just(getClientIp(exchange));
    }

    /**
     * Extract client IP from request, considering X-Forwarded-For header
     * Useful in Kubernetes/proxied environments
     */
    private String getClientIp(ServerWebExchange exchange) {
        String clientIp = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        
        if (clientIp == null || clientIp.isEmpty()) {
            clientIp = exchange.getRequest().getHeaders().getFirst("X-Real-IP");
        }
        
        if (clientIp == null || clientIp.isEmpty()) {
            var remoteAddress = exchange.getRequest().getRemoteAddress();
            if (remoteAddress != null) {
                clientIp = remoteAddress.getAddress().getHostAddress();
            }
        }
        
        return (clientIp != null && !clientIp.isEmpty()) ? clientIp : "anonymous";
    }
}
