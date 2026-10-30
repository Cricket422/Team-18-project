package com.groupproject.hardwareapi.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.stereotype.Component;

/**
 * Puts a successful login into the session, the way Spring Security's own login form would:
 * <ol>
 *   <li>gives the session a new ID, so an ID an attacker planted before login is useless (session fixation);</li>
 *   <li>saves the logged-in user in the session;</li>
 *   <li>replaces the CSRF token, so a token picked up before login can't be reused (the new one is in the
 *       XSRF-TOKEN cookie of the response, or call GET /api/auth/csrf).</li>
 * </ol>
 */
@Component
public class SessionLogin {

    private final SecurityContextRepository contextRepository;
    private final CsrfAuthenticationStrategy csrfStrategy;

    public SessionLogin(SecurityContextRepository contextRepository, CsrfTokenRepository csrfTokens,
                        CsrfTokenRequestHandler csrfHandler) {
        this.contextRepository = contextRepository;
        this.csrfStrategy = new CsrfAuthenticationStrategy(csrfTokens);
        this.csrfStrategy.setRequestHandler(csrfHandler);
    }

    public void logIn(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        csrfStrategy.onAuthentication(authentication, request, response);
    }
}
