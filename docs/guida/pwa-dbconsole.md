# PWA e console database

Due moduli opzionali di servizio: `hexa-module-pwa` (app installabile) e `hexa-module-dbconsole` (console H2 sul database dell'app, spenta di default).

## Uso in un host

### App installabile (hexa-module-pwa)

Riguarda le app generate con `-DusePwa=true` (dipendenza `hexa-module-pwa`). Basta la dipendenza: nessun file da importare, nessun codice. L'app diventa installabile (computer e telefono) e, senza rete, mostra una pagina che lo spiega.

#### Che cosa aggiunge

- `/manifest.webmanifest`: nome e nome breve da `app.title` e `app.brand` del vostro bundle (quindi per lingua), `start_url` e `scope` sotto il context path, icone.
- `/sw.js`: il service worker, servito dalla radice dell'app (così il suo scope la copre tutta) e sempre `no-cache`.
- `/offline`: la pagina mostrata senza rete, col layout del core. Il testo sta nel bundle `messages-pwa` della libreria.
- Nel `<head>` di ogni pagina: il collegamento al manifest, `theme-color` (chiaro e scuro), l'icona e la registrazione del worker. Il layout del core non conosce la libreria: inserisce i fragment elencati nel model attribute `headFragments`, che `hexa-module-pwa` riempie.
- In fondo al `<body>` di ogni pagina: il gesto mobile «tira giù per aggiornare» (fragment `pwa-pull-refresh`, via `bodyEndFragments`).

#### Tira giù per aggiornare

È una funzione da telefono, quindi vive qui e non nel core. Il gesto emette l'evento htmx `refresh-list` su `<body>` ed è attivo solo nelle pagine che lo dichiarano. Per aggiungerlo a una vostra lista:

1. aggiungete `refresh-list from:body` all'`hx-trigger` dell'elemento che ricarica la lista (con i filtri correnti, dalla prima pagina);
2. mettete l'attributo `data-pull-refresh` su un elemento della pagina (es. il contenitore del contenuto).

Senza il marcatore il gesto è spento e il browser tiene il suo refresh nativo; il gesto non parte da dialog, campi di testo o elementi con `data-no-pull-refresh`. Il bottone «Aggiorna» (`button :: refresh`) è del core e emette lo stesso evento: funziona anche senza `hexa-module-pwa`, solo che manca il gesto. I testi dell'indicatore sono nel bundle `messages-pwa` (`pwa.refresh.pull`, `pwa.refresh.release`).

#### Che cosa tiene in cache il worker

Poco, di proposito: la pagina `/offline`, gli asset statici (`js/`, `css/`, `pwa/`) e gli script dei CDN usati dal layout (htmx, Alpine, Tailwind), con la strategia «rispondi dalla cache e intanto aggiorna». Non mette **mai** in cache l'HTML dinamico (la stessa URL risponde con la pagina intera o con un fragment, a seconda di `HX-Request`), le richieste non GET, gli eventi in tempo reale (`/events`) e i binari (`/images/**`). Il nome della cache dipende dalla build: ogni release invalida la precedente. Offline funziona davvero solo dopo una visita online, perché i CDN si copiano a runtime.

#### Personalizzare

- **Icone**: file con gli stessi nomi in `src/main/resources/static/pwa/icons/` (`icon-192.png`, `icon-512.png`, `icon-maskable-512.png`, `apple-touch-icon.png`, `icon.svg`); vincono su quelli della libreria.
- **Colori**: non si configurano. La barra del browser (`theme-color`, chiaro e scuro), la barra del titolo della PWA installata e lo sfondo di avvio sono il colore di sfondo (`canvas`) della tavolozza scelta in «Tema e colori» ([theme](./theme.md)); senza `hexa-module-theme`, o con la tavolozza «default», quello del brief di hexa (`#ffffff` e `#0d1117`). Cambia al caricamento successivo di una pagina; chi ha già installato l'app lo vede dopo averla reinstallata.
- **Modalità di visualizzazione**: `app.pwa.display` (default `standalone`), modificabile da `/settings` → «App installabile (PWA)», l'unico campo della sezione.
- **Spegnere**: `app.pwa.enabled=false` o `HX_PWA_ENABLED=false` (default acceso; la property prevale).

#### Con il blocco con PIN, requisiti, test

- Se l'utente attiva il [blocco con PIN](./lock-pin.md) il browser deve poter ancora leggere manifest, service worker, pagina offline e icone: `hexa-module-pwa` li dichiara al blocco con `ILockExemptPaths`, quindi restano raggiungibili anche a sessione bloccata. Tutto il resto, e quindi anche le pagine, passa dal PIN come sempre; un redirect a `/unlock` non finisce mai in cache.
- I service worker funzionano solo su HTTPS (`localhost` è esente). Dietro un reverse proxy su sottopercorso scope e `start_url` seguono il context path, come ogni altro URL dell'app.
- Il test `theAppIsInstallable` (in `PagesRenderingTests`) verifica head, manifest e intestazioni del worker. L'installazione vera e la prova offline si fanno nel browser: Chrome, DevTools, scheda Application, «Manifest» e «Service workers», poi Network → Offline e ricarica.

### Console database (hexa-module-dbconsole)

Riguarda le app generate con `-DuseDbconsole=true` (dipendenza `hexa-module-dbconsole`). Aggiunge la console H2, un'interfaccia web già pronta per navigare le tabelle del database PostgreSQL dell'app ed eseguire query, raggiungibile solo da chi ha il permesso `dbconsole:use`. Non c'è codice da scrivere né file da importare.

#### Le tre cose che contano

- **Spenta di default.** La console dà accesso a tutto il database: si accende per scelta esplicita con `HX_DBCONSOLE_ENABLED=true` (o `app.dbconsole.enabled=true`, che prevale). È una decisione di avvio: serve un riavvio.
- **Passa dai controlli dell'app.** Si apre da `/dbconsole/` (voce «Console database» del menu «Gestione», visibile solo a chi ha il permesso). La richiesta attraversa il [blocco con PIN](./lock-pin.md) e i permessi (vedi [authz](./authz.md)) e solo dopo arriva alla console. Con [hexa-module-oauth2](./oauth2.md) acceso vale anche il suo cancello.
- **Si entra solo nel database dell'app.** La console di H2 di per sé accetta qualunque URL JDBC; qui il login è accettato solo con il driver e l'URL del datasource dell'app. Tutto il resto riceve 403 e scrive un avviso nel registro eventi.

#### Come si usa

1. Impostate `HX_DBCONSOLE_ENABLED=true` e riavviate.
2. Assegnate il permesso «Usare la console del database» (`dbconsole:use`) ai ruoli che lo devono avere, da `/crud/roles`. Non è mai tra i permessi di base e l'amministratore lo ha già.
3. Aprite `/dbconsole/`. Nel form di login scegliete il driver `org.postgresql.Driver`, inserite l'URL JDBC dell'app (quello di `spring.datasource.url`) e le credenziali.

#### Le credenziali

Il login usa le credenziali che digitate nel form, non quelle dell'app. Create un **ruolo PostgreSQL di sola lettura** dedicato (`GRANT SELECT` sulle tabelle che servono) e usate quello: la console permette SQL libero e, con il ruolo dell'app, anche modifiche e cancellazioni. Anche in lettura il permesso dà accesso ai dati di tutti gli utenti, compresi quelli di `hx_user` e `hx_secret` (i segreti sono cifrati, ma restano dati sensibili): datelo solo ad amministratori fidati, anche con la multiutenza accesa.

#### Che cosa non si può fare, e come funziona

La console originale ha anche pagine di amministrazione, strumenti (backup, restore, recover, script su file) e impostazioni salvate. Qui sono chiuse (403), così come il login su un database diverso: non esiste modo di usarla per leggere o scrivere file del server.

La servlet di H2 è registrata su un percorso interno (`/_h2/*`) che risponde sempre 404 a una richiesta diretta. L'unica porta è il controller `/dbconsole/**` (con `@RequiresPermission`), che inoltra la richiesta (forward) alla servlet. Così PIN e permessi, che sono interceptor di Spring MVC, valgono anche per la console. La libreria non dichiara `ILockExemptPaths`: a sessione bloccata la console non è raggiungibile.

#### Testare

Un'app generata con `useDbconsole=true` include un test che verifica che, senza `HX_DBCONSOLE_ENABLED`, la console non esista (404 su `/dbconsole/` e su `/_h2/`). L'uso vero (frame, editor SQL) si prova nel browser. Dietro un reverse proxy a sottopercorso non è stato verificato.

## Interni (per chi modifica hexa)

### PWA (`hexa-module-pwa`)

Installabile con shell offline e gesto «tira giu' per aggiornare», **niente di piu'**.
- Il gesto (fragment `pwa-pull-refresh`, via `ILayoutContributor#bodyEnd`): il core non lo conosce; contratto = evento htmx `refresh-list` su `<body>` + marcatore `data-pull-refresh` (senza, il gesto e' spento e resta il refresh nativo). `button :: refresh` e' del core e funziona anche senza il modulo.
- Worker `pwa/sw.js`, servito da `PwaController` alla radice del context path (scope giusto senza `Service-Worker-Allowed`, sempre `no-cache`). Cache SOLO di `/offline`, statici e script CDN (stale-while-revalidate). **Mai** HTML dinamico (stessa URL = pagina o fragment per `HX-Request`), non-GET, `/events` (SSE) e `/images/**` (Range/ETag, binari cifrati). Nome della cache = ora e commit della build (`BuildInfo`): una release invalida la vecchia.
- Robustezza (iOS): `install` non dipende dalla shell (`/offline` salvata solo se 200 e non redirected, ritentata in `activate`; mai `cache.add`, che rifiuta su errori e redirect e farebbe fallire in silenzio l'installazione). Senza shell la navigazione ripiega su una pagina minima inline (`offlineFallback`). Una navigazione senza risposta entro `NAVIGATION_TIMEOUT_MS` (5 s) mostra la shell: su iOS la rete lenta non fallisce in fretta. Niente `AbortSignal` sulla richiesta di navigazione (ne cambierebbe il mode).
- Manifest: nomi da `app.title`/`app.brand`; colori ESADECIMALI (un manifest e un `<meta>` non leggono le variabili CSS) che non si configurano: `PwaService` li chiede alla porta `IBrowserColors` del core (`core.config.port.in`: la dipendenza Maven va dall'estensione al core) e, se nessuno risponde, usa `#ffffff`/`#0d1117` (il `canvas` del brief). Il manifest non ha un tema scuro: `theme_color` e `background_color` sono il valore chiaro; il `<meta>` ha entrambi (`media="(prefers-color-scheme: ...)"`). `app.pwa.enabled` e' decisione di avvio (`PwaEnabledCondition`, alias `HX_PWA_ENABLED`).
- Con il blocco con PIN la shell resta raggiungibile perche' il modulo implementa `ILockExemptPaths` (`/sw.js`, `/offline`, manifest, `/pwa/`).
- Non verificato dal vero: installazione in Chrome/Safari e prova offline nel browser.

### Console database (`hexa-module-dbconsole`)

Console H2 sul database dell'app. **Spenta di default** (`app.dbconsole.enabled` / `HX_DBCONSOLE_ENABLED`, decisione di avvio, `DbConsoleEnabledCondition`). Permesso `dbconsole:use`, mai di base.
- **Mai raggiungibile senza i controlli dell'app.** Servlet H2 su `/_h2/*` INTERNO: `InternalPathFilter` risponde 404 a ogni dispatch non FORWARD. Unica porta: `DbConsoleController` (`/dbconsole/**`, `@RequiresPermission`), cosi' passano PIN e `AuthzInterceptor` (interceptor MVC che una servlet registrata a parte salterebbe). I link di H2 sono relativi; `/dbconsole` senza slash e' un redirect del controller (H2 lo calcolerebbe sul path interno). Mai `ILockExemptPaths`.
- **Login solo sul database dell'app** (`ConsoleRequestPolicy`, dominio): `driver`/`url` diversi da `org.postgresql.Driver` e `spring.datasource.url` = 403 (un URL `jdbc:h2:` con `INIT`/`CREATE ALIAS` sarebbe esecuzione di codice); pagine `admin*`, `tools*`, `setting*`, `test.*` di H2 non raggiungibili; ogni rifiuto e' un avviso (`DbConsoleEventSource.DBCONSOLE`). `webAllowOthers=true` e' voluto: l'accesso e' gia' filtrato dall'app, senza H2 rifiuterebbe i client non loopback (reverse proxy).
- **Credenziali = quelle digitate nel form**: per limitare la console serve un RUOLO PostgreSQL di sola lettura. Il permesso da' accesso ai dati di tutti anche con multiutenza accesa.
- **Test**: la servlet non gira sotto MockMvc, quindi `DbConsoleHostTest` usa un server vero (`RANDOM_PORT`) in `com.example.dbconsolehost`. Non verificato dal vero: uso interattivo (frame, editor SQL), reverse proxy a sottopercorso. Archetype: `-DuseDbconsole=true`.
