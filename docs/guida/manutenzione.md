# Modalità manutenzione

L'app si mette da sola in manutenzione per un lavoro che non tollera di essere usata nel frattempo: oggi il ripristino di un backup da `/backup` (vedi [storage-segreti-backup](./storage-segreti-backup.md#backup-e-ripristino-dalla-ui-backup)). Il sottosistema è `core.maintenance` di `hexa-core`. Non c'è niente da aggiungere né un'opzione dell'archetype, ma chiede tre cose al deploy e una al codice dell'host, se ha thread propri.

## Uso in un host

### Cosa succede in manutenzione

- **Ogni richiesta riceve la pagina «in manutenzione»**: una navigazione ottiene un 503 con la pagina allo stesso URL. La pagina si ricarica da sola e, finita la manutenzione, torna la pagina chiesta. Una richiesta htmx ottiene un 503 con `HX-Redirect` verso `/maintenance`, il resto (`fetch`, SSE, immagini) un 503 con `Retry-After`. La risposta arriva prima di Spring Security, del PIN e dei permessi: durante un ripristino utenti e sessioni di accesso possono non esserci.
- **Restano aperti** solo gli asset statici (`/js/`, `/css/`, `/brand/`, `/favicon.ico`) e la salute di Actuator con i suoi sotto-percorsi (`/actuator/health`, `/liveness`, `/readiness`). Un healthcheck del container non deve uccidere un ripristino in corso.
- **Il lavoro in background si ferma**: nessun job parte, nemmeno «Esegui ora»; i task in corso ricevono uno stop e quelli nuovi sono rifiutati; un export in corso ritarda la manutenzione; le risposte della chat in corso si annullano.
- **Solo chi ha avviato il lavoro**, dallo stesso browser, vede la fase, l'eventuale errore e i pulsanti «Riprova» e «Annulla e torna all'app». Il browser porta un cookie `hx_maintenance` (HttpOnly, SameSite=Strict); il server ne conserva solo l'hash.
- **Il lavoro finisce** in tre modi: l'app esce dalla manutenzione; si riavvia (il ripristino riuscito); oppure resta in manutenzione con l'errore finché chi l'ha avviato non riprova o annulla.

### Cosa chiede al deploy

1. **Una restart policy.** Il riavvio controllato fa uscire il processo con il codice `3` (`IMaintenance.RESTART_EXIT_CODE`), e a farlo ripartire è chi lo supervisiona: in compose `restart: unless-stopped` o `on-failure`, in systemd `Restart=on-failure`. Senza policy l'app resta spenta, e la pagina lo dice.
2. **Un volume per `HX_BACKUP_DIR`.** Lo stato di un ripristino sta lì, non nel database, e deve sopravvivere al riavvio.
3. **Un reverse proxy che non trasformi il 503**: la pagina di manutenzione deve arrivare al browser così com'è. Alcune configurazioni sostituiscono le pagine 5xx con una propria (in nginx `proxy_intercept_errors on` con `error_page 503`): va lasciato passare almeno `/maintenance`.

### Thread propri dell'host: `IMaintenanceParticipant`

Job (`IJob`) e task (`ITask`) si fermano da soli. Un host che ha thread propri che scrivono nel database (una coda, un consumer, un `ExecutorService` suo) implementa la SPI `IMaintenanceParticipant` (`com.trenolab.hexa.core.maintenance.port.in`). Il core raccoglie tutti i bean; non serve registrarli.

```java
@Component
class ImportQueue implements IMaintenanceParticipant {

    private final AtomicBoolean paused = new AtomicBoolean();
    private final AtomicInteger working = new AtomicInteger();

    void submit(Item item) {
        if (paused.get()) {
            return; // o si accoda per dopo: in manutenzione non si scrive nel database
        }
        working.incrementAndGet();
        executor.execute(() -> {
            try {
                process(item);
            } finally {
                working.decrementAndGet();
            }
        });
    }

    @Override
    public void onEnter() {          // non deve bloccare: chiede lo stop e ritorna
        paused.set(true);
    }

    @Override
    public boolean quiet() {         // true quando non c'e' piu' niente in corso
        return working.get() == 0;
    }

    @Override
    public void onExit() {           // la manutenzione e' finita senza riavvio
        paused.set(false);
    }
}
```

- `onEnter` non blocca: un lavoro lungo si ferma in modo cooperativo. Chi entra in manutenzione aspetta che tutti i partecipanti siano `quiet()` (il ripristino al più 90 secondi, poi si ferma senza toccare niente e si può annullare).
- `onExit` arriva solo se la manutenzione finisce senza riavvio (per esempio con «Annulla»); dopo un riavvio i bean ripartono comunque da zero.
- Lo stato vive in memoria: un partecipante non salva niente per la manutenzione.

### Usare la manutenzione per un proprio lavoro

`IMaintenance` è una porta `in` come le altre, ma si usa per un lavoro solo, con conseguenze per tutti: oggi serve al ripristino e un host di norma non la chiama. Il ciclo, se servisse:

1. `MaintenanceTicket ticket = maintenance.enter("chiave.del.motivo", actions)`: chiude subito il cancello e ritorna il biglietto. Il gettone (`ticket.token()`) va nel cookie `MaintenanceTicket.COOKIE` di chi lo avvia, come fa `BackupController`. `actions` dice cosa fanno «Riprova» e «Annulla».
2. Su un thread proprio: `maintenance.awaitQuiet(timeout)`, poi il lavoro, con `maintenance.phase("chiave.della.fase")` per la pagina.
3. Alla fine `maintenance.exit()`, `maintenance.restart()` oppure `maintenance.failed(messaggio, annullabile)`. Mai `exit` dopo un errore che lascia i dati a metà.
4. Se il lavoro deve sopravvivere a un riavvio, il suo stato va su disco e all'avvio si rientra con `maintenance.resume(...)` dall'inizializzazione di un bean, prima che l'app serva richieste (come `BackupRestoreService`).

Una sola manutenzione alla volta: `enter` con la manutenzione già accesa lancia `MaintenanceException`.

### Testare

Un test che porta un lavoro fino al riavvio sostituisce l'uscita con un mock, altrimenti il processo dei test esce:

```java
@MockitoBean
private IApplicationExit applicationExit;
...
verify(applicationExit, timeout(60_000)).exitLater(IMaintenance.RESTART_EXIT_CODE);
```

Dopo il test `maintenance.exit()` (in un `@AfterEach`) e, se il contesto ha attraversato un riavvio simulato, `@DirtiesContext`. Esempi: `BackupFromUiTest` e `BackupResumeAtStartupTest` in `hexa-integration-tests`.

## Interni (per chi modifica hexa)

- **Porte**: `IMaintenance` (`MaintenanceService`, in memoria, `@Profile("!backup")`: i comandi del jar non hanno niente da fermare) e la SPI `IMaintenanceParticipant` (`onEnter` non bloccante, `quiet`, `onExit`), elencata in `HOST_SPIS` di `ArchitectureTest`. I partecipanti si leggono a ogni uso da un `ObjectProvider`, mai nel costruttore: job e task sono a loro volta partecipanti e un `resume` all'avvio li crea dentro l'inizializzazione di un altro bean (`BackupResumeAtStartupTest` prova che non fa cicli). Uscita = porta `out` `IApplicationExit`.
- **Partecipanti oggi**: `JobService` (nessuna esecuzione, nemmeno «Esegui ora» o `trigger`; un tick in pausa non lascia una run `SKIPPED`; `quiet` = nessuno slot in corso; un job non ha stop cooperativo, si aspetta che finisca), `TaskService` (`submit` rifiuta con `tasks.error.maintenance`, le run vive ricevono uno stop come quello dell'utente anche se `nonCancellable`, interrupt dopo la grazia; `quiet` = nessun thread di esecuzione vivo, contato fino alla scrittura dell'esito), `BackupExportsService` (niente export nuovi; `quiet` = nessuno in corso), `ChatTurnService` di hexa-module-ai (`ChatTurnRegistry#cancelAll`, `quiet` = nessun turno in corso), il cancello `MaintenanceGate` (richieste HTTP in corso, solo la parte sincrona: un flusso SSE già avviato non tiene la manutenzione).
- **Cancello** (`MaintenanceGate`, `MaintenanceWebConfig`): filtro servlet registrato con `FilterRegistrationBean` all'ordine `-104`, dopo `RequestContextFilter` (`-105`) e PRIMA della catena di Spring Security (`-100`), solo per il dispatch `REQUEST`. PIN, permessi e sessioni di accesso leggono il database, che durante un ripristino è bloccato da un `TRUNCATE` o svuotato. Fuori manutenzione conta le richieste e rimanda `/maintenance` alla home.
- **Mai `sendError`** nel cancello: in Tomcat fa un dispatch a `/error`, cioè Spring MVC, `error.html` col layout e i suoi `@ControllerAdvice`, che leggono il database. Ogni risposta è `setStatus` più un testo (`MaintenanceGate#plain`); i test unitari verificano `getErrorMessage() == null`, perché MockMvc il dispatch di errore non lo fa.
- **Azioni** `POST /maintenance/retry` e `/maintenance/abort`: gettone del biglietto (`MaintenanceTicket#matches`, confronto a tempo costante sull'hash SHA-256) e stessa origine con la regola di `SameOriginFilter` di hexa-module-oauth2 (`Sec-Fetch-Site`, poi `Origin` contro `X-Forwarded-Host`, `Host` e il nome del server già riscritto dagli header inoltrati). Esito con un 303; un rifiuto rimostra la pagina con il motivo.
- **Pagina** (`templates/core/maintenance.html`, `MaintenancePage`): resa dal filtro con l'`ITemplateEngine` di Spring e un `WebContext` costruito da `JakartaServletWebApplication`, NON da Spring MVC. Non decora `fragments/core/layout` (i suoi advice leggono utenti, permessi e impostazioni) e non usa `@bean`: le variabili (`view`, `authorized`, `actionError`, `tailwindCompiled`, `refreshSeconds`) le passa il filtro. Usa i fragment senza dipendenze dal model (`card :: panel`, `alert`, `button`, `form-actions`). La ricarica è un `<meta http-equiv="refresh">`, ferma quando c'è un errore. Il tema scelto in `/settings` qui non c'è (vale quello di partenza). In modalità CDN il bottone primario non ha lo stile di base del layer del layout: è un limite accettato (in produzione si usa il CSS compilato).
- **Stati** (`MaintenanceState`): `OFF`, `RUNNING`, `FAILED` (retry e abort ammessi secondo la vista), `RESTARTING`. `retry` riporta a `RUNNING` e chiama `MaintenanceActions#retry`; `abort` chiama `MaintenanceActions#abort` e poi `exit`. Il biglietto vale solo per la manutenzione in corso.
- **Riavvio** (`SpringApplicationExit`): thread non demone `hexa-restart`, attesa di 2 secondi (la risposta in corso deve arrivare), `SpringApplication.exit` (hook di chiusura, pool, Tomcat che salva le sessioni) e `System.exit(3)`. Un refresh del contesto nello stesso processo non è affidabile con Tomcat incorporato, Flyway e il metamodello JPA.
- **Sessioni**: le sessioni di Tomcat sopravvivono al riavvio (`HX_SESSIONS_DIR`) con identità e sblocchi del PIN del database di prima. `IMaintenance#invalidateSessionsCreatedBefore` fissa un limite e il cancello invalida alla prima richiesta ogni sessione creata prima. Il limite lo imposta il ripristino a ogni avvio, leggendolo da `session-cutoff` nella cartella di lavoro del backup.
- **Test**: `MaintenanceServiceTest` e `MaintenanceGateTest` (hexa-core, senza Spring), `JobServiceTest`, `TaskServiceTest`, `ChatTurnRegistryTest`; con il contesto vero `BackupFromUiTest` (la pagina resa dal filtro, i dettagli solo col gettone, «Annulla») e `BackupResumeAtStartupTest` (manutenzione dalla prima richiesta dopo un ripristino interrotto, job fermi).
- **Non verificato dal vero**: la ricarica della pagina nel browser, il comportamento con Tomcat reale (i test usano MockMvc), l'uscita e la ripartenza con una restart policy, il cancello dietro un reverse proxy.
