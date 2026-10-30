package com.groupproject.hardwareapi.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Lets the website call the API from the browser when the two run on different addresses
 * (e.g. website on localhost:5173, API on localhost:8080). Origins come from api.cors.allowed-origins.
 * Spring Security applies these rules too (see {@link SecurityConfig}).
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] allowedOrigins;

    public CorsConfig(@Value("${api.cors.allowed-origins}") String[] allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE")
                .allowedHeaders("Content-Type", SecurityConfig.CSRF_HEADER)
                .allowCredentials(true);   // let the browser send the login cookie (needs fetch(..., {credentials: "include"}))
    }
}
