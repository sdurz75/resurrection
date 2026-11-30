package org.dual.resurrection.shared.adapter.in.web;

import java.util.List;
import com.trenolab.hexa.core.authz.port.in.IAccess;
import com.trenolab.hexa.core.web.ILayoutContributor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/** Le voci della barra in basso su mobile (al massimo 5): Oggi, Andamento, Pasti, Chat. Senza voci non compaiono barra e menu account. */
@Component
class TrackerLayout implements ILayoutContributor {

    private final IAccess access;

    TrackerLayout(IAccess access) {
        this.access = access;
    }

    @Override
    public List<BottomNavEntry> bottomNav(HttpServletRequest request) {
        List<BottomNavEntry> entries = new java.util.ArrayList<>();
        if (access.can("tracker:use")) {
            entries.add(new BottomNavEntry("/", "bottomNav.today", "home"));
            entries.add(new BottomNavEntry("/dashboard", "bottomNav.dashboard", "sliders"));
            entries.add(new BottomNavEntry("/meals", "bottomNav.meals", "book"));
        }
        if (access.can("chat:use")) {
            entries.add(new BottomNavEntry("/deep-chat", "bottomNav.chat", "chat"));
        }
        return entries;
    }
}
