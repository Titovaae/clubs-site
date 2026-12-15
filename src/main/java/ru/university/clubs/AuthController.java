package ru.university.clubs;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Controller
public class AuthController {
    private final UserService users;

    public AuthController(UserService users) {
        this.users = users;
    }

    /** next — страница, на которую вернуть пользователя после входа. */
    @GetMapping("/login")
    public String login(@RequestParam(required = false) String next, Model model) {
        model.addAttribute("next", SafeRedirect.clean(next));
        return "login";
    }

    @GetMapping("/register")
    public String registerForm(@RequestParam(required = false) String next, Model model) {
        model.addAttribute("userForm", new UserForm());
        model.addAttribute("next", SafeRedirect.clean(next));
        return "register";
    }

    /** Самостоятельно регистрируются только студенты. */
    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("userForm") UserForm form, BindingResult result,
                           @RequestParam(required = false) String next, Model model) {
        String safeNext = SafeRedirect.clean(next);
        model.addAttribute("next", safeNext);
        form.setRole(Role.STUDENT);
        users.validate(form, result);
        if (result.hasErrors()) {
            return "register";
        }
        users.create(form);
        // после регистрации помним, с какой страницы пришёл пользователь
        return "redirect:/login?registered"
            + (safeNext == null ? "" : "&next=" + URLEncoder.encode(safeNext, StandardCharsets.UTF_8));
    }
}
