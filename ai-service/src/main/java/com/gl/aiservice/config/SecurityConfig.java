package com.gl.aiservice.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.io.IOException;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain security(HttpSecurity http, @Value("${app.internal-token}") String secret) throws Exception {
        var filter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                            FilterChain chain) throws ServletException, IOException {
                String token = request.getHeader("X-Internal-Token");
                String email = request.getHeader("X-User-Email");
                String role = request.getHeader("X-User-Role");
                if (!secret.isBlank() && token != null && email != null && !email.isBlank()
                        && role != null && MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8),
                        token.getBytes(StandardCharsets.UTF_8))) {
                    SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(email, null, List.of(new SimpleGrantedAuthority(role))));
                }
                chain.doFilter(request, response);
            }
        };
        return http.csrf(c -> c.disable())
                .sessionManagement(c -> c.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(c -> c.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/ai/**").hasAuthority("ROLE_ADMIN").anyRequest().denyAll())
                .exceptionHandling(c -> c.authenticationEntryPoint((q, r, e) -> r.sendError(401)))
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class).build();
    }
}
