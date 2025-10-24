package org.example.apigatewayv1.routes

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.setPath
import org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri
import org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route
import org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http
import org.springframework.cloud.gateway.server.mvc.predicate.GatewayRequestPredicates.path
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.web.servlet.function.RouterFunction
import org.springframework.web.servlet.function.ServerResponse

@Configuration
class Routes(
    @param:Value("\${services.auth.url}") private val authService: String,
    @param:Value("\${services.library.url}") private val libraryServiceUrl: String,
    @param:Value("\${services.students.url}") private val studentsServiceUrl: String,
    @param:Value("\${services.course.url}") private val courseServiceUrl: String,
    @param:Value("\${services.exam.url}") private val examServiceUrl: String,
    private val circuitBreakerRegistry: CircuitBreakerRegistry
) {

    private val logger = LoggerFactory.getLogger(Routes::class.java)

    @Bean
    fun authTokenRoute(): RouterFunction<ServerResponse> {
        return route("auth_token")
            .route(path("/auth/token"), http())
            .before(setPath("/keycloak/auth/realms/school/protocol/openid-connect/token"))
            .before(uri(authService))
            .build()
    }

    @Bean
    fun libraryServiceRoute(): RouterFunction<ServerResponse> {
        val circuitBreaker = circuitBreakerRegistry.circuitBreaker("libraryService")

        return route("library_service")
            .route(path("/api/library/**"), http())
            .filter { request, next ->
                try {
                    logger.info("🔵 Calling Library Service...")
                    circuitBreaker.executeSupplier { next.handle(request) }
                } catch (e: Exception) {
                    logger.error("🔴 Library Service failed: ${e.message}")
                    ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(mapOf(
                            "error" to "Library Service is unavailable",
                            "message" to "Please try again later"
                        ))
                }
            }
            .before(uri(libraryServiceUrl))
            .build()
    }

    @Bean
    fun studentsServiceRoute(): RouterFunction<ServerResponse> {
        val circuitBreaker = circuitBreakerRegistry.circuitBreaker("studentsService")

        return route("students_service")
            .route(path("/api/students/**"), http())
            .filter { request, next ->
                try {
                    logger.info("🔵 Calling Students Service...")
                    circuitBreaker.executeSupplier { next.handle(request) }
                } catch (e: Exception) {
                    logger.error("🔴 Students Service failed: ${e.message}")
                    ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(mapOf(
                            "error" to "Students Service is unavailable",
                            "message" to "Please try again later"
                        ))
                }
            }
            .before(uri(studentsServiceUrl))
            .build()
    }

    @Bean
    fun courseServiceRoute(): RouterFunction<ServerResponse> {
        val circuitBreaker = circuitBreakerRegistry.circuitBreaker("courseService")

        return route("course_service")
            .route(path("/api/course/**"), http())
            .filter { request, next ->
                try {
                    logger.info("🔵 Calling Course Service...")
                    circuitBreaker.executeSupplier { next.handle(request) }
                } catch (e: Exception) {
                    logger.error("🔴 Course Service failed: ${e.message}")
                    ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(mapOf(
                            "error" to "Course Service is unavailable",
                            "message" to "Please try again later"
                        ))
                }
            }
            .before(uri(courseServiceUrl))
            .build()
    }

    @Bean
    fun examServiceRoute(): RouterFunction<ServerResponse> {
        val circuitBreaker = circuitBreakerRegistry.circuitBreaker("examService")

        return route("exam_service")
            .route(path("/api/exam/**"), http())
            .filter { request, next ->
                try {
                    logger.info("🔵 Calling Exam Service...")
                    circuitBreaker.executeSupplier { next.handle(request) }
                } catch (e: Exception) {
                    logger.error("🔴 Exam Service failed: ${e.message}")
                    ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(mapOf(
                            "error" to "Exam Service is unavailable",
                            "message" to "Please try again later"
                        ))
                }
            }
            .before(uri(examServiceUrl))
            .build()
    }
}