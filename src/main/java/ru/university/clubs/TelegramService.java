package ru.university.clubs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Работа с Telegram Bot API: отправка сообщений и получение команд бота.
 * Включается настройкой app.telegram.enabled, токен берётся из переменной окружения.
 */
@Service
public class TelegramService {
    private static final Logger log = LoggerFactory.getLogger(TelegramService.class);

    private final boolean enabled;
    private final String token;
    private final String botUsername;
    private final String publicUrl;

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    /**
     * Сообщения уходят в отдельном потоке, чтобы сохранение мероприятия не ждало Telegram.
     */
    private final ExecutorService sender = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "telegram-sender");
        t.setDaemon(true);
        return t;
    });

    public TelegramService(@Value("${app.telegram.enabled:false}") boolean enabled,
                           @Value("${app.telegram.bot-token:}") String token,
                           @Value("${app.telegram.bot-username:}") String botUsername,
                           @Value("${app.public-url:}") String publicUrl) {
        this.enabled = enabled;
        this.token = token == null ? "" : token.trim();
        this.botUsername = botUsername == null ? "" : botUsername.trim().replaceFirst("^@", "");
        this.publicUrl = publicUrl == null ? "" : publicUrl.trim().replaceAll("/+$", "");
    }

    public boolean isEnabled() {
        return enabled && !token.isEmpty() && !botUsername.isEmpty();
    }

    public String getBotUsername() {
        return botUsername;
    }

    /**
     * Ссылка, по которой студент открывает бота и подтверждает привязку.
     */
    public String linkUrl(String code) {
        return "https://t.me/" + botUsername + "?start=" + code;
    }

    /**
     * Адрес страницы мероприятия на сайте (пусто, если адрес сайта не настроен).
     */
    public String eventUrl(Event event) {
        return (event == null || publicUrl.isEmpty()) ? "" : publicUrl + "/events/" + event.getId();
    }

    /**
     * Отправляет сообщение в фоне. Ошибки только пишутся в журнал.
     */
    public void send(long chatId, String text) {
        if (!isEnabled()) return;
        sender.submit(() -> {
            try {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("chat_id", chatId);
                body.put("text", text);
                body.put("disable_web_page_preview", true);
                call("sendMessage", body);
            } catch (Exception e) {
                log.warn("Telegram: сообщение не отправлено ({})", e.getClass().getSimpleName());
            }
        });
    }

    /**
     * Мгновенное уведомление студенту о мероприятии. Если вызвано внутри транзакции,
     * сообщение уходит только после её успешного завершения.
     */
    public void pushNotification(AppUser user, String text, Event event) {
        if (!isEnabled() || user == null || user.getTelegramChatId() == null || !user.isTelegramInstantOn()) return;
        String link = eventUrl(event);
        String message = link.isEmpty() ? text : text + "\n" + link;
        long chatId = user.getTelegramChatId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(chatId, message);
                }
            });
        } else {
            send(chatId, message);
        }
    }

    /**
     * Новые сообщения, которые пользователи отправили боту.
     */
    JsonNode fetchUpdates(long offset) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("offset", offset);
        body.put("timeout", 0);
        body.put("allowed_updates", new String[]{"message"});
        return call("getUpdates", body);
    }

    private JsonNode call(String method, Map<String, Object> body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + token + "/" + method))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        JsonNode json = mapper.readTree(response.body());
        if (!json.path("ok").asBoolean()) {
            // адрес запроса с токеном в журнал не пишем
            throw new IllegalStateException("Telegram API " + method + ": " + response.statusCode()
                    + " " + json.path("description").asText(""));
        }
        return json.path("result");
    }
}
