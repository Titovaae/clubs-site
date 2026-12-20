package ru.university.clubs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Каждую минуту отправляет в Telegram напоминания о ближайших мероприятиях
 * тем подписчикам кружка, кто выбрал время напоминания (за 1, 3 часа или за сутки).
 */
@Component
public class ReminderScheduler {
    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    /**
     * Если напоминание опоздало больше чем на столько минут (например, сайт был выключен), его не отправляем.
     */
    private static final int LATE_MINUTES = 30;

    private final EventRepository events;
    private final ClubFollowRepository follows;
    private final ReminderLogRepository reminders;
    private final TelegramService telegram;

    public ReminderScheduler(EventRepository events, ClubFollowRepository follows,
                             ReminderLogRepository reminders, TelegramService telegram) {
        this.events = events;
        this.follows = follows;
        this.reminders = reminders;
        this.telegram = telegram;
    }

    @Scheduled(cron = "0 * * * * *")
    @Transactional
    public void sendReminders() {
        if (!telegram.isEnabled()) return;
        LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);
        LocalDate today = now.toLocalDate();

        for (Event event : events.findByEventDateBetween(today, today.plusDays(2))) {
            if (event.getClub() == null) continue;
            LocalDateTime start = LocalDateTime.of(event.getEventDate(), event.getEventTime());
            if (!start.isAfter(now)) continue;

            List<ClubFollow> followers = null;
            for (int hours : TelegramAccountService.REMINDER_OPTIONS.keySet()) {
                LocalDateTime due = start.minusHours(hours);
                if (now.isBefore(due) || now.isAfter(due.plusMinutes(LATE_MINUTES))) continue;
                if (followers == null) followers = follows.findByClubId(event.getClub().getId());

                for (ClubFollow follow : followers) {
                    AppUser student = follow.getStudent();
                    if (!student.isTelegramLinked() || !student.getReminderSet().contains(hours)) continue;
                    if (reminders.existsByUserIdAndEventIdAndHoursAndEventStart(
                            student.getId(), event.getId(), hours, start)) continue;
                    reminders.save(new ReminderLog(student.getId(), event.getId(), hours, start));
                    telegram.send(student.getTelegramChatId(), text(event, hours));
                }
            }
        }
    }

    /**
     * Раз в сутки удаляет записи об отправленных напоминаниях для прошедших мероприятий.
     */
    @Scheduled(cron = "0 30 0 * * *")
    @Transactional
    public void cleanup() {
        reminders.deleteByEventStartBefore(LocalDateTime.now().minusDays(2));
        log.info("Очистка журнала напоминаний выполнена");
    }

    private String text(Event event, int hours) {
        String when = hours == 1 ? "через 1 час" : hours == 24 ? "через сутки" : "через " + hours + " часа";
        StringBuilder sb = new StringBuilder("Напоминание: " + when + " мероприятие «" + event.getName()
                + "» кружка «" + event.getClub().getName() + "».\n");
        sb.append("Когда: ").append(event.getEventDate().format(DATE)).append(" в ").append(event.getEventTime().format(TIME));
        if (event.getPlace() != null && !event.getPlace().isBlank()) {
            sb.append("\nГде: ").append(event.getPlace());
        }
        String link = telegram.eventUrl(event);
        if (!link.isEmpty()) sb.append("\n").append(link);
        return sb.toString();
    }
}
