package com.reactive.order.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    @GetMapping("/health")
    public Mono<String> health() {
        return Mono.just("Order Service is healthy");
    }

    @PostMapping
    public Mono<String> createOrder() {
        return Mono.just("Order created successfully");
    }

    @GetMapping
    public Mono<String> getOrders() {
        return Mono.just("Retrieved all orders");
    }

}
