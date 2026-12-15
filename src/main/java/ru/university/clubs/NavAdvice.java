package ru.university.clubs;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Данные для шапки сайта на каждой странице:
 * path — текущий адрес (чтобы подсветить активный пункт меню),
 * loginNext — адрес, на который вернуть пользователя после входа или регистрации.
 */
@ControllerAdvice
public class NavAdvice {

    @ModelAttribute("path")
    public String path(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        return (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) ? uri.substring(ctx.length()) : uri;
    }

    @ModelAttribute("loginNext")
    public String loginNext(HttpServletRequest request) {
        if (!"GET".equals(request.getMethod())) return null;
        String query = request.getQueryString();
        String current = path(request) + (query == null ? "" : "?" + query);
        return SafeRedirect.clean(current);
    }
}
