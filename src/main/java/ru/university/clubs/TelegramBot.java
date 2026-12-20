package ru.university.clubs;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Читает сообщения, которые студенты отправляют боту (команды /start КОД и /stop).
 * Опрос раз в 3 секунды, публичный адрес сайта для этого не нужен.
 */
@Component
public class TelegramBot {
    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);

    private final TelegramService telegram;
    private final TelegramAccountService accounts;
    private long offset = 0;

    public TelegramBot(TelegramService telegram, TelegramAccountService accounts) {
        this.telegram = telegram;
        this.accounts = accounts;
    }

    @Scheduled(fixedDelay = 3000, initialDelay = 5000)
    public void poll() {
        if (!telegram.isEnabled()) return;
        JsonNode updates;
        try {
            updates = telegram.fetchUpdates(offset);
        } catch (Exception e) {
            log.warn("Telegram: не удалось получить сообщения ({})", e.getMessage());
            return;
        }
        for (JsonNode update : updates) {
            offset = Math.max(offset, update.path("update_id").asLong() + 1);
            try {
                handle(update.path("message"));
            } catch (Exception e) {
                log.warn("Telegram: ошибка обработки сообщения ({})", e.getClass().getSimpleName());
            }
        }
    }

    private void handle(JsonNode message) {
        if (message.isMissingNode()) return;
        JsonNode chat = message.path("chat");
        if (!"private".equals(chat.path("type").asText())) return;   // только личные сообщения
        long chatId = chat.path("id").asLong();
        String text = message.path("text").asText("").trim();

        if (text.equals("/start") || text.startsWith("/start ")) {
            String code = text.length() > 6 ? text.substring(6).trim() : "";
            if (code.isEmpty()) {
                telegram.send(chatId, help());
                return;
            }
            Optional<AppUser> user = accounts.linkByCode(code, chatId);
            if (user.isPresent()) {
                telegram.send(chatId, "Готово, " + user.get().getFullName() + "! Telegram подключён.\n"
                        + "Я буду присылать уведомления о мероприятиях ваших кружков и напоминания перед ними. "
                        + "Время напоминаний настраивается на сайте в разделе «Уведомления».\n"
                        + "Чтобы отключить, отправьте /stop.");
            } else {
                telegram.send(chatId, "Код не подошёл или устарел (он действует 15 минут). "
                        + "Откройте на сайте раздел «Уведомления» и нажмите «Подключить Telegram» ещё раз.");
            }
        } else if (text.equals("/stop")) {
            boolean was = accounts.unlinkChat(chatId);
            telegram.send(chatId, was ? "Telegram отключён. Уведомления остаются на сайте."
                    : "Этот чат не был подключён к сайту.");
        } else {
            telegram.send(chatId, help());
        }
    }

    private static String help() {
        return "Это бот сайта кружков и мероприятий ЧелГУ.\n"
                + "Чтобы подключить уведомления, откройте на сайте раздел «Уведомления», нажмите "
                + "«Подключить Telegram» и перейдите по выданной ссылке.\n"
                + "Команда /stop отключает уведомления.";
    }
}
