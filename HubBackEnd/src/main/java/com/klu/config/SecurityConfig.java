package com.klu.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.klu.security.JwtFilter;

@Configuration
public class SecurityConfig {
    @Autowired private JwtFilter jwtFilter;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        // Authentication comes from an explicit Authorization bearer header.
        // Do not use browser cookies or HTTP sessions to authenticate API requests.
        http.cors(cors -> {})
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                        		"/mail/**", 
                        		"/dashboard/**", 
                        		"/reviewer/generateOtp", 
                        		"/reviewer/verifyOtp", 
                        		"/reviewer/login", 
                        		"/reviewer/forgotPassword", 
                        		"/reviewer/verifyResetOtp", 
                        		"/reviewer/resetPassword",
                        		"/discussions/counts",
                        		"/admin/login",
                        		"/reviewer/review/top-three",
                        		"/public/analytics").permitAll()
                        .requestMatchers("/admin/reviewers/**","/admin/reports/**").hasRole("ADMIN")
                        .requestMatchers("/admin/projects/resubmissions").hasRole("ADMIN")
                        .requestMatchers(
                        		"/reviewer/projects/pending/**", 
                        		"/reviewer/groupProjects/pending/**",
                        		"/reviewer/projects/recommended/**", 
                        		"/reviewer/groupProjects/recommended/**",
                                "/reviewer/feedback/me",
                        		"/reviewer/review/**").hasRole("REVIEWER")
                        .requestMatchers(HttpMethod.GET, 
                                "/public/reviewer-feedback",
                        		"/project/all", 
                        		"/project/latest",
                        		"/groupProject/all", 
                        		"/groupProject/latest", 
                        		"/leaderboard", 
                        		"/likes/top", 
                        		"/grouplikes/top", 
                        		"/discussions/project/**", 
                        		"/discussions/group-project/**", 
                        		"/discussions/*/replies").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception { return config.getAuthenticationManager(); }

    @Value("${frontend.url}")
    private String frontendUrl;

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of("http://localhost:5173", frontendUrl));
        configuration.addAllowedHeader("*");
        configuration.addAllowedMethod("*");
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
