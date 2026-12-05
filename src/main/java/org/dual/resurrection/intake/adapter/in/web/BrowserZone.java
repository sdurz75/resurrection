package org.dual.resurrection.intake.adapter.in.web;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.dual.resurrection.intake.port.in.IUserZone;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Il fuso del browser arriva nel cookie {@code app_tz}, scritto da {@code fragments/app/browser-zone} in ogni pagina: a ogni richiesta lo si passa a
 * {@code IUserZone}, cosi' e' gia' noto quando il controller (o, piu' tardi, la chat) lo usa.
 */
@Configuration
class BrowserZone implements WebMvcConfigurer {

    static final String COOKIE = "app_tz";

    private final IUserZone userZone;

    BrowserZone(IUserZone userZone) {
        this.userZone = userZone;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                Cookie[] cookies = request.getCookies();
                if (cookies != null) {
                    for (Cookie cookie : cookies) {
                        if (COOKIE.equals(cookie.getName())) {
                            // il browser lo scrive con encodeURIComponent: Europe%2FRome
                            userZone.remember(URLDecoder.decode(cookie.getValue(), StandardCharsets.UTF_8));
                        }
                    }
                }
                return true;
            }
        });
    }
}
