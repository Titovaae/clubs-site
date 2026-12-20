package ru.university.clubs;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Привязка Telegram к аккаунту студента и настройки напоминаний.
 */
@Service
public class TelegramAccountService {
    /**
     * За сколько часов до начала можно получить напоминание.
     */
    public static final Map<Integer, String> REMINDER_OPTIONS = new LinkedHashMap<>();

    static {
        REMINDER_OPTIONS.put(1, "За 1 час");
        REMINDER_OPTIONS.put(3, "За 3 часа");
        REMINDER_OPTIONS.put(24, "За сутки");
    }

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 10;
    private static final int CODE_MINUTES = 15;

    private final AppUserRepository users;
    private final SecureRandom random = new SecureRandom();

    public TelegramAccountService(AppUserRepository users) {
        this.users = users;
    }

    /**
     * Создаёт одноразовый код привязки (действует 15 минут).
     */
    @Transactional
    public String createLinkCode(Long userId) {
        AppUser user = users.findById(userId).orElseThrow();
        String code;
        do {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < CODE_LENGTH; i++) sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            code = sb.toString();
        } while (users.findByTelegramLinkCode(code).isPresent());
        user.setTelegramLinkCode(code);
        user.setTelegramLinkExpires(LocalDateTime.now().plusMinutes(CODE_MINUTES));
        users.save(user);
        return code;
    }

    /**
     * Привязывает чат Telegram к студенту по коду из команды /start.
     */
    @Transactional
    public Optional<AppUser> linkByCode(String rawCode, long chatId) {
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase();
        if (code.isEmpty()) return Optional.empty();
        Optional<AppUser> found = users.findByTelegramLinkCode(code);
        if (found.isEmpty()) return Optional.empty();
        AppUser user = found.get();
        if (user.getTelegramLinkExpires() == null || user.getTelegramLinkExpires().isBefore(LocalDateTime.now())) {
            return Optional.empty();
        }
        // один чат — один аккаунт
        users.findByTelegramChatId(chatId).ifPresent(other -> {
            other.setTelegramChatId(null);
            users.save(other);
        });
        user.setTelegramChatId(chatId);
        user.setTelegramLinkCode(null);
        user.setTelegramLinkExpires(null);
        if (user.getReminderHours() == null) user.setReminderHours("3");   // разумное значение по умолчанию
        users.save(user);
        return Optional.of(user);
    }

    @Transactional
    public void unlinkUser(Long userId) {
        AppUser user = users.findById(userId).orElseThrow();
        user.setTelegramChatId(null);
        user.setTelegramLinkCode(null);
        user.setTelegramLinkExpires(null);
        users.save(user);
    }

    /**
     * Отключает чат по команде /stop. Возвращает true, если чат был привязан.
     */
    @Transactional
    public boolean unlinkChat(long chatId) {
        Optional<AppUser> user = users.findByTelegramChatId(chatId);
        user.ifPresent(u -> {
            u.setTelegramChatId(null);
            users.save(u);
        });
        return user.isPresent();
    }

    @Transactional
    public void saveSettings(Long userId, boolean instant, Set<Integer> hours) {
        AppUser user = users.findById(userId).orElseThrow();
        Set<Integer> allowed = new TreeSet<>();
        if (hours != null) {
            for (Integer h : hours) {
                if (h != null && REMINDER_OPTIONS.containsKey(h)) allowed.add(h);
            }
        }
        user.setTelegramInstant(instant);
        user.setReminderHours(String.join(",", allowed.stream().map(String::valueOf).toList()));
        users.save(user);
    }
}
