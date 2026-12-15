package ru.university.clubs;

/** Проверка адреса возврата (параметр next), чтобы нельзя было увести пользователя на чужой сайт. */
final class SafeRedirect {
    private SafeRedirect() {}

    /** Возвращает адрес, если он безопасен (путь внутри сайта), иначе null. */
    static String clean(String next) {
        if (next == null) return null;
        next = next.trim();
        if (next.isEmpty() || next.length() > 300) return null;
        if (!next.startsWith("/") || next.startsWith("//")) return null;
        if (next.contains("\\") || next.contains("\r") || next.contains("\n")) return null;
        if (next.startsWith("/login") || next.startsWith("/register") || next.startsWith("/logout")) return null;
        return next;
    }
}
