package org.timetracker.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Users with a temporary password (new account, admin reset) can't do anything
 * except changing it. The flag is put into the session at login.
 * Not a Spring bean on purpose - it is only registered in the security chain.
 */
public class MustChangePasswordFilter extends OncePerRequestFilter {

    public static final String SESSION_FLAG = "mustChangePassword";
    static final String CHANGE_URL = "/account/password";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null && Boolean.TRUE.equals(session.getAttribute(SESSION_FLAG)) && !allowed(request)) {
            if (path(request).startsWith("/api/")) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Password change required");
            } else {
                response.sendRedirect(request.getContextPath() + CHANGE_URL);
            }
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean allowed(HttpServletRequest request) {
        String p = path(request);
        return p.equals(CHANGE_URL) || p.equals("/logout") || p.equals("/login") || p.startsWith("/css/")
                || p.startsWith("/js/") || p.equals("/error") || p.equals("/favicon.ico");
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }
}
