# CLAUDE.md

Guida di Resurrection, costruita su `hexa-core` e `hexa-module-ai`: le convenzioni vengono dalle librerie hexa (le stesse del progetto da cui nasce questo template), qui solo cio' che serve per estendere l'app senza violarle. Le scelte sono vincoli deliberati per tenere il progetto snello: una violazione si corregge nel codice, non allentando una regola o un test. Java 21, Maven, nessun Maven Wrapper. Il package radice e' quello scelto alla generazione (`org.dual.resurrection`).

## Scopo

Una sola app, un solo dominio: non aggiungere feature (demo, integrazioni, pattern) che non servano a quello scopo. La slice `example/` e' solo un modello da copiare e poi cancellare (con la sua migrazione, la pagina, la voce di menu, le chiavi di bundle, la pagina del manuale e i test). Oltre alla struttura esagonale mostra, funzionanti e testati, i punti in cui un'app si innesta in hexa-core: binario nello storage (`IImageStorageService` + `ExampleBlobReferences`/`IBlobReferences`, rete `BackupBlobColumnsTest`), eventi di sistema (`ExampleEventSource`, `ExampleEventLinks`, `ISystemEvents#record`), servizio esterno (`ExampleRemoteClient`, `ExampleRemoteException`, `ExampleRemoteClientTest`), tipo di segreto (`ExampleSecretTypes`), permessi (`ExamplePermissions`), manuale utente (`manual/it/01-uso/01-esempio.md`). Le versioni di hexa si cambiano da `hexa.version` (`hexa-bom` in `dependencyManagement`). Prima di alzarla leggi `docs/guida/aggiornamenti.md`, che indica i passi richiesti a un host per ogni versione.

## Cosa e' di chi

- **hexa-core** (jar): layout e UI kit Thymeleaf, eventi di sistema (`ISystemEvents`, campanella, toast), segreti con tipo (`/crud/secrets`), storage dei binari, backup (`export`/`import`), push SSE, manuale online (`/manual`), autorizzazione, job e task, proxy HTTP (`/crud/proxies`). Config: `classpath:core.yml` (importato da `application.yml`).
- **hexa-module-ai** (jar, sopra core): chat (`/deep-chat`), ricerca semantica (`/search`), chiamate LLM e visione. Config: `classpath:ai.yml` (UN provider per istanza, `HX_LLM_PROVIDER`: `openai-compatible` di default, endpoint OpenAI, oppure `anthropic`; variabili `HX_LLM_*`, chiavi e modelli per ruolo anche da `/settings/llm`) e `prompts.properties` (i testi dei prompt sono VOSTRI). Errori LLM = `LlmException` (`AiEventSource.LLM`). Vedi la sezione AI sotto.
- **hexa-module-tavily** (jar, sopra core e ai): il fornitore della ricerca web dell'assistente (`IWebSearchProvider`) sull'API di Tavily, a crediti per richiesta; chiave `HX_TAVILY_API_KEY`. Senza questo modulo (o un altro fornitore) il tool `searchWeb` non si offre al modello e `IWebSearch#search` risponde «non disponibile». Vedi `docs/guida/tavily.md`.
- **hexa-module-pwa** (jar, sopra core): app installabile (`/manifest.webmanifest`, `/sw.js`, shell `/offline`) e gesto «tira giu' per aggiornare» (evento htmx `refresh-list` su `<body>`, solo nelle pagine con `data-pull-refresh`). Le vostre icone: file con gli stessi nomi in `src/main/resources/static/pwa/icons/`; i colori della barra del browser non si configurano (seguono la tavolozza di `hexa-module-theme`, o il brief senza), `app.pwa.enabled=false` la spegne. Il service worker mette in cache SOLO `/offline`, gli asset statici e gli script dei CDN: **mai** HTML dinamico, non-GET, `/events`, `/images/**`; non estenderlo. Serve HTTPS. Vedi `docs/guida/pwa-dbconsole.md`.
- **hexa-module-oauth2** (jar, sopra core): accesso con OAuth2/OIDC e utenti registrati (`/crud/users`) come unica lista di chi entra; il primo amministratore nasce da `HX_OAUTH2_ADMIN_EMAIL`. Configurazione: variabili `HX_OAUTH2_*` e sezione «Accesso OAuth2» di `/settings`. Spento = invisibile; acceso fallisce CHIUSO (recupero: `HX_OAUTH2_RESET=true` all'avvio, da togliere dopo). Prima OAuth2, poi, se attivo, il PIN. Spring Security c'e' SOLO con questa libreria e la sua catena di filtri e' sua: non aggiungerne un'altra. Vedi `docs/guida/oauth2.md`.
- **hexa-module-theme** (jar, sopra core): colori e forma (angoli, densita') da `/settings` → «Tema e colori» (permesso `settings:theme`), senza ricompilare: tavolozze pronte o `custom` con contrasto AA verificato. Funziona perche' `tailwind.config.js` usa `hexaTokens`/`hexaScale`: un token nuovo e' una riga di `hexaTokens`, mai `{ DEFAULT, dark }` a mano. Nessuna variabile d'ambiente. Vedi `docs/guida/theme.md`.
- **Questa app**: tutto sotto `org.dual.resurrection`. Le librerie NON conoscono l'app: si dipende da loro solo attraverso `port.in`, `domain` e il kernel (vedi Architettura).
- Punti di estensione obbligatori del layout: `templates/fragments/app/nav.html :: links(inline)` (voci della navigazione) e `templates/fragments/app/status-extras.html :: container` (a destra della barra di stato). `app.layout.nav` in `application.yml`: `sidebar` (colonna laterale da lg, default dalla 0.9.0; Resurrection usa il default) oppure `top`; «Gestione» e' la pagina `/manage` (voce `header :: navManageLink`), le voci usano `header :: navItem` con icona Lucide. `app.brand` e `app.title` sono richieste dal layout del core. Il logo al posto del testo `app.brand`: `src/main/resources/static/brand/logo.svg|png` (e, facoltativo, `logo-dark.svg|png` per il tema scuro): vedi `docs/guida/estensioni-e-configurazione.md`.
- Una chiave di un file IMPORTATO (`core.yml`, `ai.yml`) vince su `application.yml`: si cambia da env/`.env`, da un profilo o da `-D`, non sovrascrivendola qui. Il `.env` sta nella radice ed e' l'ULTIMO import: sovrascrive anche i letterali di core.yml. La porta e' `SERVER_PORT` (7070 di default).

## Architettura (esagoni)

Un sottosistema per feature: `<package>/<feature>/{domain,application,port/in,port/out,adapter/in/web,adapter/out/persistence}`. Fuori dalle feature solo `Application` e `shared` (trasversale: non dipende dalle feature).

- **Naming**: interfacce SEMPRE con prefisso `I` (porte comprese), implementazioni senza, col ruolo/backend (`IExamples` -> `ExampleService`, `IExampleStore` -> `JpaExampleStore`). Repository Spring Data package-private in `adapter.out.persistence`.
- **Regole** (`ArchitectureTest` usa `HexaArchitectureRules` di `hexa-test-support`, le stesse del framework): `domain` = JDK + `jakarta.persistence` + Hibernate types + kernel; `application` usa solo `port`, niente adapter, `org.springframework.web|http|data|jdbc`, servlet, `java.sql`, I/O su file o immagini (stanno dietro una porta); `port` dipende solo da domain/port/kernel; `adapter.in` e `adapter.out` non si conoscono; un controller parla solo con porte `in`. Fra feature e verso le librerie hexa si dipende SOLO da `port.in` e `domain` (kernel e `core.web` esclusi); nessun ciclo. Con una seconda feature la regola e' gia' attiva: non serve aggiungerla.
- **Punti di estensione delle librerie** (l'host li implementa, il SERVIZIO li inietta come `Optional<...>`): `IBlobReferences` (backup), `IEventLinkResolver`, `ISecretTypeCatalog`, `ISearchableSource`, `IChatToolkit`, `IChatToolPolicy`, `IChatTurnContributor`, `IChatPageContributor`, `IChatOutcomeResolver`, `ICreditSource`. L'elenco e' chiuso: non implementare altre porte `out` delle librerie.
- **Nei commenti** citare classi di altri strati con `{@code Nome}`, mai `{@link}`.
- **Nuova feature**: disegnare PRIMA le porte (tipi di dominio, mai web/HTTP/Spring Data/Spring AI), poi gli adapter; se serve un dato di un'altra feature senza che ti conosca, una SPI nella tua `port.in`. Le colonne di collegamento fra feature sono `Long`, mai `@ManyToOne` verso un'altra feature; la FK c'e' solo nella direzione delle dipendenze.

## Grafici

Un grafico e' un `ChartSpec` (`insight/adapter/in/web`: dati e token, mai colori o HTML) che il server emette come JSON; il disegno e' di Chart.js dietro il Web Component `<hexa-chart>` (`static/chart/hexa-chart.js`, libreria `static/chart/chart.umd.js` 4.6.2, MIT, vendorizzata: la PWA la tiene in cache e non c'e' CDN). Nei template: `fragments/app/chart :: chart(id, spec, desc, list)`. I colori si leggono dagli span `data-tone` del fragment (classi dei token), quindi seguono tavolozza e tema; nel JS non c'e' nessun colore. Un valore `null` e' un buco («non registrato» non e' zero); i testi dei tooltip arrivano gia' tradotti (`tips`). Le tre forme sono `BarChart`, `TrendChart`, `OverlayChart` (costruttori di spec): un grafico nuovo e' un altro costruttore, non una nuova geometria. Il comportamento nel browser non e' coperto da test (si prova a mano); i test verificano spec, JSON (nessun `</script>` possibile) e rendering.

## Autorizzazione e job

- **Nega per default**: un controller senza una delle tre annotazioni `@RequiresPermission(permission = "...")`, `@AnyUser`, `@PublicAccess` e' solo per gli amministratori. Permessi nuovi = bean `IPermissionCatalog` con etichette `authz.permission.<id>` e `authz.area.<area>` in entrambe le lingue; nei template `${@access.can('x')}` nasconde le voci, il controllo vero e' sempre quello del server. Utente corrente: `ICurrentUser`, `IAccess`; dati di una persona: colonna `owner_key` e `IDataScope` (la riga di un altro e' un 404). Lavoro in background in nome di un utente: `IUserScope#runAs`. Vedi `docs/guida/authz.md`.
- **Lavoro periodico o a evento = un bean `IJob`**; `@Scheduled` e `@EnableScheduling` sono vietati (li blocca `ArchitectureTest`). Lavori avviati da una persona (coda, avanzamento, stop) = `ITask`. Eventi verso canali esterni (chat, email, code) = un bean `INotifierType` e `IAppEvents` per gli eventi applicativi. Vedi `docs/guida/jobs-e-task.md` e `docs/guida/notifier-mail-telegram.md`.

## Filosofia e cosa NON introdurre

Hypermedia-first, non SPA: server -> HTML. Spring MVC + Thymeleaf; aggiornamenti parziali htmx; micro-interattivita' Alpine; un componente complesso e stateful = Web Component isolato. Zero build frontend (htmx, Alpine, Tailwind da CDN nel layout del core).

- **No** WebFlux come modello del server (resta `spring-boot-starter-webmvc`; solo tipi Reactor dove lo impone una libreria), **no** React/Vue/Angular, **no** build Tailwind obbligatorio (opt-in: `mvn -Ptailwind clean package`), **no** CSS in `static/`. Classi Tailwind sempre stringhe LETTERALI (la CLI le scansiona).
- Le immagini/binari stanno in `./data/images`, il DB di sviluppo in `./data/postgres` (fuori da git).

## Pattern Thymeleaf e controller

- **Pagine**: `layout:decorate="~{fragments/core/layout}"` sul proprio `<html>` (senza `lang` letterale), contenuto in `<div layout:fragment="content">` (NON un `<main>`). `<title>` sostituisce quello del layout. Pagine in `templates/app/`.
- **Due subtree di fragment, `app -> core`**: `fragments/core` (delle librerie) e `fragments/app` (i vostri, di dominio). I vostri fragment possono comporre quelli del core; mai il contrario. Se scrivete un fragment generico riusabile, i testi e gli URL arrivano gia' risolti come parametri.
- **Stessa URL, due risposte** distinte da `HX-Request` (fragment/pagina intera). Un fragment con parametri restituito come vista diretta richiede parametri **nominati** (`frag(items=${items})`); la forma posizionale vale solo in `th:replace`. In un parametro di fragment NON si usano `@bean`, `new`, `T(...)` ne' mappe SpEL: calcolarli con `th:with`.
- **Breadcrumbs** su OGNI pagina tranne la Home: `fragments/core/breadcrumbs :: trail(group, parentPath, parentText, current)` nello slot `breadcrumbs`, parametri nominati e tutti passati (inutilizzati `null`), `parentPath` grezzo. Le pagine di sistema del core (Segreti, Eventi) usano il gruppo "Gestione" (`header.menu.manage`): tenere `navSystemCore` dentro `navManage` di `nav.html` (la pagina `/manage` lo mostra nel riquadro «Applicazione»).
- **Componenti del kit**: mai `<button>`, `<select>` nude, campi di testo senza `clear-field`, dialog, schede o interruttori scritti a mano, ne' `confirm()` nativo: elenco e parametri in `docs/design/claude-ui.md` (importato sotto) e `docs/guida/catalogo-fragment.md`. Azioni di form e dialog (Salva, Annulla...) SEMPRE a destra con `fragments/core/form-actions :: row(body)`; un cambio da codice di una `<select>` si annuncia con `select.dispatchEvent(new Event('pines-select:sync'))`.
- **URL**: ogni attributo con un URL (`href`, `src`, `action`, `hx-*`) passa SEMPRE da `@{...}` (reverse proxy su subpath): `th:hx-post="@{/x}"`; fuori da htmx `th:attr` con `@{...}` in `|...|`. Lato Java `request.getContextPath() + "/x"`; `redirect:` no.
- **Alpine**: i binding non passano da `th:attr`/`#{...}`: il valore dinamico in un `data-*` e `$el.dataset`.
- **Toast**: header `HX-Trigger` via `HtmxEvents#addToastHeader`/`addHxTrigger`. Nessun bottone "Riprova" sul toast (rieseguire una POST non idempotente duplicherebbe l'effetto, e se costa, la spesa). L'overlay "operazione in corso" blocca la UI durante i non-GET htmx (`data-busy`, `data-busy-text`, `data-busy-delay`).

## i18n

Ogni testo utente-visibile da `MessageSource` + `#{...}`; lingua scelta dall'utente (selettore accanto al tema) o da `Accept-Language`, default italiano; un bundle in un'altra lingua va aggiunto anche a `app.i18n.locales`. Tre bundle con chiavi **DISGIUNTE**: `messages-core*` (hexa-core), `messages-ai*` (hexa-module-ai) e `messages*` (vostro, italiano + `_en`). Una chiave nuova va nel bundle del lato del codice che la usa, in ENTRAMBE le lingue; non ridefinire mai una chiave delle librerie (per cambiarne il testo, una chiave vostra). Chiavi `<pagina-o-componente>.<categoria>.<elemento>`. **Apostrofi** raddoppiati (`''`) nei messaggi con argomenti; argomenti numerici `{0,number,#}`. Lato Java: errori all'utente con `core.kernel.i18n.Messages`, risolti al call site prima dell'eccezione. I test verificano che it/en abbiano le stesse chiavi e che i bundle siano disgiunti.

## Errori, eventi di sistema, servizi remoti

- Ogni chiamata a un servizio remoto e ogni errore interno passa da `ISystemEvents#record(operation, throwable[, subject])`: MAI un `catch` che ingoia o solo logga. `record` non lancia e consegna il toast alla prima occorrenza di una serie (5 min). Avvisi: `warn(source, operation, subject, message)` (messaggio gia' tradotto). Registra chi gestisce/ingoia l'eccezione (servizi in background, watcher); se risale a un controller, il controller.
- **`core.kernel.remote`**: `RemoteServiceException` (radice delle eccezioni dei servizi) porta `source()` e `kind()`: `TRANSIENT`, `PERMANENT`, `CONFIGURATION`, `REJECTED` (atteso, non si registra). Il resolver risponde 502 / 422 (toast, niente evento) / 500. `RemoteCaller#call` ritenta solo i `TRANSIENT`; **`RetryPolicy.NONE` ESPLICITA per le operazioni NON idempotenti o a pagamento**. `RestClientTranslator` = unica regola stato HTTP -> `Kind`.
- **Nuovo servizio remoto**: una vostra `EventSource` (enum) con `events.source.<X>` nel bundle in entrambe le lingue; `FooException extends RemoteServiceException`; client `extends RestRemoteClient` che implementa la `port.out`, ogni chiamata in `remote.call(...)`. Un nuovo client HTTP usa il `RestClient.Builder` iniettato, mai `RestClient.create()`, `RestTemplate` o uno stack proprio: la proxy viene dal seam di `core.proxy` (pagina `/crud/proxies`, vedi `docs/guida/proxy.md`).
- **Nessuno stato indefinito**: un'operazione asincrona non lascia stati parziali (errore -> stato terminale + risorse ripulite); recovery all'avvio per cio' che e' rimasto a meta'.

## Blocco con PIN e estensioni del layout (hexa-core)

Il blocco con PIN (`core.lock`) e' gia' in ogni app: opt-in da `/security`, senza PIN non cambia nulla. Il cancello e' lato server (`LockInterceptor` su `/**`): a sessione bloccata passano solo `/unlock`, `/lock/now`, `/js/`, `/css/`, i path di `ILockExemptPaths` (librerie) e `app.lock.exempt-paths` (vostri); il resto, `/events` e `/images/**` compresi, e' redirect a `/unlock` o 401. Il PIN e' PER UTENTE (l'app a utente singolo e' l'utente `local`); lo stato e' nella sessione, aggiornato solo da input VERI (`POST /lock/touch`: il polling non deve contare). Recupero: `app.lock.reset=true` all'avvio (da togliere dopo). Una libreria opzionale con UI si innesta nel layout con `ILayoutContributor` (`head`, `bodyEnd`, `manageMenu`), mai con template omonimi in due jar; i suoi fragment non hanno parametri. Vedi `docs/guida/lock-pin.md`.

## Segreti

CRUD in `/crud/secrets` (UN'entita' `Secret` con un `type`: il core ha `API_TOKEN`, `PASSWORD`, `GENERIC`; l'app e i moduli ne aggiungono con un `ISecretTypeCatalog`, etichette `secrets.type.<NOME>`). Dopo il salvataggio solo gli ultimi 4 caratteri; mai il segreto in log, eventi, toast o Model; il plaintext solo con `ISecrets.resolve` nel servizio che lo usa. Cifratura con la STESSA chiave dei binari WebDAV (`app.secrets.encryption-key`, base64 di 32 byte: `openssl rand -base64 32`); persa = segreti e binari WebDAV irrecuperabili; senza chiave salvare e' `CONFIGURATION`.

## Storage dei binari

Tutto cio' che l'app serve come file passa da `IImageStorageService` (nessun accesso diretto a filesystem/WebDAV, nessun resource handler statico: `/images/**` e' del core). Backend `storage.type=local|webdav`; lancia SOLO `StorageException`; espone `UploadedFile`, non `MultipartFile`. Ogni binario nuovo = `StorageNames#newFilename` (nome opaco, mai derivato da id/URL/nome originale, nessuna dedup). Con WebDAV i contenuti sono SEMPRE cifrati.

## Persistenza e migrazioni (Flyway)

- Ogni modifica alla persistenza = **nuova migrazione SQL PostgreSQL** in `src/main/resources/db/migration/app/`, nome `V<AAAA>_<MM>_<GG>_<HHMM>__<descrizione>.sql`; mai modificare un file gia' eseguito (il checksum fa fallire l'avvio). Nessuna `spring.flyway.locations`: hexa porta il tuo Flyway su `db/migration/app` e migra prima le sue librerie, che hanno versioni e cronologia proprie (`hx_flyway_*`): la data della tua migrazione deve solo seguire le tue.
- **Ordine**: le migrazioni dell'app devono essere PIU' RECENTI delle baseline delle librerie (core `V2026_10_01_1200`, ai `1210`) e `outOfOrder` e' falso: dopo un aggiornamento di hexa con nuove migrazioni, controllare che le loro versioni non precedano quelle gia' applicate.
- **Prefisso delle tabelle**: le librerie usano `hx_`, `hx_ai_`, `hx_oauth2_`, `hx_mail_`; l'app sceglie un prefisso breve e proprio (non `hx_`) anche per vincoli, indici e sequenze (es. `ex_item`, `pk_ex_item`). Nessuna FK dalle librerie all'app.
- **Dialetto**: identificatori minuscoli non quotati; testo lungo `text` + `@JdbcTypeCode(SqlTypes.LONGVARCHAR)` (MAI `@Lob`); `timestamptz`, `bytea`; enum Java = `varchar` senza ENUM/CHECK; `ddl-auto: validate`. In sviluppo: `docker compose down && rm -rf data/postgres`.

## Backup e restore

`java -jar app.jar export <file> [--no-encrypt]` / `import <file> [--replace]` (esito 0/1/2): profilo `backup`, senza web ne' lavori in background. Esporta TUTTE le tabelle (tranne le cronologie delle migrazioni: `flyway_schema_history` e `hx_flyway_*`) e i binari REFERENZIATI dal DB: **una colonna con il nome di un binario (`...filename...`) va dichiarata con un `IBlobReferences`**, altrimenti i binari restano fuori senza errori. Credenziali: solo `HX_DB_*` e, con WebDAV, `HX_STORAGE_WEBDAV_*`; senza chiave di cifratura l'export RIFIUTA (serve `--no-encrypt`). Un backup vecchio entra in un jar nuovo, non viceversa. Una feature con binari propri aggiunge un test di round-trip (esporta, importa in un DB vergine, confronta).

Lo stesso backup si fa anche dalla UI (Gestione → Backup, `/backup`, permessi `backup:export` e `backup:import`, mai di base): export sempre cifrato in `HX_BACKUP_DIR` (`./data/backup`), ripristino in **modalita' manutenzione** (`IMaintenance`) che finisce con un riavvio controllato (uscita con codice `3`: serve una restart policy nel deploy). In manutenzione job, task e turni della chat si fermano; un thread PROPRIO dell'host che scrive nel DB (oggi non ce ne sono: si usano `IJob`/`ITask`) implementerebbe `IMaintenanceParticipant`. Vedi `docs/guida/manutenzione.md`.

## Documentazione per lo sviluppatore (`docs/guida/`)

La guida per chi sviluppa su hexa (persone e agenti) e' UNA sola, `docs/guida/`: ogni pagina ha una sezione «Uso in un host» (per voi) e una «Interni» (invarianti di hexa, utili per capire i vincoli). E' documentazione di repository, NON e' nel classpath, non e' servita da `/manual` e l'assistente di chat non la legge. Il manuale dell'app (`manual/<lingua>/01-uso/`) e' solo per l'utente: mai pagine tecniche li'. Leggere la pagina pertinente PRIMA di toccare l'area (partire da `README.md` della guida, che ha l'indice e il percorso di lettura) e aggiornarla insieme al codice quando cambia una convenzione o una porta: nessun test blocca il testo vecchio.

- Struttura e base: `architettura`, `estensioni-e-configurazione`, `storage-segreti-backup` (persistenza, migrazioni, segreti, backup, manuale), `convenzioni-web` (Thymeleaf, htmx, errori remoti, push), `catalogo-fragment` (TUTTI i fragment di `fragments/core`).
- Capability del core: `lock-pin`, `authz`, `galleria`, `jobs-e-task`, `manutenzione` (backup da `/backup`, riavvio controllato), `notifier-mail-telegram`, `proxy`, `truststore`.
- Moduli opzionali: `ai`, `pwa-dbconsole`, `oauth2`, `apitoken`, `notifier-mail-telegram` (mail, Telegram, OpenSearch).
- Lavoro quotidiano: `testare`, `ricette` (liste di controllo), `architettura` (SPI e moduli `hexa-*`), `riferimento` (variabili, comandi del jar, recupero).

## Manuale online

Markdown in `src/main/resources/manual/<lingua>/<NN-capitolo>/<NN-pagina>.md`, servito da `/manual` (voce di menu a carico dell'app) e consultato dal bot (`ManualTool`): e' il manuale dell'UTENTE, cartella `01-uso`, e basta (la documentazione tecnica sta in `docs/guida/`). Slug = nome file senza prefisso, unico fra librerie e host; niente chiavi `manual.group.*` (le parti sono nel bundle del core) e niente numeri di capitolo scritti a mano; **mai copiare** le pagine delle librerie (`proxy`, `certificati-fidati`, `editor-di-testo`, `assistente-strumenti`): una copia con lo stesso slug le sostituisce e invecchia. Un modulo proprio con pagine di manuale registra un `IManualContributor`; titolo = primo `# `, un solo `#` per pagina; link fra pagine col nome VERO del file (`../01-uso/03-x.md#ancora`), verso l'app un path radice. Quando cambia cio' che l'utente vede o fa si aggiorna il manuale: nessun test blocca il testo vecchio, solo i link morti.


## AI: chat, ricerca, prompt (hexa-module-ai)

- **Chat** (`/deep-chat`): cronologia lato SERVER, il client manda solo l'ultimo messaggio. SPI verso l'host (la chat non conosce il dominio): `IChatToolkit`, `IChatToolPolicy`, `IChatTurnContributor`, `IChatPageContributor`, `IChatOutcomeResolver`, `IChatPartType`. La pagina la riempie UN template dell'host (`app.chat.host-fragment`); le impostazioni dell'host sono campi marcati `data-chat-settings`, non un hook JavaScript. Un tipo di parte nuovo = un bean `IChatPartType` + un fragment senza parametri. Il turno e' staccato dalla richiesta e risponde in nome dell'utente; streaming, allegati (`chat:attach`) e suggerimenti sono opt-in (`app.chat.*`). Vedi `docs/guida/ai.md`. Traccia di esecuzione per risposta (`app.chat.trace.enabled`, permesso `chat:trace` non di base): memoria, recuperi dalla conoscenza, strumenti, modello; un `IChatRetrievalContributor` dell'host la riempie con `notes(..., ChatTraceCollector)`; vedi `docs/guida/ai.md`.
- **Tool e prompt**: ogni tool implementa `promptSection`; le sezioni stanno in `prompts.properties` (`deep-chat.section.<nome>`) e il prompt complessivo ha un tetto (10.000 caratteri): sezioni brevi, e testarlo. I RITORNI dei tool sono in INGLESE, dicono di non riprovare e di avvisare l'utente; i tool catturano da soli i guasti (`record`). Un tool che muta e' IDEMPOTENTE (mai toggle); uno a pagamento ha un tetto per turno; i `propose*` NON eseguono, depositano un'azione resa come bottone.
- **Utente nei tool**: un tool gira come l'utente del turno solo sul thread da cui e' chiamato (hexa avvolge ogni tool in `UserBoundToolCallback`), quindi `ICurrentUser#get()`, `IAccess` e `IDataScope` dentro un `@Tool` valgono per chi ha scritto. Dentro un tool MAI avviare altri thread (`@Async`, `CompletableFuture`, `parallelStream`, executor) che leggano utente o permessi: li' l'utente e' `SYSTEM`, cioe' un amministratore, e ogni controllo passerebbe in silenzio. Si cattura l'utente nel tool, i controlli si fanno li', il lavoro staccato usa `IUserScope#runAs`.
- **Link in chat**: elenco CHIUSO di path (`app.chat.link-paths`, `app.chat.entity-link-paths`); una nuova pagina citabile va li' e in una sezione di prompt (`app.chat.prompt-sections.leading`).
- **Ricerca** (`/search`, stesso Postgres/pgvector): UN documento per entita' indicizzata via `ISearchableSource` (metadata con chiavi riservate `contentHash`, `embeddingModel`, `indexedAt`; niente null). Slot dell'host in `app.search.host-fragment`. Embedding remoti (OpenAI-compatibili, `app.ai.embedding.model`, stessa chiave della chat). Vedi `docs/guida/ai.md`.
- **Provider**: chat, strumenti, streaming e visione parlano col provider scelto; i job in background usano `ILlmCompletion` (risposta strutturata, tetti e consumi). Il modello lo sceglie il RUOLO (`LlmRole`, ID in `/settings/llm`), mai un ID nel codice. Con `anthropic` la chat non invia `temperature`/`top_p` e manda sempre `thinking: between_tools`: dettagli e punti non verificati in `docs/guida/ai.md` (sezioni «Chat e visione sul provider scelto» e `ILlmCompletion`).
- **Visione**: `IImageDescriber` esiste solo se in `prompts.properties` c'e' `imageAnalysis.guide`; `ILlmOneShot` (completamento one-shot, anche con una o più immagini: `completeWithImages`, al massimo 5) c'e' sempre: i casi d'uso dell'host si costruiscono sopra di essa. Un rifiuto del modello e' un esito atteso (nessun toast), un guasto no (`record`).
- **Test**: `app.search.enabled=false` e `spring.ai.model.embedding: none` (gia' in `application-test.yml`). Mai chiamate vere al provider LLM o al fornitore della ricerca web (Tavily). `HX_TAVILY_API_KEY` (ricerca web, con `hexa-module-tavily`) e' facoltativa; `HX_LLM_API_TOKEN` per chat e visione, `HX_LLM_*_MODEL` per i modelli.

## Design e UI

@docs/design/claude-ui.md

Il redesign mobile (PWA su smartphone) e' descritto da `docs/design/mobile/compiti-host.md` (decisioni valide per ogni host, token da aggiungere a `tailwind.config.js`, cosa fornisce l'host: voci della barra in basso, menu account). Cio' che il design descrive arriva con gli aggiornamenti di `hexa.version`: non reimplementare nell'host cio' che e' del core.

## Configurazione da ambiente: tutti e soli i parametri generali

Politica vincolante (criterio completo in `docs/guida/riferimento.md`, sezione «Politica»). **Tutti**: ogni parametro di deploy dell'app (porta, cartelle dei dati, indirizzi e credenziali di servizi esterni, interruttori di modulo o di integrazione, flag di recupero) si legge da una variabile d'ambiente con placeholder esplicito in `application.yml` (`chiave: ${NOME:default}`; il `.env` e' un file `.properties`, quindi un letterale non si cambierebbe e `NOME_CON_TRATTINI` non si associa da solo a `nome.con.trattini`) e compare nel `.env.example`, anche commentata, con una riga sul suo scopo. **Soli**: soglie, tempi, percorsi, nomi di fragment e testi restano proprieta' `app.*` senza variabile; non aggiungere variabili «per comodita'». Le variabili dell'host non hanno il prefisso `HX_` (e' delle librerie hexa, che le documentano in `docs/guida/riferimento.md`). Un segreto non ha mai un valore nel `.env.example`. `ConfigPolicyTest` verifica che `application.yml` e `.env.example` dicano le stesse variabili: una variabile nuova si aggiunge a entrambi.

## Test

- `mvn test` richiede Docker: `hexa-test-support` avvia UN container PostgreSQL+pgvector usa-e-getta e Flyway applica lo schema reale; non tocca mai il DB di sviluppo. Surefire fissa il profilo `test`, `storage.type=local`, la migrazione spenta e una chiave di test.
- I test condividono il DB: i `@SpringBootTest` che scrivono sono `@Transactional` o ripuliscono a mano.
- **Mai chiamate vere a servizi remoti nei test**: `@MockitoBean` sulle porte `out` verso l'esterno, `MockRestServiceServer` per i client; con uno stub gia' lanciante ri-stubbare con `doReturn(...).when(mock)`.
- Test di regole gia' presenti: `ArchitectureTest` (layering), `DesignConformanceTest` (regole di design sui template, `HexaTemplateRules`), bundle it/en con le stesse chiavi e disgiunti dalle librerie, rendering delle pagine. Una pagina nuova ha il suo test di rendering (pagina intera e fragment htmx).

## Nuova pagina o feature

Backend (porte, entity, migrazioni, permessi, servizi remoti, test): skill di progetto `hexa-feature`. Pagine e template: skill `hexa-ui` (in `.claude/skills/`). Prima di chiudere `mvn test` verde, `ArchitectureTest` e `DesignConformanceTest` compresi; se cambia cio' che l'utente vede o fa, manuale (`01-uso`); se cambia una convenzione o una porta, `docs/guida/`. Liste di controllo piu' estese: `docs/guida/ricette.md`.

## Comandi

```
cp .env.example .env && docker compose up -d      # DB di sviluppo (HX_DB_NAME/HX_DB_USERNAME/HX_DB_PASSWORD nel .env)
mvn spring-boot:run                               # sviluppo
mvn test                                          # test (Docker)
mvn test -Dtest=ArchitectureTest                  # solo architettura (senza Docker)
mvn -Ptailwind clean package                      # CSS compilato (opzionale)
java -jar target/*.jar export backup.dfb          # backup
```
