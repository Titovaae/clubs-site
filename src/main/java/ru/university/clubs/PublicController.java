package ru.university.clubs;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.util.concurrent.TimeUnit;

import java.security.Principal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Controller
public class PublicController {
    private static final int PAGE_SIZE = 9;    // кружков на странице списка (сетка 3 × 3)
    private static final int PANEL_SIZE = 6;   // изображений в боковой панели

    private final ClubRepository clubs;
    private final EventRepository events;
    private final AppUserRepository users;
    private final ClubFollowRepository follows;
    private final ClubPhotoRepository photos;

    public PublicController(ClubRepository clubs, EventRepository events,
                            AppUserRepository users, ClubFollowRepository follows, ClubPhotoRepository photos) {
        this.photos = photos;
        this.clubs = clubs;
        this.events = events;
        this.users = users;
        this.follows = follows;
    }

    @GetMapping("/events")
    public String events(@RequestParam(required = false) String month,
                         @RequestParam(required = false) String q,
                         @RequestParam(required = false) Long club,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                         Model model) {
        YearMonth ym;
        try {
            ym = month == null ? YearMonth.now() : YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            ym = YearMonth.now();
        }

        // дни месяца, в которые есть мероприятия
        Set<LocalDate> marked = new HashSet<>();
        for (Event e : events.findByEventDateBetween(ym.atDay(1), ym.atEndOfMonth())) {
            marked.add(e.getEventDate());
        }

        // сетка календаря: недели с понедельника
        LocalDate today = LocalDate.now();
        List<List<CalendarDay>> weeks = new ArrayList<>();
        List<CalendarDay> week = new ArrayList<>();
        int offset = ym.atDay(1).getDayOfWeek().getValue() - 1;
        for (int i = 0; i < offset; i++) {
            week.add(new CalendarDay(null, false, false));
        }
        for (int d = 1; d <= ym.lengthOfMonth(); d++) {
            LocalDate date = ym.atDay(d);
            week.add(new CalendarDay(date, marked.contains(date), date.equals(today)));
            if (week.size() == 7) {
                weeks.add(week);
                week = new ArrayList<>();
            }
        }
        if (!week.isEmpty()) {
            while (week.size() < 7) {
                week.add(new CalendarDay(null, false, false));
            }
            weeks.add(week);
        }

        String monthName = ym.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag("ru"));
        model.addAttribute("monthTitle", Character.toUpperCase(monthName.charAt(0)) + monthName.substring(1) + " " + ym.getYear());
        model.addAttribute("prevMonth", ym.minusMonths(1).toString());
        model.addAttribute("nextMonth", ym.plusMonths(1).toString());
        model.addAttribute("weeks", weeks);

        // поиск и фильтры: по тексту, кружку и дате «с»
        String query = q == null ? "" : q.trim();
        String needle = query.toLowerCase(Locale.ROOT);
        List<Event> found = new ArrayList<>();
        for (Event e : events.findAllByOrderByEventDateAscEventTimeAscIdAsc()) {
            if (club != null && (e.getClub() == null || !club.equals(e.getClub().getId()))) continue;
            if (from != null && e.getEventDate().isBefore(from)) continue;
            if (!needle.isEmpty() && !matchesEvent(e, needle)) continue;
            found.add(e);
        }
        model.addAttribute("events", found);
        model.addAttribute("clubList", clubs.findAllByOrderByNameAscIdAsc());
        model.addAttribute("q", query);
        model.addAttribute("clubId", club);
        model.addAttribute("from", from);
        model.addAttribute("filtered", !query.isEmpty() || club != null || from != null);
        return "events";
    }

    @GetMapping("/events/{id}")
    public String event(@PathVariable Long id, Model model) {
        model.addAttribute("event", events.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "event";
    }

    @GetMapping("/events/day/{date}")
    public String eventsOfDay(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date, Model model) {
        model.addAttribute("date", date);
        model.addAttribute("month", YearMonth.from(date).toString());
        model.addAttribute("events", events.findByEventDateOrderByEventTimeAsc(date));
        return "events-day";
    }

    /** Главная страница — каталог кружков (поиск по названию и описанию, фильтр по дню недели). */
    @GetMapping({"/", "/clubs"})
    public String clubs(@RequestParam(defaultValue = "1") int page,
                        @RequestParam(required = false) String q,
                        @RequestParam(required = false) Integer day,
                        Model model) {
        String query = q == null ? "" : q.trim();
        String needle = query.toLowerCase(Locale.ROOT);
        DayOfWeek dayOfWeek = (day != null && day >= 1 && day <= 7) ? DayOfWeek.of(day) : null;

        List<Club> found = new ArrayList<>();
        for (Club c : clubs.findAllByOrderByNameAscIdAsc()) {
            if (dayOfWeek != null && c.getSessions().stream().noneMatch(s -> s.getDayOfWeek() == dayOfWeek)) continue;
            if (!needle.isEmpty() && !matchesClub(c, needle)) continue;
            found.add(c);
        }

        int totalPages = (found.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        page = Math.max(1, Math.min(page, Math.max(totalPages, 1)));
        int from = Math.min((page - 1) * PAGE_SIZE, found.size());
        int to = Math.min(from + PAGE_SIZE, found.size());

        // параметры поиска для ссылок пагинации
        StringBuilder qs = new StringBuilder();
        if (!query.isEmpty()) qs.append("&q=").append(UriUtils.encodeQueryParam(query, StandardCharsets.UTF_8));
        if (dayOfWeek != null) qs.append("&day=").append(dayOfWeek.getValue());

        model.addAttribute("clubs", found.subList(from, to));
        model.addAttribute("page", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("q", query);
        model.addAttribute("day", dayOfWeek == null ? null : dayOfWeek.getValue());
        model.addAttribute("qs", qs.toString());
        model.addAttribute("total", found.size());
        Map<Integer, String> days = new LinkedHashMap<>();
        for (DayOfWeek d : DayOfWeek.values()) days.put(d.getValue(), ClubSession.dayTitle(d));
        model.addAttribute("days", days);
        model.addAttribute("filtered", !query.isEmpty() || dayOfWeek != null);
        return "clubs";
    }

    /** Фотография кружка. Адрес содержит ?v=версия, поэтому браузер может хранить её долго. */
    @GetMapping("/clubs/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable Long id) {
        ClubPhoto photo = photos.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok()
            .contentType(MediaType.IMAGE_JPEG)
            .cacheControl(CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic())
            .body(photo.getData());
    }

    @GetMapping("/clubs/{id}")
    public String club(@PathVariable Long id, Principal principal, Model model) {
        List<Club> all = clubs.findAllByOrderByNameAscIdAsc();
        int index = -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getId().equals(id)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        // окно из 6 кружков вокруг текущего
        int from = Math.max(0, Math.min(index - PANEL_SIZE / 2 + 1, all.size() - PANEL_SIZE));
        int to = Math.min(all.size(), from + PANEL_SIZE);

        model.addAttribute("club", all.get(index));
        model.addAttribute("panel", all.subList(from, to));
        model.addAttribute("prev", index > 0 ? all.get(index - 1) : null);
        model.addAttribute("next", index < all.size() - 1 ? all.get(index + 1) : null);
        model.addAttribute("listPage", index / PAGE_SIZE + 1);

        // ближайшие мероприятия этого кружка
        LocalDate today = LocalDate.now();
        List<Event> upcoming = new ArrayList<>();
        for (Event e : events.findByClubIdOrderByEventDateAscEventTimeAsc(id)) {
            if (!e.getEventDate().isBefore(today)) upcoming.add(e);
        }
        model.addAttribute("clubEvents", upcoming);

        // следит ли текущий студент за кружком
        boolean following = false;
        if (principal != null) {
            AppUser u = users.findByUsername(principal.getName()).orElse(null);
            following = u != null && u.getRole() == Role.STUDENT && follows.existsByClubIdAndStudentId(id, u.getId());
        }
        model.addAttribute("following", following);
        return "club";
    }

    private static boolean matchesClub(Club c, String needle) {
        return contains(c.getName(), needle) || contains(c.getDescription(), needle);
    }

    private static boolean matchesEvent(Event e, String needle) {
        return contains(e.getName(), needle) || contains(e.getDescription(), needle)
            || contains(e.getPlace(), needle)
            || (e.getClub() != null && contains(e.getClub().getName(), needle));
    }

    private static boolean contains(String text, String needle) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(needle);
    }
}
