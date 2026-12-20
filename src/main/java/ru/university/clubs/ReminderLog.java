package ru.university.clubs;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Запись о том, что напоминание уже отправлено, чтобы оно не пришло дважды.
 */
@Entity
@Table(name = "reminder_log",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "event_id", "hours", "event_start"}))
public class ReminderLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(nullable = false)
    private int hours;

    /**
     * Время начала на момент отправки: после переноса мероприятия напоминание придёт заново.
     */
    @Column(name = "event_start", nullable = false)
    private LocalDateTime eventStart;

    protected ReminderLog() {
    }

    public ReminderLog(Long userId, Long eventId, int hours, LocalDateTime eventStart) {
        this.userId = userId;
        this.eventId = eventId;
        this.hours = hours;
        this.eventStart = eventStart;
    }
}
