package com.groupproject.hardwareapi.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;

import java.io.IOException;

/**
 * Who may call what, and how logins are remembered.
 *
 * <ul>
 *   <li><b>Public:</b> everything that already existed (catalogue, recommendations, parts, Swagger, test page)
 *       and {@code /api/auth/**} (register, log in, CSRF token).</li>
 *   <li><b>Logged in:</b> {@code /api/me/**} (your own account and saved items).</li>
 *   <li><b>Admins only:</b> {@code /api/admin/**}.</li>
 * </ul>
 *
 * <p>Logins are kept in a server-side session; the browser holds only a random session ID in an HttpOnly cookie,
 * so page scripts can't read it. Because browsers send that cookie automatically, requests that change data must
 * also carry a CSRF token (header {@code X-XSRF-TOKEN}), which another website can't obtain. Get one from
 * {@code GET /api/auth/csrf}. The public recommendation and PC build check POSTs only read data, so they don't
 * need one.
 *
 * <p>Logging in itself happens in AuthController, using the beans below (SessionLogin puts the result in the session).
 *
 * <p>Errors are JSON problem details like the rest of the API: 401 = not logged in, 403 = logged in but not allowed
 * (or the CSRF token is missing/wrong).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** Header the frontend sends the CSRF token in, and the cookie it's also stored in. */
    public static final String CSRF_HEADER = "X-XSRF-TOKEN";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper json, CsrfTokenRepository csrfTokens,
                                           CsrfTokenRequestHandler csrfHandler,
                                           SecurityContextRepository contextRepository) throws Exception {
        http
            .cors(Customizer.withDefaults())             // uses the origins in CorsConfig
            .csrf(csrf -> csrf
                    .csrfTokenRepository(csrfTokens)
                    .csrfTokenRequestHandler(csrfHandler)
                    .ignoringRequestMatchers("/api/recommendations/**",   // read-only searches, no login needed
                            "/api/pc-builds/check"))
            .securityContext(context -> context.securityContextRepository(contextRepository))
            .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/api/admin/**").hasRole("ADMIN")
                    .requestMatchers("/api/me/**", "/api/me").authenticated()
                    .anyRequest().permitAll())
            .exceptionHandling(ex -> ex
                    .authenticationEntryPoint((req, res, e) ->
                            problem(res, json, HttpStatus.UNAUTHORIZED, "You need to log in to do that"))
                    .accessDeniedHandler((req, res, e) ->
                            problem(res, json, HttpStatus.FORBIDDEN, e instanceof CsrfException
                                    ? "Missing or invalid CSRF token. Get one from GET /api/auth/csrf"
                                    : "You don't have permission to do that")))
            .logout(logout -> logout
                    .logoutUrl("/api/auth/logout")       // POST, with the CSRF token
                    .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
                    .deleteCookies("JSESSIONID"))
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable());
        return http.build();
    }

    /** CSRF tokens live in the XSRF-TOKEN cookie, which page scripts may read (the session cookie stays hidden). */
    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    /** Plain (not masked) token: the frontend sends back exactly the value it was given. */
    @Bean
    public CsrfTokenRequestHandler csrfTokenRequestHandler() {
        CsrfTokenRequestAttributeHandler handler = new CsrfTokenRequestAttributeHandler();
        handler.setCsrfRequestAttributeName(null);   // load the token on every request, so the cookie is always set
        return handler;
    }

    /** Where a login is remembered between requests: the server-side session. */
    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /**
     * Checks an email and password: looks the account up (AccountUserDetailsService) and compares the password with
     * the stored BCrypt hash. Unknown emails take as long as wrong passwords, so timing doesn't reveal accounts.
     */
    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService accounts, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(accounts);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    /** BCrypt: slow on purpose and salted, so a leaked database doesn't reveal passwords. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static void problem(HttpServletResponse res, ObjectMapper json, HttpStatus status, String detail)
            throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(res.getOutputStream(), ProblemDetail.forStatusAndDetail(status, detail));
    }
}
