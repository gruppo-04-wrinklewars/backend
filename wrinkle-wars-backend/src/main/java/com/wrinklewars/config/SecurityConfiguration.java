package com.wrinklewars.config;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

/**
 * Configures HTTP security, session-backed CSRF protection and password hashing.
 */
@Configuration
public class SecurityConfiguration {
    /**
     * Enables session-backed CSRF validation, disables form login and HTTP Basic,
     * and leaves private endpoint identity checks to the application controllers.
     * CSRF access failures return an HTTP 403 problem response.
     */
    @Bean
    SecurityFilterChain applicationSecurity(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
            // Authentication is enforced by SessionIdentityService in private API controllers.
            .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
            .formLogin(form -> form.disable()).httpBasic(basic -> basic.disable())
            .exceptionHandling(errors -> errors.accessDeniedHandler((request,response,exception) -> {
                response.setStatus(403); response.setCharacterEncoding("UTF-8"); response.setContentType("application/problem+json");
                response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Forbidden\",\"status\":403,\"detail\":\"Accesso negato o token CSRF non valido\"}");
            }));
        return http.build();
    }
    /** Supplies BCrypt for password hashing and verification. */
    @Bean PasswordEncoder passwordEncoder() {return new BCryptPasswordEncoder();}
}
