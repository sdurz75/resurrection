package org.dual.resurrection.intake.port.in;

import java.time.ZoneId;
import java.util.Optional;

/**
 * Il fuso orario di chi usa l'app. Nel database ci sono solo istanti assoluti (UTC); il fuso entra nelle QUERY e nella visualizzazione: i giorni («oggi», le
 * finestre di un periodo, il raggruppamento per giorno), le fasce orarie, l'ora delle registrazioni, il CSV, gli orari detti alla chat.
 * Quello in uso e' il primo che esiste: quello scelto dalla persona ({@link #configure}), altrimenti quello del suo browser (comunicato a ogni richiesta,
 * {@link #remember}), altrimenti quello del server.
 */
public interface IUserZone {

    /** Il fuso in uso per la persona corrente. */
    ZoneId zone();

    /** Il fuso scelto dalla persona; vuoto = segue il browser. */
    Optional<ZoneId> configured();

    /** L'ultimo fuso comunicato dal browser della persona corrente, se noto. */
    Optional<ZoneId> browser();

    /** Sceglie il fuso della persona corrente (un nome di regione IANA, es. {@code Europe/Rome}); un nome sconosciuto e' ignorato e ritorna {@code false}. */
    boolean configure(String zoneName);

    /** Toglie la scelta: da qui in poi vale il fuso del browser. */
    void useBrowser();

    /** Il browser comunica il suo fuso (nome IANA); un nome sconosciuto o vuoto e' ignorato. */
    void remember(String zoneName);
}
