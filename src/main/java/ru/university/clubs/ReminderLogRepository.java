package ru.university.clubs;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

public interface ReminderLogRepository extends JpaRepository<ReminderLog, Long> {
    boolean existsByUserIdAndEventIdAndHoursAndEventStart(Long userId, Long eventId, int hours, LocalDateTime eventStart);

    void deleteByEventStartBefore(LocalDateTime time);
}
