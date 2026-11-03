package com.groupproject.hardwareapi.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.authentication.logout.CompositeLogoutHandler;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfLogoutHandler;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.stereotype.Component;

/**
 * Puts a successful login into the session (and takes it out again), the way Spring Security's own login form
 * and logout would. Logging in:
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
    private final LogoutHandler logout;

    public SessionLogin(SecurityContextRepository contextRepository, CsrfTokenRepository csrfTokens,
                        CsrfTokenRequestHandler csrfHandler) {
        this.contextRepository = contextRepository;
        this.csrfStrategy = new CsrfAuthenticationStrategy(csrfTokens);
        this.csrfStrategy.setRequestHandler(csrfHandler);
        this.logout = new CompositeLogoutHandler(
                new CsrfLogoutHandler(csrfTokens),
                new SecurityContextLogoutHandler(),            // ends the session and forgets the login
                new CookieClearingLogoutHandler("JSESSIONID"));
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

    /** Ends the session, like POST /api/auth/logout (used when an account is closed). */
    public void logOut(HttpServletRequest request, HttpServletResponse response) {
        logout.logout(request, response, SecurityContextHolder.getContext().getAuthentication());
    }
}
