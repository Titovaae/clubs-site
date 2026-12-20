package ru.university.clubs;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.TreeSet;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String username;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false)
    private String fullName;

    private String groupName;   // студент
    private Integer course;     // студент
    private String contacts;    // организатор

    // ---- Telegram (студент) ----
    private Long telegramChatId;                 // пусто — Telegram не подключён
    private String telegramLinkCode;             // одноразовый код привязки
    private LocalDateTime telegramLinkExpires;   // до какого времени действует код
    private Boolean telegramInstant;             // сообщать о новых и изменённых мероприятиях (пусто = да)
    private String reminderHours;                // за сколько часов напоминать, например "3,24"

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getGroupName() { return groupName; }
    public void setGroupName(String groupName) { this.groupName = groupName; }
    public Integer getCourse() { return course; }
    public void setCourse(Integer course) { this.course = course; }

    public Long getTelegramChatId() {
        return telegramChatId;
    }

    public void setTelegramChatId(Long telegramChatId) {
        this.telegramChatId = telegramChatId;
    }

    public String getTelegramLinkCode() {
        return telegramLinkCode;
    }

    public void setTelegramLinkCode(String telegramLinkCode) {
        this.telegramLinkCode = telegramLinkCode;
    }

    public LocalDateTime getTelegramLinkExpires() {
        return telegramLinkExpires;
    }

    public void setTelegramLinkExpires(LocalDateTime telegramLinkExpires) {
        this.telegramLinkExpires = telegramLinkExpires;
    }

    public Boolean getTelegramInstant() {
        return telegramInstant;
    }

    public void setTelegramInstant(Boolean telegramInstant) {
        this.telegramInstant = telegramInstant;
    }

    public String getReminderHours() {
        return reminderHours;
    }

    public void setReminderHours(String reminderHours) {
        this.reminderHours = reminderHours;
    }

    public boolean isTelegramLinked() {
        return telegramChatId != null;
    }

    public boolean isTelegramInstantOn() {
        return telegramInstant == null || telegramInstant;
    }

    /**
     * Часы, за которые студент хочет получать напоминания.
     */
    public Set<Integer> getReminderSet() {
        Set<Integer> result = new TreeSet<>();
        if (reminderHours != null) {
            for (String part : reminderHours.split(",")) {
                try {
                    result.add(Integer.parseInt(part.trim()));
                } catch (NumberFormatException ignored) {
                    // пропускаем некорректные значения
                }
            }
        }
        return result;
    }

    public String getContacts() { return contacts; }
    public void setContacts(String contacts) { this.contacts = contacts; }
}
