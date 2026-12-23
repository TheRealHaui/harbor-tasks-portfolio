package org.timetracker.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.timetracker.common.ValidationException;
import org.timetracker.security.AppUserPrincipal;
import org.timetracker.user.Role;
import org.timetracker.user.User;
import org.timetracker.user.UserService;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Controller
@RequestMapping("/admin/users")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("users", userService.findAll());
        model.addAttribute("roles", Role.values());
        return "admin/users";
    }

    @PostMapping
    public String create(@RequestParam String username, @RequestParam String displayName,
                         @RequestParam(required = false) String email,
                         @RequestParam(required = false) List<Role> roles,
                         @RequestParam(required = false) String password,
                         RedirectAttributes ra) {
        try {
            String pw = userService.create(username, displayName, email, toSet(roles), password);
            ra.addFlashAttribute("success", "User '" + username.trim() + "' created.");
            if (password == null || password.isBlank()) {
                ra.addFlashAttribute("newPassword", pw);
                ra.addFlashAttribute("newPasswordUser", username.trim());
            }
        } catch (ValidationException e) {
            ra.addFlashAttribute("errors", e.getErrors());
            ra.addFlashAttribute("newUser", new String[]{username, displayName, email});
        }
        return "redirect:/admin/users";
    }

    @GetMapping("/{id}")
    public String edit(@PathVariable long id, Model model) {
        model.addAttribute("user", userService.get(id));
        model.addAttribute("roles", Role.values());
        return "admin/user-edit";
    }

    @PostMapping("/{id}")
    public String update(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable long id,
                         @RequestParam String username, @RequestParam String displayName,
                         @RequestParam(required = false) String email,
                         @RequestParam(required = false) List<Role> roles,
                         @RequestParam(defaultValue = "false") boolean active,
                         RedirectAttributes ra) {
        try {
            if (me.getId() == id && !active) {
                throw new ValidationException("You cannot deactivate your own account");
            }
            userService.update(id, username, displayName, email, toSet(roles), active);
            ra.addFlashAttribute("success", "User saved. Role changes apply at the user's next login.");
            return "redirect:/admin/users";
        } catch (ValidationException e) {
            ra.addFlashAttribute("errors", e.getErrors());
            return "redirect:/admin/users/" + id;
        }
    }

    @PostMapping("/{id}/reset-password")
    public String resetPassword(@PathVariable long id, RedirectAttributes ra) {
        User u = userService.get(id);
        String pw = userService.resetPassword(id);
        ra.addFlashAttribute("newPassword", pw);
        ra.addFlashAttribute("newPasswordUser", u.getUsername());
        return "redirect:/admin/users";
    }

    private static Set<Role> toSet(List<Role> roles) {
        return roles == null || roles.isEmpty() ? EnumSet.noneOf(Role.class) : EnumSet.copyOf(roles);
    }
}
