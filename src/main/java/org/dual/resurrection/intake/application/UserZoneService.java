package org.dual.resurrection.intake.application;

import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import com.trenolab.hexa.core.authz.domain.MultiUserEnabledEvent;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.intake.domain.UserZoneSetting;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.dual.resurrection.intake.port.out.IUserZoneStore;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Il fuso di ciascun utente: quello scelto (nel database, con una copia in memoria perche' si legge a ogni calcolo di un giorno), altrimenti l'ultimo
 * comunicato dal suo browser (solo in memoria: la chat lavora fuori dalla richiesta e non vede il cookie, ma la pagina da cui parte l'ha gia' comunicato;
 * dopo un riavvio vale il fuso del server fino alla prima pagina aperta), altrimenti quello del server.
 */
@Service
public class UserZoneService implements IUserZone {

    private final IDataScope scope;
    private final IUserZoneStore store;
    private final Map<String, ZoneId> browser = new ConcurrentHashMap<>();
    /** Il fuso scelto per ogni proprietario gia' letto ({@code Optional.empty()} = non ne ha scelto uno). */
    private final Map<String, Optional<ZoneId>> chosen = new ConcurrentHashMap<>();

    public UserZoneService(IDataScope scope, IUserZoneStore store) {
        this.scope = scope;
        this.store = store;
    }

    @Override
    public ZoneId zone() {
        return configured().or(this::browser).orElseGet(ZoneId::systemDefault);
    }

    @Override
    public Optional<ZoneId> configured() {
        return chosen.computeIfAbsent(scope.ownerKey(), owner -> store.findMine().map(UserZoneSetting::zone));
    }

    @Override
    public Optional<ZoneId> browser() {
        return Optional.ofNullable(browser.get(scope.ownerKey()));
    }

    @Override
    @Transactional
    public boolean configure(String zoneName) {
        Optional<ZoneId> zone = parse(zoneName);
        if (zone.isEmpty()) {
            return false;
        }
        UserZoneSetting row = store.findMine().orElseGet(store::newForMe);
        row.update(zone.get());
        store.save(row);
        chosen.put(scope.ownerKey(), zone);
        return true;
    }

    @Override
    @Transactional
    public void useBrowser() {
        store.deleteMine();
        chosen.put(scope.ownerKey(), Optional.empty());
    }

    @Override
    public void remember(String zoneName) {
        parse(zoneName).ifPresent(zone -> browser.put(scope.ownerKey(), zone));
    }

    /** Come i dati di diario: accesa la multiutenza il fuso di {@code local} passa all'amministratore. */
    @EventListener
    @Transactional
    void onMultiUserEnabled(MultiUserEnabledEvent event) {
        store.reassignOwner(IDataScope.LOCAL_OWNER, event.userId());
        chosen.clear();
        Optional.ofNullable(browser.remove(IDataScope.LOCAL_OWNER)).ifPresent(zone -> browser.put(event.userId(), zone));
    }

    @EventListener
    @Order(50)
    @Transactional
    void onUserDeleted(UserDeletedEvent event) {
        store.deleteByOwner(event.userId());
        chosen.remove(event.userId());
        browser.remove(event.userId());
    }

    /**
     * Solo nomi di regione (Europe/Rome, UTC...): il nome finisce in una query con {@code AT TIME ZONE}, dove un offset come {@code +05:00} avrebbe il segno
     * invertito.
     */
    private static Optional<ZoneId> parse(String zoneName) {
        if (zoneName == null || !ZoneId.getAvailableZoneIds().contains(zoneName.strip())) {
            return Optional.empty();
        }
        return Optional.of(ZoneId.of(zoneName.strip()));
    }
}
