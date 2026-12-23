package org.timetracker.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.timetracker.user.UserService;

import java.io.IOException;

@Component
public class LoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(LoginSuccessHandler.class);

    private final UserService userService;

    public LoginSuccessHandler(UserService userService) {
        this.userService = userService;
        setDefaultTargetUrl("/time");
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication auth)
            throws ServletException, IOException {
        AppUserPrincipal p = (AppUserPrincipal) auth.getPrincipal();
        userService.recordLogin(p.getId());
        log.info("Login: {}", p.getUsername());
        if (p.isMustChangePassword()) {
            request.getSession().setAttribute(MustChangePasswordFilter.SESSION_FLAG, Boolean.TRUE);
            getRedirectStrategy().sendRedirect(request, response, MustChangePasswordFilter.CHANGE_URL);
            return;
        }
        super.onAuthenticationSuccess(request, response, auth);
    }
}
