# Architettura, regole dei moduli, estensioni, checklist

Come e' organizzato il codice (librerie e host), come si estende hexa e quali regole fa rispettare `ArchitectureTest` + `SourceImportsTest` (in `hexa-integration-tests`): una violazione si corregge nel codice, non allentando la regola.

## Uso in un host

### Esagoni

Ogni sottosistema, delle librerie e dell'app, e' un esagono con la stessa struttura:

```
<sottosistema>/ domain | application | port/in (I<Capability>) | port/out (I<Thing>Store|Gateway|...) | adapter/in/<tecnologia> | adapter/out/<tecnologia>
```

- `domain`: entity ed eventi; solo JDK, `jakarta.persistence` e il kernel.
- `application`: i servizi; parlano solo con le porte, mai con adapter, Spring web, Spring Data o IO di file.
- `port.in`: le capability offerte (`I<Capability>`, per esempio `IExamples`); `port.out`: cio' che serve al servizio (`I<Cosa>Store`, `I<Cosa>Gateway`).
- `adapter.in`: controller e simili, che parlano solo con porte `in`; `adapter.out`: persistenza, client remoti, storage.
- **Naming**: le interfacce hanno sempre il prefisso `I`, anche le porte; le implementazioni no e portano il ruolo o il backend: `IExampleStore` e' realizzata da `JpaExampleStore`. I repository Spring Data sono package-private in `adapter.out.persistence`.
- **Dipendenze fra sottosistemi**: solo da `port.in` e `domain`, senza cicli. Se un sottosistema ha bisogno di dati di un altro che non lo conosce, definisce una SPI nella propria `port.in` e l'altro la implementa. Le librerie non conoscono l'app: l'app dipende dalle librerie, mai il contrario.
- **Nei commenti** per citare classi di altri strati si usa `{@code Nome}`, mai `{@link}`: un link creerebbe una dipendenza che la regola vieta.

L'`ArchitectureTest` dell'app usa `HexaArchitectureRules` di `hexa-test-support`: le stesse regole delle librerie, valide per un package radice qualsiasi. Si lancia senza Docker con `mvn test -Dtest=ArchitectureTest`. Il `DesignConformanceTest` fa lo stesso per i template (`HexaTemplateRules`): colori del tema, componenti del kit, pulsanti a sola icona con titolo, briciole; `mvn test -Dtest=DesignConformanceTest`.

Esempi di porte `in` delle librerie: `ISystemEvents`, `IImageStorageService`, `IManual` (sorgenti in `hexa-core/src/main/java/com/trenolab/hexa/core/*/port/in/`).

### Estendere hexa

Due modi di aggiungere funzioni: nell'**host** (la vostra app, con le sue slice esagonali) oppure in un **modulo di estensione** `hexa-*`, un jar riusabile da piu' host come `hexa-module-pwa` o `hexa-module-oauth2`. Si parte sempre dall'host; si estrae un modulo solo quando la stessa funzione serve a piu' app.

- **Nell'host**: tutto cio' che e' dominio della vostra app. Si copia la slice `example/` e si implementano le SPI del core (tabella sotto).
- **Modulo di estensione**: una funzione generica con UI o dati propri (accesso, PWA, un provider). Dipende da `hexa-core` (e, se serve, da `hexa-module-ai` solo via `port.in` e `domain`), mai il contrario, e non conosce gli altri moduli.

#### I punti di innesto del core

Un'estensione ingaggia il core **implementando una porta**: il core raccoglie i bean (`List` o `ObjectProvider`, vuoti se nessuno) e non nomina mai chi li fornisce.

| Cosa si vuole | Porta da implementare | Dove |
|---|---|---|
| Un permesso | `IPermissionCatalog` | `core.authz.port.in` |
| Una sezione di Impostazioni | `IConfigModule` | `core.config.port.in` |
| Un elenco di amministrazione (lista paginata, form nel dialog, validazione) | `ICrudDefinition` (e `ICrudLifecycle` per gli hook) | `core.crud.port.in` |
| Piu' CRUD sulla stessa pagina (una sezione ciascuno, con un riquadro facoltativo sopra) | `ICrudPage` | `core.crud.port.in` |
| I dati della galleria `/gallery` | `IGallerySource` (e `IGalleryNotifier` per ricaricarla) | `core.gallery.port.in` |
| Un lavoro periodico o a evento (governato da `/jobs`) | `IJob` (e `IJobs` per avviarlo a un evento) | `core.jobs.port.in` |
| Meta nel head, script, voci del menu «Gestione», voci della barra in basso su mobile, avatar nella barra | `ILayoutContributor` | `core.web` |
| I colori che il browser legge fuori dalla pagina (barra di sistema, sfondo di avvio della PWA: esadecimali, non variabili CSS) | `IBrowserColors` (lo implementa `hexa-module-theme`, lo consuma `hexa-module-pwa`) | `core.config.port.in` |
| Percorsi che il blocco con PIN non chiude | `ILockExemptPaths` | `core.lock.port.in` |
| Tipi di segreto | `ISecretTypeCatalog` | `core.secrets.port.out` |
| Link «apri» dal registro eventi | `IEventLinkResolver` | `core.events.port.out` |
| Le sorgenti di evento (`EventSource`) da scegliere nel routing dei canali di notifica | `IEventSourceCatalog` | `core.events.port.in` |
| I binari che il backup deve portare | `IBlobReferences` | `core.backup.port.in` |
| Fermarsi mentre l'app e' in manutenzione (thread o lavoro in background propri che scrivono nel database; vedi [manutenzione](./manutenzione.md)) | `IMaintenanceParticipant` | `core.maintenance.port.in` |
| Un modo di accedere (chi e' l'utente della richiesta) | `IAuthenticationProvider` | `core.authz.port.in` |
| Dati ricercabili, strumenti e contesto della chat, crediti | `ISearchableSource`, `ISearchFilterContributor`, `IChatToolkit`, `IWebSearchProvider` (fornitore della ricerca web, es. hexa-module-tavily), `IChatTurnContributor`, `IChatBehaviorFeature`, `IChatSummaryListener`, `IChatPageContributor`, `IChatOutcomeResolver`, `IChatParticipants`, `IChatTurnPolicy`, `IChatToolPolicy`, `IChatRegenerateHints`, `IChatRetrievalContributor`, `IKnowledgeAccess`, `IKnowledgeScope`, `ICreditSource` | `hexa-module-ai` `port.in` |

Le pagine dell'host si aggiungono con un controller e un template che decora `fragments/core/layout`; la navigazione sta in `fragments/app/nav.html`, la barra in basso in `fragments/app/status-extras.html`.

#### Gli slot del layout (`ILayoutContributor`)

Un `ILayoutContributor` (`core.web`) inserisce fragment nel layout; i fragment non hanno parametri e i dati arrivano dal model con un `@ControllerAdvice` del contributor. Gli slot:

- `<head>`, fine `<body>` e toolbar dopo la campanella (es. l'avatar di `hexa-module-oauth2`).
- **Menu «Gestione»** (`manageMenu`): `NavEntry(path, messageKey, group, order)`, con `NavGroup` = `MONITORING|CONFIGURATION|ACCESS|TOOLS`; l'ordine e' per gruppo e posizione, mai ritoccando `@Order` del contributor (governa anche gli altri slot). Il costruttore a due argomenti mette la voce in fondo a `CONFIGURATION`. Le voci vanno filtrate con `IAccess`.
- **Barra in basso su mobile** (`bottomNav`): `BottomNavEntry(path, messageKey, icon[, menuFragment])`, al massimo 5; con `menuFragment` (es. `fragments/app/nav :: navCreate`, i soli `<a>` del menu a tendina desktop) la voce e' un bottone che apre un foglio con quelle voci invece di navigare (`path` serve solo per lo stato attivo); non compare con `app.layout.nav=sidebar`. Senza voci non esistono barra, menu account e margini dedicati. Per nascondere la SOLA barra su alcune pagine (es. una chat a tutta altezza) un contributor risponde `true` a `hideBottomNav(request)` (default `false`; basta uno solo fra i contributor; il path si legge da `request.getRequestURI()`): menu account, header e scrim restano, il layout espone `bottomNavVisible` accanto a `bottomNavEnabled`. Chi la nasconde deve avere TUTTE le voci della barra in `nav.html :: links`, perche' da li' passa la navigazione.
- **Centro dell'header** (`headerCenter(request)`): uno solo; vince il primo contributor per `@Order` che risponde non `null`, e la stringa vuota lo lascia vuoto. Serve a sostituire il default di una libreria (es. il riepilogo dei task) con uno proprio a precedenza maggiore.

Dettaglio di come il core li aggrega: [estensioni-e-configurazione](./estensioni-e-configurazione.md).

#### Struttura di un modulo

Un jar a parte con parent `hexa-parent`, la dipendenza `hexa-core` e un package radice proprio: `com.trenolab.hexa.<modulo>` per i moduli della famiglia, quello della vostra organizzazione per i moduli esterni. Dentro, un esagono per sottosistema: `domain`, `application`, `port/in` (`I<Capability>`), `port/out`, `adapter/in/<tecnologia>`, `adapter/out/<tecnologia>`. Le regole le impone `HexaArchitectureRules` di `hexa-test-support`: fra sottosistemi si dipende solo da `port.in` e `domain`, senza cicli, e un controller parla solo con porte `in`.

#### Autoconfigurazione di un modulo

Il modulo si registra da solo, cosi' l'host non scrive scansioni ne' `@EntityScan`:

1. Una classe `@AutoConfiguration(afterName = "com.trenolab.hexa.core.autoconfigure.HexaCoreAutoConfiguration")` con `@ComponentScan` dei propri sottosistemi (gli stessi filtri di `@SpringBootApplication`: `TypeExcludeFilter` e `AutoConfigurationExcludeFilter`).
2. Il suo nome completo in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.
3. Con entity JPA: `@Import` di una sottoclasse di `SubsystemPackagesRegistrar` che elenca i package; salta quelli gia' coperti dall'host.
4. I package nelle costanti vanno spezzati (`"com.trenolab.hexa" + ".modulo."`) perche' i test di architettura leggono i sorgenti e vedrebbero una dipendenza da ogni sottosistema.
5. Un modulo che si puo' spegnere usa una `Condition` come `PwaEnabledCondition` (property `app.<modulo>.enabled`, alias `HX_<MODULO>_ENABLED`).

#### Dati, messaggi, configurazione di un modulo

- **Migrazioni**: `db/migration/<modulo>/V<AAAA>_<MM>_<GG>_<HHMM>__<descrizione>.sql`, con timestamp piu' recente delle migrazioni gia' esistenti DELLA STESSA CARTELLA: ogni cartella e' una linea con versioni e cronologia proprie (`hx_flyway_<modulo>`), scoperta dal classpath senza registrarla. Nessuna FK verso il core o l'host, tranne nella direzione delle dipendenze.
- **Messaggi**: un bundle `messages-<modulo>(.en).properties` con chiavi disgiunte dagli altri, aggiunto al `MessageSource` da una piccola configurazione come `PwaMessagesConfig`. Ogni testo in entrambe le lingue.
- **Configurazione**: un modulo con valori che l'utente deve poter cambiare implementa `IConfigModule` e legge i valori a ogni uso da `IModuleSettings#values(id)`, mai in un campo (vedi [estensioni-e-configurazione](./estensioni-e-configurazione.md)). Le variabili d'ambiente di un modulo hanno il prefisso `HX_` e un placeholder esplicito.
- **Template**: mai due template con lo stesso path in due jar; i fragment contribuiti non hanno parametri, i dati arrivano dal model con un `@ControllerAdvice` del modulo.
- **Client HTTP**: il modulo usa il `RestClient.Builder` iniettato, mai uno stack proprio: e' il solo modo in cui la proxy configurata in `/crud/proxies` lo raggiunge (vedi [proxy](./proxy.md)). Il divieto e' in `ArchitectureTest` e `HexaArchitectureRules`.

#### Sicurezza del modulo

Ogni controller del modulo va annotato (`@RequiresPermission`, `@AnyUser` o `@PublicAccess`): senza annotazioni e' solo per gli amministratori. Dichiarate i permessi con `IPermissionCatalog` e le etichette `authz.permission.<id>` e `authz.area.<area>` nel vostro bundle (vedi [authz](./authz.md)). Le pagine pubbliche (manifest, service worker, accesso) vanno anche in `ILockExemptPaths` se il browser le chiede senza cookie.

#### Provarlo

I test di un modulo non usano `@SpringBootTest` sul package `com.trenolab.hexa`: si prova con un **host di prova fuori da quel package** (come `com.example.oauth2host`), che dimostra anche l'autoconfigurazione. Un contesto vero richiede il container di `hexa-test-support`. Per il flusso con un servizio esterno si usa un doppio in-process (come `FakeOidcProvider`), mai un servizio vero.

#### Pubblicarlo

Il modulo entra nel reactor e in `hexa-bom` con la stessa versione; l'archetype puo' offrire una proprieta' `use<Modulo>` per aggiungere la dipendenza. Aggiornate l'indice delle API (`docs/API.md`, lo verifica `ApiIndexTest`), `CLAUDE.md`, questa guida e `llms.txt`.

#### Strumenti di sola lettura

Un modulo o l'host che vuole far leggere al modello un proprio dato (con il permesso dell'utente) segue sempre lo stesso schema, che ricalca `hexa-module-ai`:

1. **Interruttore**: un `IConfigModule` con un campo `BOOL` per strumento, spento di partenza. Il valore si legge a ogni uso con `IModuleSettings#values(id)`, mai in un campo Java.
2. **Permesso condizionato**: un `IPermissionCatalog` che dichiara `area:azione` SOLO per gli strumenti accesi (il modello e' `AiToolPermissions`). Il catalogo legge l'interruttore da `IModuleSettings` e NON dipende dal controllo del tool: altrimenti il registro dei permessi e il controllo si cercherebbero a vicenda (ciclo di bean).
3. **Rilettura**: un listener di `ModuleConfigChangedEvent` per il proprio modulo che chiama `IPermissionRefresh#invalidate()` (come `AiToolPermissionRefresh`). Senza, il cambio resta invisibile fino al riavvio.
4. **Strumento**: un `IChatToolkit` in `adapter/in/ai` che, PRIMA di toccare la porta, controlla interruttore e `IAccess#can("area:azione")`, e in caso di rifiuto risponde con un testo senza leggere nulla. Il tool rispetta il contratto di `IChatToolkit` (si veda «Aggiungere uno strumento» in [ai](./ai.md)).
5. **Sola lettura**: il tool usa solo view e record delle porte `in` (mai entita', mai `port.out`: per esempio gli allegati della chat dei turni precedenti si leggono con `IChatAttachments`, non con `IChatAttachmentStore`); non espone segreti, hash, token o dettagli interni (uno stack, la causa), e riporta un guasto con `ISystemEvents#record` senza passarne il dettaglio al modello.

**Registro delle estensioni.** Un modulo che vuole comparire nel registro (lo strumento `extensions` dell'assistente) implementa `IExtensionInsight` del core: un bean con `id()`, `titleKey()` e `facts()` (etichette e valori gia' sanificati, mai segreti o dati di altre persone). Il bean esiste solo quando il modulo e' acceso (condizione di avvio), e la sua presenza e' la voce del registro. Non serve alcuna dipendenza da `hexa-module-ai`: la porta sta nel core.

Il permesso dichiarato ha un'etichetta nel bundle del modulo (`authz.permission.<area>\:<azione>`, con i due punti escaped nei `.properties`), in entrambe le lingue. Un test di integrazione conviene: accendere e spegnere l'interruttore con `IModuleSettings#save` e verificare che il permesso compaia e sparisca da `IRoleAdmin#permissions()`, come fa `SystemToolPermissionLifecycleTest` di hexa.

Indice delle porte pubbliche: `docs/API.md`.

## Interni (per chi modifica hexa)

### Regole degli esagoni

- **Dipendenze fra moduli**: solo `app -> librerie`; `core` non conosce nessun `hexa-module-*` ne' `app`; i moduli opzionali dipendono solo dal core e non si conoscono. Un modulo con UI ingaggia il core **implementando una porta del core**, che il core raccoglie come `ObjectProvider`/`List` (vuota senza estensioni): mai il core che nomina l'estensione, mai due template con lo stesso path in due jar.
- **Regole**:
  - `domain` = JDK + `jakarta.persistence` + Hibernate types + kernel.
  - `application` usa solo `port.in|out`, niente adapter, `org.springframework.web|http|ai|data|jdbc`, servlet, `java.sql`, IO file/immagini.
  - `port` dipende solo da domain/port/kernel.
  - `adapter.in` e `adapter.out` non si conoscono; un controller parla solo con porte `in`.
  - Le `port.in` di una libreria espongono view/record immutabili, non entita' JPA.
  - Spring AI solo in `adapter.in.ai`, `adapter.out.ai`, `adapter.out.vector`, `adapter.out.provider`.
  - Fra sottosistemi si dipende SOLO da `port.in` e `domain`; nessun ciclo.
  - `core.kernel`, `core.web`, `app.shared` non dipendono da sottosistemi.
  - **Nei commenti** classi di altri strati con `{@code Nome}`, mai `{@link}`.
- **Punti di estensione sul core**: elenco chiuso `ArchitectureTest.CORE_EXTENSION_POINTS` (`IEventLinkResolver`, `ISecretTypeCatalog`, piu' le SPI pubbliche di `HOST_SPIS`: una SPI nuova si aggiunge li' e in `docs/API.md`). Le inietta il SERVIZIO (`Optional<...>`).
- **Nuovo sottosistema**: disegnare PRIMA le porte (tipi di dominio o `core.kernel.Paged`, mai web/HTTP/Spring Data/Spring AI), poi gli adapter; se serve un dato di un altro sottosistema senza che ti conosca, una SPI nella tua `port.in`.

### Autoconfigurazione

`Hexa<Modulo>AutoConfiguration` (`META-INF/spring/...AutoConfiguration.imports`) scansiona i propri sottosistemi e li registra come package JPA: un host con qualunque package radice non scrive scan ne' `@EntityScan`. I package vi sono spezzati (`"com.trenolab.hexa" + ".core."`) per non farli leggere a `SourceImportsTest`. Flyway: nessuna location da scrivere, `HexaFlywayConfiguration` (kernel) porta l'host su `db/migration/app` e migra prima le linee delle librerie.

### Variabili d'ambiente e config

- **Variabili d'ambiente**: quelle dei moduli hexa-* hanno prefisso `HX_` (solo hexa-module-ai usa il secondo livello `AI`, es. `HX_AI_MEMORY_WINDOW`; un modulo opzionale usa il suo nome, es. `HX_MAIL_HOST`, `HX_TAVILY_API_KEY`) e si leggono con placeholder esplicito in `core.yml`/`ai.yml` (o, per i moduli senza yml da importare, con `@Value("${HX_...:default}")` nell'adapter); quelle dell'host senza prefisso. Eccezioni: `SERVER_PORT`, `SERVER_FORWARD_HEADERS_STRATEGY`. Elenco e comandi: [riferimento](./riferimento.md). Politica «tutti e soli»: ogni parametro di deploy ha la sua variabile con placeholder (mai un letterale in `core.yml`/`ai.yml`), soglie e tempi non ne hanno; `ConfigReferenceTest` verifica che codice e `riferimento.md` coincidano. Vale anche per gli host (`ConfigPolicyTest` dell'archetype).
- **Config**: `application.yml` (solo app) importa `core.yml`, `ai.yml`, `prompts.properties`; chiavi disgiunte. **Un file IMPORTATO vince sull'`application.yml` che lo importa** (solo `application-<profilo>.yml` vince); tra gli import vince l'ULTIMO, e `optional:file:.env[.properties]` e' in fondo. Un valore che l'host deve poter cambiare da `.env` va dichiarato come placeholder `${VAR:default}`. Bundle `messages-core(.en)` + `messages-ai(.en)` + `messages(.en)`.

### Filosofia e cosa NON introdurre

Hypermedia-first, non SPA: server -> HTML. Spring MVC + Thymeleaf; htmx per gli aggiornamenti parziali; Alpine per la micro-interattivita'; componenti complessi = Web Component isolato. Zero build frontend (htmx, Alpine, Tailwind da CDN in `fragments/core/layout.html`; build Tailwind solo opt-in `mvn -Ptailwind clean package`, consigliata in produzione; il layout in modalità CDN ricompila dopo ogni swap di htmx, vedi convenzioni-web; classi sempre stringhe letterali).

- **No**: WebFlux come modello del server (eccezioni, solo tipi Reactor: client HTTP di Spring AI e `GET /events`), React/Vue/Angular, build step obbligatorio. Mai includere `live-events :: connect` da una pagina (e' gia' nel layout, una connessione per browser).
- Nessun CSS in `static/`. Immagini in `./data/images`, DB di sviluppo in `./data/postgres` (fuori da git).
- **`@Scheduled`/`@EnableScheduling` vietati**: ogni lavoro periodico e' un `IJob` ([jobs-e-task](./jobs-e-task.md)).
- **Spring Security c'e' solo con `hexa-module-oauth2`** e la sua `SecurityFilterChain` e' l'unica: non aggiungerne altre.

Stack: Spring Boot 4.x + MVC; Thymeleaf + layout dialect; htmx/Alpine/Pines UI via CDN; Spring Data JPA + PostgreSQL/pgvector; Flyway (`ddl-auto: validate`); `RestClient`; Spring AI 2.0.x; `commonmark` 0.24 (versione esplicita); ArchUnit.

### Convenzioni trasversali (sintesi)

Il dettaglio e i motivi stanno in [convenzioni-web](./convenzioni-web.md); qui le regole che si violano piu' spesso.

- **Template**: ogni pagina ha `layout:decorate="~{fragments/core/layout}"` e contenuto in `<div layout:fragment="content">`; breadcrumbs su ogni pagina tranne la Home; stessa URL = due risposte (pagina/fragment) distinte da `HX-Request`; parametri di fragment NOMINATI. Fragment `fragments/core` generici, `fragments/app` di dominio (`TemplateLayeringTest`).
- **URL**: ogni attributo con un URL passa SEMPRE da `@{...}`. Poll di stato = `${pollInterval}`, mai un numero.
- **UI**: mai `<button>` a mano (fragment di `fragments/core/button.html`, azioni di form a destra in `form-actions :: row`), mai `<select>` nuda (`pinesSelect`), booleani = `switch :: toggle`, input testo avvolti da `clear-field :: wrap`, dialog = `modal :: dialog`, conferme con `hx-confirm`/`hexaConfirm`, mai `confirm()`. Solo Tailwind con token del tema, niente colori hardcoded; scala del testo `text-meta` ecc.
- **i18n**: ogni testo visibile da `MessageSource`/`#{...}`, in ENTRAMBE le lingue, nel bundle del lato che lo usa (chiavi DISGIUNTE fra bundle); apostrofi raddoppiati nei messaggi con argomenti; errori all'utente con `core.kernel.i18n.Messages`.
- **Errori e remoti**: ogni chiamata a un servizio remoto e ogni errore interno passa da `ISystemEvents#record(...)`, mai un `catch` che ingoia o solo logga. Servizio remoto = `RemoteServiceException` + client `extends RestRemoteClient` con `remote.call(...)` (`RetryPolicy.NONE` per le operazioni non idempotenti o a pagamento). Successi in background = `INotifications#success`, non un evento SSE a mano.
- **HTTP**: un nuovo client usa il `RestClient.Builder` iniettato, mai `RestClient.create()`, `RestTemplate`, `HttpClient` o factory proprie (`noHttpStackOutsideTheProxySeam`); vedi [proxy](./proxy.md). **TLS**: mai un `SSLContext`/`TrustManagerFactory`/default globale fuori da `core.truststore` (`noTlsTrustBuiltOutsideTheTruststore`): si inietta `ITlsTrust`; un guasto di certificato si riconosce con `TlsFailures` ([truststore](./truststore.md)); header di risposta oltre il limite del client (`app.http-client.max-response-header-bytes`) con `HttpFailures`, guasto permanente ([proxy](./proxy.md#header-di-risposta-lunghi)).
- **Controller**: ogni controller nuovo va annotato `@RequiresPermission(permission = ...)`, `@AnyUser` o `@PublicAccess` (senza, solo amministratori); il controllo vero e' sempre sul server, `@access.can` nei template solo nasconde.
- **Migrazioni Flyway**: ogni modifica alla persistenza = nuova migrazione SQL in `db/migration/{core,ai,oauth2,mail,app}`, nome `V<AAAA>_<MM>_<GG>_<HHMM>__<descrizione>.sql`, SEMPRE successiva a quelle esistenti della stessa cartella (ogni cartella e' una linea con la sua cronologia); mai modificare un file eseguito; nessuna FK dal core all'app; prefisso tabelle per modulo (`hx_`, `hx_ai_`, `hx_oauth2_`...); dialetto PostgreSQL (`text` + `@JdbcTypeCode(SqlTypes.LONGVARCHAR)`, mai `@Lob`; `timestamptz`). Dettaglio: [storage-segreti-backup](./storage-segreti-backup.md).
- **Segreti e binari**: mai valori in log, eventi, toast o Model (solo ultime 4 cifre); ogni binario nuovo = `StorageNames#newFilename` e passa da `IImageStorageService`; una colonna `%filename%` va dichiarata al backup con `IBlobReferences`.

### Test

`mvn test` non tocca mai il DB di sviluppo (container `pgvector/pgvector:pg17` + Flyway). I `@SpringBootTest` che scrivono ripuliscono a mano o sono `@Transactional`. **Mai chiamate vere a servizi remoti nei test**: `@MockitoBean` per le porte `out`, `MockRestServiceServer` per i client. Con Maven 3.8.1 su JDK 24 il TLS del mirror puo' fallire: `-Dhttps.protocols=TLSv1.2,TLSv1.3`. Dove vivono i test: [moduli](./moduli.md#moduli). Per i test di un host: [testare](./testare.md).

### Checklist per una nuova pagina/feature

1. Navigazione: controller in `adapter/in/web` (solo porte `in`) + template col layout manager; voce in `nav.html` (o `ILayoutContributor`) e breadcrumbs; permesso dichiarato.
2. Aggiornamento parziale: fragment, restituito se `HX-Request`.
3. Tocca un'entity: migrazione Flyway nella location giusta.
4. Testo visibile: chiave nel bundle giusto in entrambe le lingue; `<button>` -> fragment; `<select>` -> `pinesSelect`.
5. Evento da notare: `ISystemEvents#warn`/`#record`.
5b. Parametro di deploy nuovo (cartella, indirizzo, credenziale, interruttore): variabile con placeholder `${NOME:default}` e riga in [riferimento](./riferimento.md); una soglia o un tempo NO (politica «tutti e soli»).
6. Nuovo sottosistema/porta/dipendenza: `ArchitectureTest` verde, `docs/API.md` e `llms.txt` aggiornati.
7. Cambia cio' che l'utente vede o fa: aggiornare il manuale (il capitolo del modulo che cambia in `manual/it/<id>/`, o `manual/it/01-uso/` per l'host; `ManualContentTest` blocca solo struttura, numerazione e link morti, non il testo vecchio); un cambio di convenzione o porta aggiorna il file giusto in `docs/guida/`.
