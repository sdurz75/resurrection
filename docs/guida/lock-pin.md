# Blocco con PIN

Blocco con PIN dell'app, nel core (`core.lock`: non e' una feature PWA), per utente.

## Uso in un host

Ogni app costruita su hexa-core ha il blocco con PIN: nessuna dipendenza in più. Senza PIN impostato non cambia nulla; l'utente lo attiva da [PIN](/security), nel menu «Gestione» (la voce la aggiunge `navSystemCore`).

### Come funziona

- **Cancello lato server**: con il PIN attivo e la sessione bloccata passano solo `/unlock`, `/lock/now`, `/js/`, `/css/`, i path delle librerie e quelli che aggiungete voi con `app.lock.exempt-paths` (elenco separato da virgole, relativi al context path, un `/` finale vale come prefisso). Tutto il resto, `/events` e `/images/**` compresi, risponde con un redirect a `/unlock?next=...` (navigazione) o con un 401 (htmx, fetch, immagini). Un blocco solo nel browser sarebbe cosmetico.
- **Sessione e inattività**: lo sblocco vive nella sessione HTTP. Conta l'ultimo input vero dell'utente, che il browser comunica con `POST /lock/touch`; le richieste automatiche (polling, SSE) non contano, altrimenti l'app non si bloccherebbe mai. Scaduto il timeout il server blocca da solo.
- **PIN**: 4-8 cifre, solo l'hash PBKDF2 (con sale) nella tabella `hx_lock`; dal quarto errore i tentativi rallentano (5 s, poi si raddoppia fino a 15 minuti). Ogni modifica a un blocco attivo chiede il PIN attuale. Oltre al rallentamento per utente c'è un limite per sessione: dopo 5 PIN sbagliati in 15 minuti `POST /unlock` è respinto senza confrontare il PIN (nemmeno quello giusto) finché la finestra non passa; chi scarta il cookie ottiene una sessione nuova, quindi un limite per IP va messo nel reverse proxy.
- **Per utente**: il PIN è dell'utente corrente (`ILock` agisce sempre su di lui). L'app a utente singolo ha un solo utente, `local`, e funziona come prima. Con la [multiutenza](./authz.md) ognuno imposta il suo PIN dalla pagina PIN (permesso `security:own`) e ha il suo timeout e i suoi tentativi; lo sblocco di una sessione vale solo per l'utente che l'ha fatto. Un amministratore con `security:admin` può **azzerare** il PIN di un altro utente (mai leggerlo o impostarlo per lui, e mai il proprio).
- **Recupero**: `app.lock.reset=true` (variabile `HX_LOCK_RESET`) all'avvio spegne il blocco di **tutti** senza PIN e lo registra negli eventi; va tolta dopo l'uso. È anche il recupero di un amministratore unico che ha dimenticato il suo PIN con la multiutenza accesa. Il comando `set-pin` imposta il PIN dell'utente locale e con la multiutenza accesa rifiuta.

### Cosa fa e cosa no

Protegge da un dispositivo incustodito o da un altro browser. Non cifra nulla (i dati in `localStorage` restano in chiaro) e, senza [hexa-module-oauth2](./oauth2.md) (e quindi senza Spring Security), è l'unico accesso all'app. Con hexa-module-oauth2 il PIN resta sopra l'accesso: prima si entra con il provider, poi, dopo un periodo di inattività, serve il PIN. Il backup include la tabella `hx_lock`. Accendere la multiutenza lascia il vecchio PIN dell'app a utente singolo senza proprietario: finché un utente non imposta il suo, quell'utente non è protetto da PIN.

### Estenderlo dalla vostra app o da una libreria

- Un path che deve restare raggiungibile da bloccati (per esempio un webhook) si aggiunge con `app.lock.exempt-paths`; una libreria implementa la porta `ILockExemptPaths`.
- Una libreria opzionale che ha UI ingaggia il layout del core implementando `ILayoutContributor` (fragment per `<head>` e fine `<body>`, voci del menu «Gestione»): il core non la conosce, la raccoglie. Il blocco usa lo stesso meccanismo per lo script di inattività e per la voce «PIN».

### Testare

`PagesRenderingTests` verifica che la pagina PIN si apra senza PIN e che l'app resti libera. Gli scenari del cancello (redirect, 401, scadenza, `next` ostile) sono in `LockHostTest` di hexa-core.

## Interni (per chi modifica hexa)

- **Per utente**: `ILock` riguarda l'utente CORRENTE; chiave `ILock#ownerKey()` (id utente; locale e sistema, cioe' CLI e avvio, = `local`: UNA funzione per servizio, sessione, cancello e comandi). `hx_lock`: una riga per `owner_key` (migrazione `V2026_10_09_2000`, TRASFORMA la riga unica in `local`). Cache per proprietario (`LockSnapshots`) invalidata SEMPRE per il proprietario BERSAGLIO, mai per l'utente corrente (azzeramento, `UserDeletedEvent`). Sblocco in sessione = `LockSessions.Unlocked(ownerKey, lastInput)` Serializable: sbloccata da un altro utente (o col vecchio segno `Long`) vale bloccata.
- **Azzeramento**: con multiutenza accesa un amministratore con `security:admin` AZZERA (mai legge o imposta) il PIN di un altro (`ILockAdmin`; regola nel servizio: mai il proprio, serve il PIN attuale; amministratore unico: `HX_LOCK_RESET`). Accendere la multiutenza lascia il PIN `local` senza proprietario: nessuno e' protetto finche' non imposta il suo.
- **Cancello lato server** (`LockInterceptor` su `/**`): a sessione bloccata passano SOLO `/unlock`, `/lock/now`, `/js/`, `/css/`, `ILockExemptPaths`, `app.lock.exempt-paths`; `/images/**` ed `/events` compresi (401). Navigazione = redirect a `/unlock?next=` (solo path locali, mai `//host`), htmx = 401 + `HX-Redirect` (tranne gia' su `/unlock`: ciclo), il resto 401.
- **Inattivita'**: stato nella SESSIONE HTTP (altro browser = bloccato; `changeSessionId` allo sblocco). Ultimo input aggiornato SOLO da sblocco e `POST /lock/touch` (`fragments/core/lock-idle.html`, input VERI): il polling/SSE non deve contare, o l'app non si bloccherebbe mai. Timeout + 30 s: blocca il server.
- **PIN e tentativi**: PBKDF2-HMAC-SHA256, 600.000 iterazioni, sale casuale, confronto a tempo costante; mai il PIN. Dal 4o errore rallentamento persistito (5 s raddoppiando fino a 15 min) PER PROPRIETARIO; ma `POST /unlock` e' raggiungibile da un anonimo (chi sbaglia a ripetizione terrebbe fuori l'utente vero), percio' c'e' anche un limite PER SESSIONE HTTP (`LockSessions`: 5 PIN sbagliati ogni 15 min, poi respinto SENZA confrontare il PIN, nemmeno il giusto, e senza toccare il contatore del proprietario; i rifiuti per rallentamento del proprietario, `LockException#retryAfterSeconds` > 0, non lo consumano; uno sblocco lo azzera). Limite noto: scartando il cookie si ha una sessione nuova: il limite per IP va nel reverse proxy. `LockException` = `REJECTED`.
- **Recupero**: `app.lock.reset=true` / `HX_LOCK_RESET=true` spegne per TUTTI e scrive l'evento. `java -jar app.jar set-pin <pin>` (`LockCliRunner`, profilo `backup`, SENZA PIN attuale, 0/1/2; `ILock#forceSetPin`: spento = attiva col timeout di default, acceso = cambia PIN tenendo il timeout e azzerando i tentativi) imposta il PIN di `local` e con multiutenza accesa RIFIUTA.
- **Minaccia**: dispositivo incustodito o altro browser; non cifra nulla. Senza hexa-module-oauth2 il PIN e' l'unico accesso; con oauth2 sta sopra.
- Test: `LockHostTest`. Non verificato dal vero: script di inattivita' nel browser, redirect nel service worker della PWA.
