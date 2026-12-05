package org.dual.resurrection.intake.adapter.in.web;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import jakarta.servlet.http.Cookie;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;

/** Il cookie {@code app_tz} diventa il fuso dell'utente a ogni richiesta; senza cookie non cambia nulla. Senza Docker. */
class BrowserZoneTest {

    private final IUserZone userZone = mock(IUserZone.class);

    private HandlerInterceptor interceptor() {
        class Registry extends InterceptorRegistry {
            HandlerInterceptor first() {
                return (HandlerInterceptor) getInterceptors().get(0);
            }
        }
        Registry registry = new Registry();
        new BrowserZone(userZone).addInterceptors(registry);
        return registry.first();
    }

    @Test
    void theCookieIsPassedToTheUserZone() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("other", "x"), new Cookie(BrowserZone.COOKIE, "Europe%2FRome"));
        interceptor().preHandle(request, new MockHttpServletResponse(), new Object());
        verify(userZone).remember("Europe/Rome");
    }

    @Test
    void withoutTheCookieNothingIsRemembered() throws Exception {
        interceptor().preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), new Object());
        verify(userZone, never()).remember(org.mockito.ArgumentMatchers.any());
    }
}
