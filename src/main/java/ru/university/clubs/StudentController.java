package ru.university.clubs;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;

@Controller
@RequestMapping("/student")
public class StudentController {
    private final UserService users;
    private final FollowService followService;
    private final ClubFollowRepository follows;
    private final NotificationRepository notifications;
    private final TelegramService telegram;
    private final TelegramAccountService telegramAccounts;

    public StudentController(UserService users, FollowService followService,
                             ClubFollowRepository follows, NotificationRepository notifications,
                             TelegramService telegram, TelegramAccountService telegramAccounts) {
        this.telegram = telegram;
        this.telegramAccounts = telegramAccounts;
        this.users = users;
        this.followService = followService;
        this.follows = follows;
        this.notifications = notifications;
    }

    @GetMapping("/notifications")
    public String notifications(Principal principal, Model model) {
        AppUser me = users.current(principal);
        LocalDateTime since = LocalDateTime.now().minusDays(Notification.KEEP_DAYS);
        model.addAttribute("notifications",
            notifications.findByUserIdAndCreatedAtAfterOrderByCreatedAtDescIdDesc(me.getId(), since));
        model.addAttribute("followed", follows.findByStudentIdOrderByClubNameAsc(me.getId()));

        // настройки Telegram
        model.addAttribute("student", me);
        model.addAttribute("telegramEnabled", telegram.isEnabled());
        model.addAttribute("reminderOptions", TelegramAccountService.REMINDER_OPTIONS);
        if (telegram.isEnabled() && !me.isTelegramLinked() && me.getTelegramLinkCode() != null
                && me.getTelegramLinkExpires() != null && me.getTelegramLinkExpires().isAfter(LocalDateTime.now())) {
            model.addAttribute("telegramLink", telegram.linkUrl(me.getTelegramLinkCode()));
            model.addAttribute("telegramCode", me.getTelegramLinkCode());
            model.addAttribute("telegramBot", telegram.getBotUsername());
        }
        return "student/notifications";
    }

    @PostMapping("/telegram/connect")
    public String telegramConnect(Principal principal) {
        if (telegram.isEnabled()) {
            telegramAccounts.createLinkCode(users.current(principal).getId());
        }
        return "redirect:/student/notifications#telegram";
    }

    @PostMapping("/telegram/disconnect")
    public String telegramDisconnect(Principal principal) {
        telegramAccounts.unlinkUser(users.current(principal).getId());
        return "redirect:/student/notifications#telegram";
    }

    @PostMapping("/telegram/settings")
    public String telegramSettings(Principal principal,
                                   @RequestParam(name = "instant", defaultValue = "false") boolean instant,
                                   @RequestParam(name = "hours", required = false) List<Integer> hours,
                                   RedirectAttributes redirect) {
        telegramAccounts.saveSettings(users.current(principal).getId(), instant,
                hours == null ? new HashSet<>() : new HashSet<>(hours));
        redirect.addFlashAttribute("telegramSaved", true);
        return "redirect:/student/notifications#telegram";
    }

    @PostMapping("/clubs/{id}/follow")
    public String follow(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        followService.follow(id, users.current(principal));
        redirect.addFlashAttribute("justFollowed", true);
        return "redirect:/clubs/" + id;
    }

    @PostMapping("/clubs/{id}/unfollow")
    public String unfollow(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        followService.unfollow(id, users.current(principal));
        redirect.addFlashAttribute("justUnfollowed", true);
        return "redirect:/clubs/" + id;
    }
}
