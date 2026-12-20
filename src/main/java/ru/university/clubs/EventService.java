package ru.university.clubs;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class EventService {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final EventRepository events;
    private final ClubRepository clubs;
    private final ClubFollowRepository follows;
    private final NotificationRepository notifications;
    private final TelegramService telegram;

    public EventService(EventRepository events, ClubRepository clubs,
                        ClubFollowRepository follows, NotificationRepository notifications,
                        TelegramService telegram) {
        this.telegram = telegram;
        this.events = events;
        this.clubs = clubs;
        this.follows = follows;
        this.notifications = notifications;
    }

    /** Мероприятие текущего организатора (иначе 403). */
    @Transactional(readOnly = true)
    public Event getOwned(Long id, AppUser owner) {
        Event e = events.findById(id).orElseThrow();
        checkOwner(e, owner);
        return e;
    }

    /**
     * Сохраняет мероприятие. Студенты, следящие за кружком, получают уведомление
     * при СОЗДАНИИ мероприятия и при ИЗМЕНЕНИИ даты, времени или места.
     */
    @Transactional
    public void save(Event form, Long clubId, AppUser owner) {
        boolean isNew = form.getId() == null;
        Event target;
        LocalDate oldDate = null;
        LocalTime oldTime = null;
        String oldPlace = null;
        if (isNew) {
            target = new Event();
            target.setOwner(owner);
        } else {
            target = events.findById(form.getId()).orElseThrow();
            checkOwner(target, owner);
            oldDate = target.getEventDate();
            oldTime = target.getEventTime();
            oldPlace = target.getPlace();
        }
        target.setName(form.getName());
        target.setDescription(form.getDescription());
        target.setEventDate(form.getEventDate());
        target.setEventTime(form.getEventTime());
        target.setRequirements(form.getRequirements());
        target.setPlace(form.getPlace());
        target.setContacts(form.getContacts());

        Club club = null;
        if (clubId != null) {
            club = clubs.findById(clubId).orElseThrow();
            if (!club.getOwner().getId().equals(owner.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
        }
        target.setClub(club);
        events.save(target);

        if (club != null) {
            if (isNew) {
                notifyFollowers(target);
            } else {
                notifyAboutChanges(target, oldDate, oldTime, oldPlace);
            }
        }
    }

    /** Удаляет мероприятие. Если оно ещё не прошло, подписчики кружка узнают об отмене. */
    @Transactional
    public void delete(Long id, AppUser owner) {
        Event e = events.findById(id).orElseThrow();
        checkOwner(e, owner);
        Club club = e.getClub();
        String cancelText = null;
        if (club != null && !e.getEventDate().isBefore(LocalDate.now())) {
            cancelText = "Мероприятие «" + e.getName() + "» кружка «" + club.getName() + "» ("
                + e.getEventDate().format(DATE) + ", " + e.getEventTime().format(TIME) + ") отменено";
        }
        notifications.deleteByEventId(id);
        events.delete(e);
        // мероприятия больше нет, поэтому уведомление без ссылки на него
        if (cancelText != null) {
            send(club, null, cancelText);
        }
    }

    /** Уведомляет подписчиков, если у предстоящего мероприятия изменились дата, время или место. */
    private void notifyAboutChanges(Event event, LocalDate oldDate, LocalTime oldTime, String oldPlace) {
        LocalDate today = LocalDate.now();
        if (oldDate != null && oldDate.isBefore(today) && event.getEventDate().isBefore(today)) return;

        List<String> changes = new ArrayList<>();
        if (!Objects.equals(oldDate, event.getEventDate())) {
            changes.add("дата: " + format(oldDate) + " → " + format(event.getEventDate()));
        }
        if (!Objects.equals(oldTime, event.getEventTime())) {
            changes.add("время: " + (oldTime == null ? "—" : oldTime.format(TIME)) + " → " + event.getEventTime().format(TIME));
        }
        if (!Objects.equals(oldPlace, event.getPlace())) {
            changes.add("место: " + (oldPlace == null ? "—" : oldPlace) + " → " + event.getPlace());
        }
        if (changes.isEmpty()) return;

        String text = "Изменения в мероприятии «" + event.getName() + "» кружка «" + event.getClub().getName()
            + "» — " + String.join("; ", changes);
        send(event.getClub(), event, text);
    }

    private static String format(LocalDate date) {
        return date == null ? "—" : date.format(DATE);
    }

    /** Рассылает уведомление всем студентам, следящим за кружком мероприятия. */
    @Transactional
    public void notifyFollowers(Event event) {
        if (event.getClub() == null) return;
        String text = "Новое мероприятие «" + event.getName() + "» кружка «" + event.getClub().getName()
            + "», " + event.getEventDate().format(DATE);
        send(event.getClub(), event, text);
    }

    /** Создаёт уведомление с одним текстом для каждого студента, следящего за кружком. */
    private void send(Club club, Event event, String text) {
        for (ClubFollow f : follows.findByClubId(club.getId())) {
            Notification n = new Notification();
            n.setUser(f.getStudent());
            n.setEvent(event);
            n.setText(text);
            n.setCreatedAt(LocalDateTime.now());
            notifications.save(n);
            // то же уведомление в Telegram, если студент его подключил
            telegram.pushNotification(f.getStudent(), text, event);
        }
    }

    private void checkOwner(Event e, AppUser user) {
        if (!e.getOwner().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }
}
