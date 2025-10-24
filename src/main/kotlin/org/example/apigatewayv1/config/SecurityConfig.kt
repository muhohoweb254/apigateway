package org.example.apigatewayv1.config

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.convert.converter.Converter
import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.annotation.web.configurers.CorsConfigurer
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter
import org.springframework.security.web.SecurityFilterChain
import org.springframework.web.filter.OncePerRequestFilter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
class SecurityConfig {

    private val logger: Logger = LoggerFactory.getLogger(SecurityConfig::class.java)

    @Value("\${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
    lateinit var issuerUri: String

    @Value("\${spring.security.oauth2.resourceserver.jwt.client-id:students-service}")
    lateinit var clientId: String

    @Bean
    fun jwtDecoder(): JwtDecoder {
        logger.info("Configuring JWT decoder with issuer: $issuerUri")
        return NimbusJwtDecoder.withIssuerLocation(issuerUri).build()
    }

    @Bean
    fun jwtAuthenticationConverter(): Converter<Jwt, AbstractAuthenticationToken> {
        val jwtAuthenticationConverter = JwtAuthenticationConverter()
        jwtAuthenticationConverter.setJwtGrantedAuthoritiesConverter(jwtGrantedAuthoritiesConverter())
        return jwtAuthenticationConverter
    }

    @Bean
    fun jwtGrantedAuthoritiesConverter(): Converter<Jwt, Collection<GrantedAuthority>> {
        val delegate = JwtGrantedAuthoritiesConverter()

        return Converter { jwt ->
            val grantedAuthorities = delegate.convert(jwt)?.toMutableSet() ?: mutableSetOf()

            // Extract roles from resource_access for students-service
            val resourceAccess = jwt.claims["resource_access"] as? Map<*, *>
            val studentServiceAccess = resourceAccess?.get(clientId) as? Map<*, *>
            val studentServiceRoles = studentServiceAccess?.get("roles") as? List<*>

            studentServiceRoles?.forEach { role ->
                val authority = "ROLE_${role.toString().uppercase()}"
                grantedAuthorities.add(SimpleGrantedAuthority(authority))
                logger.debug("Added $clientId role: $authority")
            }

            // Optionally, also add realm roles if needed
            // Uncomment if you want to use realm roles as well
            /*
            val realmAccess = jwt.claims["realm_access"] as? Map<*, *>
            val realmRoles = realmAccess?.get("roles") as? List<*>
            realmRoles?.forEach { role ->
                grantedAuthorities.add(SimpleGrantedAuthority("ROLE_${role.toString().uppercase()}"))
            }
            */

            logger.debug("Total authorities for user ${jwt.subject}: ${grantedAuthorities.joinToString(", ")}")
            grantedAuthorities
        }
    }

    /**
     * Custom filter to log authenticated users passing through the gateway
     */
    @Bean
    fun userLoggingFilter(): OncePerRequestFilter {
        return object : OncePerRequestFilter() {
            private val accessLogger = LoggerFactory.getLogger("ACCESS_LOG")
            private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                .withZone(ZoneId.systemDefault())

            override fun doFilterInternal(
                request: HttpServletRequest,
                response: HttpServletResponse,
                filterChain: FilterChain
            ) {
                val startTime = System.currentTimeMillis()

                try {
                    filterChain.doFilter(request, response)
                } finally {
                    val duration = System.currentTimeMillis() - startTime
                    logUserAccess(request, response, duration)
                }
            }

            private fun logUserAccess(request: HttpServletRequest, response: HttpServletResponse, duration: Long) {
                val authentication = SecurityContextHolder.getContext().authentication

                if (authentication != null && authentication.isAuthenticated && authentication.principal != "anonymousUser") {
                    val jwt = when (authentication) {
                        is JwtAuthenticationToken -> authentication.token
                        else -> null
                    }

                    val timestamp = dateFormatter.format(Instant.now())
                    val method = request.method
                    val uri = request.requestURI
                    val status = response.status
                    val username = jwt?.claims?.get("preferred_username") ?: authentication.name
                    val email = jwt?.claims?.get("email") ?: "N/A"
                    val clientIdFromToken = jwt?.claims?.get("azp") ?: jwt?.claims?.get("client_id") ?: "N/A"

                    // Get roles from students-service
                    val resourceAccess = jwt?.claims?.get("resource_access") as? Map<*, *>
                    val studentServiceAccess = resourceAccess?.get(clientId) as? Map<*, *>
                    val studentServiceRoles = studentServiceAccess?.get("roles") as? List<*>
                    val rolesDisplay = studentServiceRoles?.joinToString(", ") ?: "No roles"

                    // Extract Spring Security authorities
                    val authorities = authentication.authorities.joinToString(", ") { it.authority }

                    // Extract additional useful claims
                    val givenName = jwt?.claims?.get("given_name") ?: ""
                    val familyName = jwt?.claims?.get("family_name") ?: ""
                    val fullName = "$givenName $familyName".trim().ifEmpty { username.toString() }

                    // Build a nicely formatted log message
                    val logMessage = buildString {
                        appendLine()
                        appendLine("═══════════════════════════════════════════════════════════════")
                        appendLine("🔐 AUTHENTICATED REQUEST")
                        appendLine("═══════════════════════════════════════════════════════════════")
                        appendLine("⏰ Timestamp     : $timestamp")
                        appendLine("👤 User          : $fullName ($username)")
                        appendLine("📧 Email         : $email")
                        appendLine("🔑 Client ID     : $clientIdFromToken")
                        appendLine("🎭 Service Roles : $rolesDisplay")
                        appendLine("🛡️  Authorities   : $authorities")
                        appendLine("───────────────────────────────────────────────────────────────")
                        appendLine("🌐 Method        : $method")
                        appendLine("📍 URI           : $uri")
                        appendLine("📊 Status        : $status")
                        appendLine("⚡ Duration      : ${duration}ms")
                        appendLine("═══════════════════════════════════════════════════════════════")
                    }

                    accessLogger.info(logMessage)
                } else {
                    // Log unauthenticated/public requests (optional, less verbose)
                    if (!request.requestURI.startsWith("/actuator")) {
                        accessLogger.debug(
                            "PUBLIC REQUEST: {} {} - Status: {} - Duration: {}ms",
                            request.method,
                            request.requestURI,
                            response.status,
                            duration
                        )
                    }
                }
            }
        }
    }

    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        jwtAuthenticationConverter: Converter<Jwt, AbstractAuthenticationToken>,
        userLoggingFilter: OncePerRequestFilter,
        corsConfigurationSource: CorsConfigurationSource,
    ): SecurityFilterChain {
        http
            .cors { cors ->
                cors.configurationSource(corsConfigurationSource)  // Enable CORS with custom config
            }
            .csrf { it.disable() }
            .sessionManagement { session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            }
            .authorizeHttpRequests { authorize ->
                authorize
                    // Public endpoints
                    .requestMatchers(
                        "/actuator/**",
                        "/actuator/health/**",
                        "/error",
                        "/auth/token",
                        "/api/students/health",
                        "/api/students/actuator",
                        "/swagger-ui/**",
                        "/v3/api-docs/**"
                    ).permitAll()

                    // Role-based access control using students-service roles
                    .requestMatchers("/api/library/**").hasRole("LIBRARY_ROLE")
                    .requestMatchers("/api/course/**").hasRole("COURSE_ROLE")
                    .requestMatchers("/api/students/units/**").hasRole("UNITS_ROLE")

                    // Catch-all for /api/students/** - requires any students-service role
                    .requestMatchers("/api/students/**").hasAnyRole(
                        "LIBRARY_ROLE",
                        "UNITS_ROLE",
                        "COURSE_ROLE",
                    )

                    // All other requests require authentication
                    .anyRequest().authenticated()
            }
            .oauth2ResourceServer { oauth2 ->
                oauth2.jwt { jwt ->
                    jwt.decoder(jwtDecoder())
                    jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)
                }
            }
            .addFilterAfter(userLoggingFilter, org.
            springframework.
            security.
            web.
            authentication.UsernamePasswordAuthenticationFilter::class.java)

        return http.build()
    }
}