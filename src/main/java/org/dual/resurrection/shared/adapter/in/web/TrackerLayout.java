package org.dual.resurrection.shared.adapter.in.web;

import java.util.List;
import com.trenolab.hexa.core.authz.port.in.IAccess;
import com.trenolab.hexa.core.web.ILayoutContributor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/** Le voci della barra in basso su mobile (al massimo 5): Oggi, Andamento, Chat. Senza voci non compaiono barra e menu account. */
@Component
class TrackerLayout implements ILayoutContributor {

    private final IAccess access;

    TrackerLayout(IAccess access) {
        this.access = access;
    }

    /** Lo script che comunica al server il fuso del browser (cookie {@code app_tz}): in ogni pagina. */
    @Override
    public List<String> head(HttpServletRequest request) {
        return List.of("fragments/app/browser-zone :: script");
    }

    /** «Fasce orarie e fuso» nel menu Gestione (gruppo Configurazione). */
    @Override
    public List<NavEntry> manageMenu() {
        return access.can("tracker:use") ? List.of(new NavEntry("/day-parts", "header.nav.dayParts")) : List.of();
    }

    @Override
    public List<BottomNavEntry> bottomNav(HttpServletRequest request) {
        List<BottomNavEntry> entries = new java.util.ArrayList<>();
        if (access.can("tracker:use")) {
            entries.add(new BottomNavEntry("/", "bottomNav.today", "home"));
            entries.add(new BottomNavEntry("/trends", "bottomNav.dashboard", "sliders"));
        }
        if (access.can("chat:use")) {
            entries.add(new BottomNavEntry("/deep-chat", "bottomNav.chat", "chat"));
        }
        return entries;
    }
}
