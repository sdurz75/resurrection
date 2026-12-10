# Riferimento: configurazione, comandi e recupero

Tutto cio' che un host configura o lancia da riga di comando, in un posto solo. Le variabili d'ambiente delle librerie hanno il prefisso `HX_`; si leggono dall'ambiente o da un file `.env` nella directory da cui si lancia il jar. Una chiave di un file importato (`core.yml`, `ai.yml`) prevale su `application.yml`: si cambia da ambiente, da un profilo o con `-D`. Tra gli import vince l'ultimo: il `.env` sta per ultimo.

## Uso in un host

### Politica: tutti e soli i parametri generali

Vale per le librerie hexa e, uguale, per ogni host. Un parametro e' **generale** se descrive dove e come l'app gira o a cosa si collega, e non cosa fa:

- **Tutti**: porta e rete (`SERVER_PORT`, header del reverse proxy), cartelle dei dati e la capacita' di disco che si concede alla cache (`HX_STORAGE_WEBDAV_CACHE_MAX_SIZE`), database, storage, chiavi e credenziali, endpoint e modelli dei servizi esterni, interruttori di modulo o di integrazione (acceso/spento di un intero modulo o di un collegamento esterno), recupero (`*_RESET`) e flag di avvio una tantum. Ognuno ha una variabile d'ambiente con **placeholder esplicito** (`${NOME:default}`) nel file di configurazione, e sta in questa pagina (librerie) o nel `.env.example` (host).
- **Soli**: soglie, finestre, tetti, tempi, percorsi e nomi di fragment, testi sono comportamento, e lo e' anche l'interruttore di una funzionalita' interna a un modulo (es. `app.search.enabled`, `app.knowledge.enabled`: si cambiano dall'`application.yml` o da un profilo, non da una variabile): restano proprieta' `app.*` (o campi di `/settings`) e **non** hanno una variabile. Non se ne aggiungono «per comodita'». Fanno eccezione i campi di `IConfigModule`, che hanno per costruzione una variabile di partenza (`envVar`).
- **Placeholder, non binding rilassato**: il `.env` e' un file `.properties` importato, quindi `STORAGE_IMAGES_DIR` non diventa `storage.images-dir`. Una chiave che deve poter cambiare da `.env` e' scritta `chiave: ${NOME:default}`: un letterale in un file importato non si puo' piu' cambiare. Le sole variabili senza prefisso `HX_` nelle librerie sono `SERVER_PORT` e `SERVER_FORWARD_HEADERS_STRATEGY`.
- **Host**: le variabili dell'host non hanno il prefisso `HX_`, stanno in `application.yml` come placeholder e tutte nel `.env.example` (anche commentate, con una riga che dice a cosa servono); una variabile del `.env.example` che il codice non legge si toglie. Nell'archetype `ConfigPolicyTest` lo verifica; nelle librerie lo verifica `ConfigReferenceTest`.


### Porta HTTP e rete

- `SERVER_PORT` (default `7070`): la porta dell'app. Si legge dall'ambiente o dal `.env`.
- `SERVER_FORWARD_HEADERS_STRATEGY` (default `framework`): `none` | `native` | `framework`. Con `framework` l'app si fida degli header `X-Forwarded-*` del reverse proxy: non esporre mai la porta dell'app a Internet.
- `HX_THYMELEAF_CACHE` (default `false`): `true` in produzione, perche' i template non si rileggano a ogni richiesta.

### Monitoraggio

Ogni host e' monitorabile senza scrivere nulla: `MonitoringDefaultsEnvironmentPostProcessor` (hexa-core) aggiunge queste proprieta' come ripiego a priorita' PIU' BASSA, quindi `application.yml`, `.env`, ambiente, `-D` e profili le cambiano. Sono comportamento, non parametri di deploy: nessuna variabile `HX_*` (l'ambiente vale comunque con il binding rilassato, es. `SERVER_TOMCAT_MBEANREGISTRY_ENABLED=false`).

| Proprieta' | Valore | A cosa serve |
|---|---|---|
| `management.endpoints.web.exposure.include` | `health,info,metrics` | Actuator: salute e metriche (per aggiungere `prometheus` o `shutdown` la si riscrive per intero nell'host) |
| `management.endpoint.health.show-components`, `show-details` | `always` | componenti e dettagli in `/actuator/health` (`db`, `webDav`, ...) |
| `server.tomcat.mbeanregistry.enabled` | `true` | senza, mancano `tomcat.threads.busy` e `tomcat.threads.config.max` (restano le sole `tomcat.sessions.*`); vale solo con Tomcat embedded |
| `spring.cloud.discovery.enabled` | `false` | un classpath con `spring-cloud-starter-*` senza server di discovery darebbe `discoveryComposite` non sano |

Segnali e cosa chiedono all'host:

- **Thread del server** (`tomcat.threads.busy`, `tomcat.threads.config.max`): Tomcat embedded; nessuna azione. Con Jetty, Undertow o Netty il segnale non c'e'.
- **Pool di connessioni** (`hikaricp.connections.active`, `hikaricp.connections.max`): il `DataSource` Hikari predefinito; le metriche nascono alla prima connessione. Con un altro pool o senza database il segnale non c'e'.
- **Ratio delle cache** (`cache.gets` con `result:hit` e `result:miss`): NON e' un ripiego di hexa, che non usa cache Spring. Se l'host ha Caffeine di Spring: `spring.cache.caffeine.spec=maximumSize=1000,recordStats` (tenendo il `maximumSize` che ha gia'); con una cache costruita nel codice, `.recordStats()` sul builder. Se nelle metriche c'e' solo `cache.size`, le statistiche non sono accese.
- **Accesso agli endpoint**: il blocco con PIN NON copre Actuator (e' un interceptor MVC: con il PIN acceso `health`, `info` e `metrics` restano raggiungibili senza sessione). Con `hexa-module-oauth2` acceso Actuator sta dietro l'accesso, tranne `GET /actuator/health` (esatto, segue `management.endpoints.web.base-path`), esente perche' uno scraper non ha sessione: `ActuatorHealthLockExemption`, provata da `Oauth2ActuatorGateTest`. Con `show-details=always` la salute mostra i componenti a chi raggiunge la porta dell'app: non esporla a Internet; per non mostrarli, `management.endpoint.health.show-details=never`.
- Se Actuator gira su una porta a parte (`management.server.port`), e' quella la porta da dichiarare nel servizio dell'installazione.
- Verifica: `MonitoringDefaultsTest` (server vero, `hexa-integration-tests`) e `MonitoringDefaultsEnvironmentPostProcessorTest` (precedenza).

### Database e storage

- `HX_DB_HOST` (default `localhost`), `HX_DB_PORT` (default `5432`), `HX_DB_NAME`, `HX_DB_USERNAME`, `HX_DB_PASSWORD`: il database. Nome e utente non hanno default: sono dell'app e stanno nel `.env`.
- `HX_STORAGE_TYPE`: `local` (default, cartella `storage.images-dir`) oppure `webdav`.
- `HX_STORAGE_IMAGES_DIR` (default `./data/images`): la cartella dei binari con `local`; con un container e' il volume. `HX_SESSIONS_DIR` (default `./data/sessions`): dove Tomcat salva le sessioni allo spegnimento.
- `HX_STORAGE_WEBDAV_URL`, `HX_STORAGE_WEBDAV_USERNAME`, `HX_STORAGE_WEBDAV_PASSWORD`: il server WebDAV.
- `HX_ENCRYPTION_KEY`: base64 di 32 byte, la chiave di cifratura dell'app: segreti, token API, binari su WebDAV e, se manca `HX_BACKUP_ENCRYPTION_KEY`, backup. Persa, i dati cifrati sono irrecuperabili.
- `HX_STORAGE_WEBDAV_CACHE_DIR` (default `./data/cache`) e `HX_STORAGE_WEBDAV_CACHE_MAX_SIZE` (default `2GB`, `0` = nessuna cache): la cache locale dei blob cifrati con WebDAV.
- `HX_STORAGE_MIGRATE_FROM_LOCAL=true` e `HX_STORAGE_MIGRATE_DELETE_LOCAL=true`: la migrazione una tantum da locale a WebDAV (richiede `HX_STORAGE_TYPE=webdav`); togliere `HX_STORAGE_MIGRATE_FROM_LOCAL` a fine giro.
- `storage.webdav.upload.retry-intervals`: pause dei retry dell'upload in background su WebDAV (default `5s,30s,2m,10m,30m,1h`). Stato e statistiche: metriche `hexa.webdav.*` e componente `webDav` di `/actuator/health` (vedi [Monitoraggio](#monitoraggio)).
- `HX_BACKUP_ENCRYPTION_KEY`: chiave dei backup (se manca vale `HX_ENCRYPTION_KEY`). `app.secrets.encryption-key`: chiave dei segreti (di default `HX_ENCRYPTION_KEY`).
- `HX_BACKUP_DIR` (default `./data/backup`): la cartella di lavoro dei backup fatti da `/backup` (export da scaricare, archivi caricati, stato del ripristino), fuori dallo storage dei binari; in un container va su un volume. Senza variabile: `app.backup.max-upload-size` (default `20GB`, limite dell'archivio caricato), `app.backup.export-retention` e `app.backup.upload-retention` (default `24h`, dopo quanto si cancellano export e archivi non usati).

### Sicurezza e accesso

- `HX_LOCK_RESET=true` (o `app.lock.reset`): spegne il blocco con PIN di tutti all'avvio.
- `HX_AUTHZ_RESET=true` (o `app.authz.reset`): spegne la multiutenza all'avvio.
- `HX_PROXY_RESET=true` (o `app.proxy.reset`): azzera la configurazione delle proxy (proxy, regole, default e password) all'avvio; le richieste escono direttamente finche' non le ricrei da `/crud/proxies` (vedi [proxy](./proxy.md)).
- `HX_PROXY_HOST`, `HX_PROXY_PORT`, `HX_PROXY_USERNAME`, `HX_PROXY_PASSWORD`: proxy di emergenza di sola lettura (id `env`), usata come default se la pagina delle proxy non ne imposta uno; serve al primo avvio, prima che la configurazione sia nel database (vedi [proxy](./proxy.md)).
- `HX_OAUTH2_ENABLED`, `HX_OAUTH2_RESET`, `HX_OAUTH2_PROVIDER`, `HX_OAUTH2_ISSUER_URI`, `HX_OAUTH2_CLIENT_ID`, `HX_OAUTH2_CLIENT_SECRET`, `HX_OAUTH2_TITLE`, `HX_OAUTH2_ADMIN_EMAIL`, `HX_OAUTH2_SESSION_DAYS`, `HX_OAUTH2_SESSION_MAX_DAYS`, `HX_OAUTH2_SESSION_REMEMBER`, `HX_OAUTH2_REMEMBER_DAYS`, `HX_OAUTH2_REMEMBER_COOKIE` (default `HEXA_REMEMBER`: il nome del cookie del token «ricordami», da cambiare se due app stanno sullo stesso host): l'accesso con OAuth2 (vedi [oauth2](./oauth2.md)).
- `app.lock.exempt-paths`: percorsi che il blocco lascia passare.
- `HX_DBCONSOLE_ENABLED` (o `app.dbconsole.enabled`, default spento): la console database (vedi [pwa-dbconsole](./pwa-dbconsole.md)).
- `HX_APITOKEN_ENABLED` (o `app.apitoken.enabled`, default acceso, solo con la dipendenza `hexa-module-apitoken`), `app.apitoken.paths` (default `/api/`), `prefix`, `max-request-bytes`: i token Bearer per gli script (vedi [apitoken](./apitoken.md)).
- `HX_MAIL_HOST`, `HX_MAIL_PORT`, `HX_MAIL_SECURITY`, `HX_MAIL_USERNAME`, `HX_MAIL_PASSWORD`, `HX_MAIL_FROM`, `HX_MAIL_FROM_NAME`, `HX_MAIL_REPLY_TO` (solo con `hexa-module-mail`): account SMTP di sola lettura (slug `env`), predefinito solo se nel database non ce n'e' uno abilitato. `HX_MAIL_RESET=true` (o `app.mail.reset`): cancella account, password e storico all'avvio (togliere dopo l'uso). Vedi [notifier-mail-telegram](./notifier-mail-telegram.md).
- Notifiche verso l'esterno: nessuna proprieta' di avvio; indirizzo pubblico, tentativi, scadenza e storico si cambiano da `/settings` (scheda «Notifiche», vedi [notifier-mail-telegram](./notifier-mail-telegram.md)).
- `app.tasks.header-widget` (default acceso), `app.tasks.history-days` (30): il riepilogo dei task nell'header e la durata dello storico; i limiti dei task si cambiano da `/settings` (vedi [jobs-e-task](./jobs-e-task.md)).
- `HX_PWA_ENABLED` (o `app.pwa.enabled`), `app.pwa.display`: la PWA (i colori della barra del browser non si configurano: seguono la tavolozza del tema) (vedi [pwa-dbconsole](./pwa-dbconsole.md)).

### AI (con hexa-module-ai)

- `HX_LLM_API_TOKEN`, `HX_LLM_BASE_URL`, `HX_LLM_CHAT_MODEL`, `HX_LLM_VISION_MODEL`, `HX_LLM_VISION_FALLBACK_MODEL`: provider LLM (endpoint OpenAI-compatibile; `HX_LLM_BASE_URL` ha come default https://api.openai.com/v1).
- Le stesse impostazioni del provider OpenAI-compatibile, con il nome del riquadro «OpenAI-compatibile» di `/settings/llm` (prevalgono sulle precedenti): `HX_LLM_OPENAI_API_TOKEN`, `HX_LLM_OPENAI_BASE_URL`, `HX_LLM_OPENAI_MODEL_CHAT`, `HX_LLM_OPENAI_MODEL_COMPLETION`, `HX_LLM_OPENAI_MODEL_LIGHT`, `HX_LLM_OPENAI_MODEL_VISION`, `HX_LLM_OPENAI_VISION_FALLBACK_MODEL`.
- Completamento strutturato (`ILlmCompletion`, vedi [ai](./ai.md)), sezione `/settings/llm`: `HX_LLM_PROVIDER` (`openai-compatible` di default | `anthropic`; con `anthropic` passano da Anthropic `ILlmCompletion`, chat, strumenti, streaming e visione; gli embedding NON seguono la scelta: `HX_EMBEDDING_BASE_URL`/`HX_EMBEDDING_API_TOKEN`/`HX_EMBEDDING_MODEL`, con ripiego su `HX_LLM_BASE_URL`/`HX_LLM_API_TOKEN`), `HX_LLM_ANTHROPIC_BASE_URL` (https://api.anthropic.com), `HX_LLM_ANTHROPIC_API_TOKEN` (la chiave; in `/settings/llm` è un segreto cifrato e vince sulla variabile), `HX_LLM_ANTHROPIC_VERSION` (2026-10-21), `HX_LLM_MAX_TOKENS` (8192), `HX_LLM_ANTHROPIC_MODEL_COMPLETION`, `HX_LLM_ANTHROPIC_MODEL_LIGHT`, `HX_LLM_ANTHROPIC_MODEL_CHAT`, `HX_LLM_ANTHROPIC_MODEL_VISION` (chat e visione su Anthropic; un ruolo vuoto ripiega su completion), `HX_LLM_EFFORT_COMPLETION`, `HX_LLM_EFFORT_LIGHT` (`low`…`max`, vuoto = non inviato), tetti `HX_LLM_LIMIT_CALLS_PER_HOUR`, `HX_LLM_LIMIT_INPUT_TOKENS`, `HX_LLM_LIMIT_DAILY_TOKENS`, `HX_LLM_LIMIT_MONTHLY_TOKENS`, `HX_LLM_LIMIT_PURPOSES` (righe `scopo:giorno:mese`; 0 = nessun tetto), `HX_LLM_CHARS_PER_TOKEN` (3), `HX_LLM_RETRY_AFTER_MAX` (30 secondi), `HX_LLM_LOG_PAYLOADS` (spento: prompt e risposte nel log DEBUG, solo in locale).
- BYOK (solo con un `ILlmOptionsResolver` dell'host; default nel codice, senza `HX_*`): `llm.providers.<id>.label|base-url|secret-type` (catalogo dei provider), `llm.custom-base-url.enabled` (endpoint scelto dalla persona, spento) e `llm.custom-base-url.allow-private` (loopback e reti private, spento), `app.llm.model-cache.max-size` (64) e `app.llm.model-cache.idle-minutes` (30): vedi [ai](./ai.md).
- `app.ai.delete-user-data` (default `true`): alla cancellazione di un utente si cancellano le sue conversazioni (con allegati e un `ChatConversationDeletedEvent` per conversazione), personalità, basi di conoscenza e documenti d'indice; `false` li lascia come prima. Vedi [ai](./ai.md).
- Basi di conoscenza (`app.knowledge.enabled`, spento): limiti e soglie in `app.knowledge.*`; `app.knowledge.max-groups-per-turn` (4: ricerche separate per turno quando le basi hanno impostazioni diverse); le fonti web (spente; richiedono `knowledge.enabled` E `crawl.enabled`, mentre `crawl.enabled` da solo accende soltanto il tool di chat `readWebPage`, senza basi né embedding) in `app.knowledge.crawl.*`: `enabled`, `allow-private-hosts` (reti interne, per istanza), `allowed-ports` (default 80 e 443), `deny-hosts`, `allow-hosts`, `max-redirects`, `max-page-bytes`, `user-agent`, `respect-robots`, `min-interval`, `max-depth`, `max-pages`, `default-depth`, `default-max-pages`, `robots-ttl`, `refresh-max-per-run`; il permesso `knowledge:crawl` non è di base. Vedi [ai](./ai.md).
- `HX_TAVILY_API_KEY` (solo con `hexa-module-tavily`): la chiave dell'API di Tavily per la ricerca web del bot (a crediti per richiesta: al massimo 3 ricerche per turno, nessun ritentativo); senza la chiave la ricerca web risponde che non e' configurata. Paese e lingua dei risultati (`tavily.country`, es. `italy`; `tavily.language`, es. `it`; vuoti = non inviati) e l'indirizzo dell'API (`tavily.base-url`) sono proprieta' dell'`application.yml` dell'host, senza variabile. Vedi [tavily](./tavily.md).
- Comportamento dell'LLM (solo con un `ChatBehavior`): `HX_AI_MEMORY_WINDOW`, `HX_AI_MEMORY_WINDOW_CHARS`, `HX_AI_MEMORY_FRAGMENTS_MAX_CHARS` e `HX_AI_FEATURE_<ID>` (interruttore di una funzionalita', acceso di partenza; l'id in maiuscolo con `_`: `HX_AI_FEATURE_PROACTIVE_FEED`); la guida `memory.summaryGuide` e' nei prompt dell'host.
- `HX_AI_TOOL_<ID>_ENABLED` (per `JOBS`, `EVENTS`, `CREDITS`, `SEARCH_STATUS`, `USERS`, `ROLES`, `SECRETS`, `PIN`, `SETTINGS`, `EXTENSIONS`): accende lo strumento di sistema corrispondente; di partenza e' spento e si gestisce anche da `/settings` → `ai`. Il permesso `ai-tool:<id>` si assegna ai ruoli in `/crud/roles`.
- `app.search.top-k`, `similarity-threshold-percent`, `reindex-interval`, `host-fragment`; `app.chat.history-max-turns`, `history-max-chars` (la finestra della chat senza comportamento: con un `ChatBehavior` la fanno `memory-window` e `memory-window-chars` di `/settings/ai`), `host-fragment`, `host-panel` (il pannello laterale delle impostazioni, spento di default), `host-participants` (lo slot `participants`, spento di default), `new-conversation-path` (vuoto di default: il percorso dell'app in cui l'host gestisce la creazione delle conversazioni, vedi ai.md), `branching.enabled` (rami e alternative), `group.enabled` e `group.max-responders` (4: chat di gruppo), `persist-parts` e `max-part-bytes` (16384: le parti dei toolkit si salvano col messaggio), `unprompted.enabled` (turni avviati dall'host senza messaggio dell'utente, `IChatTurns#startUnprompted`; ogni turno è una chiamata a pagamento che nessuno ha chiesto); tutti spenti di default.

### Altre proprieta'

- `app.layout.nav`: `top` (default) o `sidebar`; con `sidebar` la barra di navigazione in basso su mobile non compare. `app.layout.width`: `normal` (default), `wide` o `full`, larghezza massima del contenuto (vedi [estensioni-e-configurazione](./estensioni-e-configurazione.md)). `app.push.client-events` e `reconnect-events`: i nomi degli eventi SSE propri dell'host.
- `app.jobs.<id>.enabled` e `app.jobs.<id>.interval` (default di un job, sotto l'override salvato da `/jobs`), `app.jobs.history-days` (30), `app.jobs.pool-size` (4): vedi [jobs-e-task](./jobs-e-task.md).
- `app.secrets.expiry-check-enabled`, `expiry-check-interval`, `expiry-warning-days`; `app.events.warning-series-window`.
- `spring.http.clients.*`: solo timeout dei `RestClient` auto-configurati. Le proxy NON si configurano qui: si fanno dalla pagina `/crud/proxies` (vedi [proxy](./proxy.md)).

### Comandi del jar

Lo stesso jar dell'host e' lo strumento di amministrazione: avvia il profilo `backup` (niente web ne' lavori in background), esegue ed esce con 0 (ok), 1 (errore) o 2 (uso errato). Il `main` dell'host deve attivare il profilo per questi comandi, come fa `Application.java` dell'archetype.

- `java -jar app.jar export <file> [--no-encrypt]`: backup completo in un file.
- `java -jar app.jar import <file> [--replace]`: ripristino, con il server fermo.
- `java -jar app.jar set-pin <pin>`: imposta il PIN dell'utente locale senza chiedere quello attuale; con la multiutenza accesa rifiuta.
- `java -jar app.jar reset-multiuser`: spegne la multiutenza senza condizioni.
- `java -jar app.jar webdav-strip-extensions`: una tantum, con `storage.type=webdav` rinomina sul server i file caricati con l'estensione nel nome (il driver ora li salva senza); idempotente, esce con 0/1/2.

### Se ci si chiude fuori

Variabili da mettere all'avvio e **togliere dopo l'uso**, perche' ogni riavvio le riapplica; ognuna scrive un evento nel registro.

- PIN dimenticato: `HX_LOCK_RESET=true` (o il comando `set-pin` se non si vuole spegnere il blocco).
- Multiutenza o amministratori inaccessibili: `HX_AUTHZ_RESET=true` o il comando `reset-multiuser`.
- Cancello OAuth2 che non fa entrare: `HX_OAUTH2_RESET=true` (spegne anche la multiutenza).
- Account di posta sbagliati o password illeggibili (chiave di cifratura cambiata): `HX_MAIL_RESET=true` all'avvio li cancella (con la password e lo storico); poi si ricreano da `/crud/mail-accounts`.
- Proxy di default sbagliata che blocca la discovery OAuth2 (o le chiamate ai servizi): `HX_PROXY_RESET=true` azzera le proxy; poi si ricreano da `/crud/proxies`.
- Backup ripristinato con un'altra chiave di cifratura: i segreti non si aprono e vanno reinseriti; per il segreto del client OAuth2 serve `HX_OAUTH2_RESET=true`.

Indice delle porte pubbliche: `docs/API.md`.
