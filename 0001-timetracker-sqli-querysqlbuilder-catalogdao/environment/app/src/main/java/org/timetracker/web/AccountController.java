package org.timetracker.web;

import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.timetracker.common.ValidationException;
import org.timetracker.security.AppUserPrincipal;
import org.timetracker.security.MustChangePasswordFilter;
import org.timetracker.user.UserService;

@Controller
public class AccountController {

    private final UserService userService;

    public AccountController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/account/password")
    public String passwordForm(HttpSession session, Model model) {
        model.addAttribute("forced", Boolean.TRUE.equals(session.getAttribute(MustChangePasswordFilter.SESSION_FLAG)));
        model.addAttribute("minLength", UserService.MIN_PASSWORD_LENGTH);
        return "account/password";
    }

    @PostMapping("/account/password")
    public String changePassword(@AuthenticationPrincipal AppUserPrincipal me, HttpSession session,
                                 @RequestParam String currentPassword, @RequestParam String newPassword,
                                 @RequestParam String confirmPassword, RedirectAttributes ra) {
        try {
            userService.changeOwnPassword(me.getId(), currentPassword, newPassword, confirmPassword);
        } catch (ValidationException e) {
            ra.addFlashAttribute("errors", e.getErrors());
            return "redirect:/account/password";
        }
        session.removeAttribute(MustChangePasswordFilter.SESSION_FLAG);
        ra.addFlashAttribute("success", "Password changed");
        return "redirect:/time";
    }
}
