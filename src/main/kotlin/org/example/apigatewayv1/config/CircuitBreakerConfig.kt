package org.example.apigatewayv1.config

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class CircuitBreakerConfig {

    private val logger = LoggerFactory.getLogger(CircuitBreakerConfig::class.java)

    @Bean
    fun circuitBreakerRegistry(): CircuitBreakerRegistry {
        val registry = CircuitBreakerRegistry.ofDefaults()

        // Register circuit breakers for each service
        val services = listOf("libraryService", "studentsService", "courseService", "examService")

        services.forEach { serviceName ->
            registry.circuitBreaker(serviceName).eventPublisher
                .onStateTransition { event ->
                    logger.warn("⚡ Circuit Breaker [$serviceName]: {} -> {}",
                        event.stateTransition.fromState,
                        event.stateTransition.toState
                    )
                }
        }

        return registry
    }
}