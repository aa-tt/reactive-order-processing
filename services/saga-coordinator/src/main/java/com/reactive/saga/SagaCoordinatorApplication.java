package com.reactive.saga;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@SpringBootApplication
@RestController
public class SagaCoordinatorApplication {

    public static void main(String[] args) {
        SpringApplication.run(SagaCoordinatorApplication.class, args);
    }

    @GetMapping("/health")
    public Mono<String> health() {
        return Mono.just("OK");
    }

    @GetMapping("/saga/status")
    public Mono<String> status() {
        return Mono.just("Saga Coordinator Running");
    }
}
