# Notifiche, posta, Telegram e OpenSearch

Gli eventi del core (`ISystemEvents`) e quelli applicativi (`IAppEvents`) possono essere ripubblicati su canali esterni. Il meccanismo (`core.notifier`) e' del core; i canali pronti sono moduli opzionali: Email (`hexa-module-mail`), Telegram (`hexa-module-telegram`) e OpenSearch (`hexa-module-opensearch`). Per i testi e i test collegati vedi la sezione «Interni».

## Uso in un host

### Notifiche verso l'esterno (hexa-core)

Ogni app ha il sottosistema, senza dipendenze da aggiungere ne' opzioni dell'archetype. Finche' nessun modulo o host registra un tipo di canale, la pagina «Notifiche» del menu «Gestione» resta vuota e non succede nulla. Per usare un canale pronto aggiungi la dipendenza del modulo e crea un'istanza da `/crud/notifiers`.

L'esempio di «Scrivere un tipo di canale» e' didattico: serve a capire il contratto, non va copiato per Telegram (che ha il suo modulo).

#### Come funziona

```
ISystemEvents.record/warn/info/debug ─┐
IAppEvents.publish ─────────────┴─► EventNotice (busta redatta) ─► EventOccurredEvent
                                          └─► dispatcher ─► riga in outbox (hx_notifier_delivery)
                                                              └─► job notifier-delivery ─► INotifierType#send
```

- **Il registro non conosce i canali.** `SystemEventService` pubblica un evento Spring dopo il commit della riga: la prima occorrenza di una serie e le ripetizioni alle soglie 10, 100 e 1000. Le altre ripetizioni non escono.
- **La busta (`EventNotice`) è l'unica cosa che esce dal core.** Di base contiene gravità, sorgente, occorrenze e l'id della riga del registro (da cui nasce il link). Codice dell'operazione, testo e attributi stanno nel dettaglio, già redatti (URL ridotti a `schema://host`, token e `Bearer` mascherati), e escono SOLO per i canali con «Includi il testo degli eventi». Mai lo stack (`details`) né il `subject` del registro.
- **Consegna con outbox.** Il dispatcher scrive una riga per ogni canale abilitato il cui routing (gravità minima, sorgenti) accetta la busta; il job `notifier-delivery` le consegna con retry e backoff (30 s, 2 min, 10 min, 30 min, 1 h, 6 h) e, dopo `max-attempts`, le dà per fallite. È **at-least-once**: dopo un crash lo stesso messaggio può arrivare due volte. Una consegna ancora in coda dopo `max-age-hours` scade senza partire (anche dopo il ripristino di un backup).
- **I guasti dei canali** vanno nel registro con sorgente `NOTIFIER` (un evento per canale, con il messaggio redatto e senza la causa dell'eccezione) e non sono mai ripubblicati.

#### Pubblicare un evento applicativo

```java
appEvents.publish(new IAppEvents.AppEvent("generation.completed", MyEventSource.GENERATION, SystemEventSeverity.INFO,
        messages.get("generation.done", title), "/generations/" + id, Map.of("modello", model)));
```

Non scrive nel registro (un successo non è un guasto): va solo ai canali. Per averlo anche nel registro chiama in più `ISystemEvents#info`. Il testo è già tradotto da chi pubblica e non deve contenere segreti. `path` è relativo all'app e serve al link; gli attributi sono al massimo 10, con valori di 100 caratteri. Le notifiche per-utente (`INotifications#successTo` e simili) non passano da qui.

#### Scrivere un tipo di canale

Un bean `INotifierType` (in un modulo o nell'host: dipende solo dal core). L'utente ne crea le istanze da `/crud/notifiers`, ciascuna con i propri valori e segreti.

```java
@Component
class TelegramNotifier implements INotifierType {

    private final RestClient client;

    TelegramNotifier(RestClient.Builder builder) {
        this.client = builder.baseUrl("https://api.telegram.org").build();
    }

    public String id() { return "telegram"; }

    public String titleKey() { return "notifier.telegram.title"; }

    public List<ConfigField> fields() {
        return List.of(
                ConfigField.secret("token", INotifierType.SECRET_TYPE, "notifier.telegram.token", "notifier.telegram.token.help"),
                ConfigField.text("chat", "", "notifier.telegram.chat", null));
    }

    public void validate(NotifierSettings settings) {
        if (settings.secret("token").isEmpty() || settings.string("chat").isBlank()) {
            throw new NotifierException(messages.get("notifier.telegram.required"));
        }
    }

    public void send(NotifierMessage message, NotifierSettings settings) {
        try {
            client.post().uri("/bot{token}/sendMessage", settings.requireSecret("token"))
                    .body(Map.of("chat_id", settings.string("chat"), "text", message.plainText())).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException e) {
            throw new NotifierException(Kind.PERMANENT, "Telegram ha risposto " + e.getStatusCode().value());
        } catch (RestClientException e) {
            throw new NotifierException(Kind.TRANSIENT, "Telegram non raggiungibile");
        }
    }
}
```

Il contratto, in breve (dettagli nel Javadoc di `INotifierType`):

- **`NotifierMessage`** porta il testo già reso (`title`, `body`, `fields`, `link`) e, per i connector strutturati (un log store), la busta d'origine `notice` (`EventNotice`: id di dedupe, istante, sorgente, e il dettaglio solo se l'istanza ha chiesto il testo; `null` per la prova di invio). Usa `notice.id()` come chiave di idempotenza se il mezzo la permette.
- **`fields()`** come per un modulo di configurazione, ma solo `TEXT`, `INT`, `BOOL`, `SELECT` e `SECRET` (con `INotifierType.SECRET_TYPE`); chiavi `[a-z][a-z0-9-]{0,19}`. Un tipo non valido fa fallire l'avvio. Etichette e aiuti sono chiavi del tuo bundle, in entrambe le lingue.
- **`send` è sincrono**, con un timeout di rete proprio (al massimo 10 secondi: gira sul pool condiviso dei job), e lancia SOLO `NotifierException`. Il `Kind` decide: `TRANSIENT` riprova, `PERMANENT` e `CONFIGURATION` scartano e registrano UN evento, `REJECTED` scarta in silenzio.
- **Mai la causa originale** e mai un URL con credenziali nel messaggio: l'eccezione di un client HTTP porta l'URL nel suo messaggio, e il token di Telegram sta nel path. Il core redige il messaggio e scarta la causa, ma non può sapere cosa è un segreto del tuo servizio. Un'eccezione che non è una `NotifierException` viene ridotta al nome della classe.
- **Non chiamare `ISystemEvents`** da un connector: i guasti li registra il core.
- **I segreti si chiedono a `NotifierSettings` a ogni invio** (`secret`, `requireSecret`), mai in un campo del bean. Un segreto mancante o illeggibile (chiave diversa dopo un restore) è `CONFIGURATION`: nessun retry infinito.
- **Se l'utente può scrivere un indirizzo** (un webhook), convalida schema e host in `validate`: è l'unico punto in cui si può evitare una richiesta verso la rete interna (SSRF).
- **`capabilities()`** dichiara la lunghezza massima del testo e se il canale capisce il markdown.

#### Configurare i canali

- **`/crud/notifiers`** (menu «Gestione», permesso `notifier:manage`, mai di base): i canali sul CRUD generico (tabella paginata, interruttore «Attivo» che salva al cambio, «Prova invio» come azione di riga, modifica ed eliminazione); creazione in due passi (il tipo, poi il form generato dai suoi campi); le consegne in `/crud/notifier-deliveries` (sola lettura, filtro per stato, «Riprova» e «Scarta»). Le sorgenti si scelgono da un elenco (vedi `IEventSourceCatalog`). Un segreto non si rilegge mai: un campo vuoto lascia il valore salvato. Salvare un segreto richiede la chiave di cifratura (`app.secrets.encryption-key`).
- **Routing di un'istanza**: gravità minima (di partenza «Avviso»: un info ogni retry dell'archivio sommergerebbe il canale), sorgenti (vuoto = tutte; l'utente le sceglie da un elenco di interruttori, che è la somma dei bean `IEventSourceCatalog`: se aggiungi un `EventSource` dichiara anche un catalogo, come `ExampleEventSources`, altrimenti non si potrà scegliere), testo sì/no, lingua dei messaggi.
- **`/settings` → «Notifiche»**: indirizzo pubblico dell'app (senza, i messaggi non hanno link; aprire il link di un evento lo segna come visto), tentativi massimi, scadenza di una consegna e giorni di conservazione dello storico.

#### Testare

Nel tuo host registra un `INotifierType` finto (un bean in una `@TestConfiguration`) che accumula i messaggi, crea un'istanza con `POST /crud/notifiers` (con `_variant` = il tuo tipo e i campi come `f[chiave]`) e prova: un `warn` arriva in outbox e viene consegnato; un `TRANSIENT` riprova; un `PERMANENT` va in `DEAD` con un solo evento; il token non compare nel registro né nell'HTML. `NotifierHostTest` in `hexa-core` è il modello.

### Posta (hexa-module-mail)

Invio di email via SMTP per la tua app, con gli account gestiti da UI, e il primo canale concreto delle notifiche verso l'esterno. Si aggiunge con la dipendenza `hexa-module-mail` (o `-DuseMail=true` nell'archetype): `hexa-core` non la conosce.

#### Configurare un account

La pagina è `/crud/mail-accounts` (voce «Account di posta» del menu «Gestione», permesso `mail:manage`, mai di base): un elenco di server SMTP con nome, server, mittente e stato.

- **Identificativo**: da 2 a 20 caratteri (minuscole, cifre, trattino), non cambia più; `env` è riservato.
- **Protezione**: `STARTTLS` (porta 587) e `SSL/TLS` (porta 465) cifrano la connessione; l'identità del server si verifica sempre. Con `STARTTLS` la password non parte mai in chiaro: un server che non lo offre è un errore di configurazione. «Nessuna» è ammessa solo senza utente e password (relay interni).
- **Password**: è un segreto cifrato (tipo `MAIL_SMTP`, visibile in `/crud/secrets` ma non modificabile da lì). Lasciala vuota in modifica per non cambiarla; non è più visibile. Servono la chiave di cifratura dei segreti (`app.secrets.encryption-key`).
- **Predefinito**: ce n'è uno solo. Il primo account creato lo diventa; per cambiarlo si imposta l'altro (un predefinito non si toglie né si disabilita finché ce ne sono altri).
- **Server ammessi**: nome o indirizzo, senza protocollo né porta. Si rifiutano `0.0.0.0` e gli indirizzi link-local `169.254.*` (metadata del cloud); le reti private sono ammesse, perché un relay aziendale è quasi sempre interno.

In cima alla pagina c'è il pannello **Prova un account**: «Prova connessione» (connessione, TLS e autenticazione, senza inviare) e «Invia email di prova». L'esito compare nel pannello e non va nel registro eventi.

**Da variabili d'ambiente**, per il primo avvio e per i container: `HX_MAIL_HOST` (senza, l'account non esiste), `HX_MAIL_PORT` (587), `HX_MAIL_SECURITY` (`NONE`, `STARTTLS`, `SSL`), `HX_MAIL_USERNAME`, `HX_MAIL_PASSWORD`, `HX_MAIL_FROM` (senza, l'utente), `HX_MAIL_FROM_NAME`, `HX_MAIL_REPLY_TO`. L'account compare in elenco con lo slug `env`, in sola lettura, ed è il predefinito solo se nel database non c'è un predefinito abilitato. La password non viene salvata.

#### Inviare dalla tua app

```java
@Service
class ReportMailer {
    private final IMails mails;
    private final ISystemEvents events;

    void send(String to, String subject, String text) {
        try {
            mails.send(MailMessage.text(List.of(to), subject, text), "report");
        } catch (MailException e) {
            events.record(MailEventSource.SMTP, "report-mail", e, to);   // decidi tu se e come registrare
        }
    }
}
```

- `send(message, origin)` usa l'account predefinito; `send(slug, message, origin)` uno preciso. `origin` dice chi invia e va nello storico.
- L'invio è **sincrono** (4 s di connessione, 5 s di lettura e scrittura): non chiamarlo in una richiesta che deve restare veloce, e non c'è una coda. Se serve la coda, costruiscila con un `IJob` (vedi [jobs-e-task](./jobs-e-task.md)); il notifier ha già la sua.
- `MailMessage` ha testo e, se vuoi, HTML (`multipart/alternative`), `to`/`cc`/`bcc`, `replyTo` e allegati in memoria (`MailAttachment`, tetto `max-attachment-mb`, default 10). Il costruttore rifiuta a capo e caratteri di controllo in oggetto e indirizzi (`IllegalArgumentException`: è un errore tuo, non dell'utente).
- Non ci sono template email: passa testi già tradotti. Fuori da una richiesta `Messages` usa la lingua della JVM, quindi risolvili dove la lingua è nota.
- `IMails#isAvailable()` dice se esiste un account utilizzabile come predefinito.

#### Errori

`MailException` ha la sorgente `SMTP` (etichetta «Posta (SMTP)» nel registro eventi) e un `Kind`; il messaggio è già tradotto e **non** contiene host, utente o password, e non porta la causa del client. L'invio non scrive nel registro eventi da solo: decide chi chiama.

| Kind | Quando |
|---|---|
| `TRANSIENT` | rete, timeout, risposta 4xx del server: si può riprovare |
| `PERMANENT` | risposta 5xx: messaggio o destinatari rifiutati |
| `CONFIGURATION` | credenziali rifiutate, TLS non fidato, STARTTLS non offerto, nessun account o account disattivato o senza password |
| `REJECTED` | dato non valido (allegati troppo grandi, account inesistente) |

#### Il canale «Email» delle notifiche

In `/crud/notifiers` il tipo **Email** ripubblica gli eventi come messaggi di posta. Campi: i **destinatari** (separati da virgola o punto e virgola, al massimo 10), l'**account** (lo slug; vuoto = il predefinito) e il **prefisso dell'oggetto** (`[Hexa]`). L'oggetto è `prefisso [GRAVITÀ] titolo` su una sola riga; il corpo ha testo e HTML (con escape; il link compare solo se `http` o `https`). Senza «includi il testo» arrivano solo gravità, titolo e link. «Prova invio» spedisce davvero un messaggio.

Un errore di invio ha lo stesso `Kind` nell'outbox del notifier: `TRANSIENT` si riprova col backoff, `PERMANENT` e `CONFIGURATION` lasciano un evento nel registro. Un account inesistente o un destinatario non valido è sempre un errore di configurazione, così lo vedi.

#### Storico, impostazioni, recupero

- `/mail/log` elenca gli invii (voce «Notifiche» del gruppo «Monitoraggio»): quando, account, origine, esito, numero di destinatari con il primo **mascherato** (`m***@esempio.it`); l'errore di un invio fallito si apre sotto la riga con il chevron (dettaglio della riga, non una colonna). Non contiene mai oggetto né testo. Il job `mail-history-cleanup` (6 ore) toglie le righe più vecchie di `history-days` (30).
- La scheda **Posta** di `/settings` ha il tetto degli allegati e i giorni di storico.
- **Recupero**: `HX_MAIL_RESET=true` (o `app.mail.reset`) all'avvio cancella account, password e storico e lo scrive nel registro eventi. Togli la variabile dopo l'uso.

#### Limiti da conoscere

- SMTP **non** passa dalle proxy aziendali ([proxy](./proxy.md)): coprono solo HTTP e HTTPS. Un host dietro una proxy deve raggiungere un relay direttamente.
- Nessun XOAUTH2: serve una password (con Gmail o Microsoft 365, una password per app).
- Nessun «fidati di tutto»: una CA aziendale o un self-signed si aggiunge da «Gestione» → «Certificati fidati» ([truststore](./truststore.md)), senza riavvio.
- Il PIN e il cancello OAuth2 non c'entrano: sono controlli sulle richieste web, non sull'invio.

#### Testare

L'host di prova del modulo usa un server SMTP vero in-process (GreenMail) e il certificato di prova di `hexa-test-support`; mai un server esterno. Nei tuoi test sostituisci il bean `MailTrust` con uno che si fida di quel certificato e crea l'account con `IMailAccounts`. Le stringhe attese confrontale con un `MessageSourceAccessor` legato a `Locale.ITALIAN`: il filtro di richiesta di Spring azzera la lingua del thread dopo la prima chiamata MockMvc.

Le porte sono nel package `com.trenolab.hexa.mail.smtp.port.in`: `IMails` (invio) e `IMailAccounts` (gestione degli account, prova, storico e recupero). Il canale del notifier non ha porte proprie: implementa `INotifierType` del core.

### Telegram (hexa-module-telegram)

Il canale «Telegram»: un bot che **invia soltanto** messaggi, e solo verso chat **private**. Si aggiunge con la dipendenza `hexa-module-telegram` (o `-DuseTelegram=true` nell'archetype) e non ha nulla da configurare all'avvio né porte da usare nel codice dell'app: i canali si creano da `/crud/notifiers`.

#### Creare il bot e trovare l'ID della chat

1. Su Telegram scrivi a **BotFather**, crea un bot (`/newbot`) e copia il **token** (formato `123456:ABC...`).
2. Aggiungi il bot alla chat: una chat 1:1 si apre scrivendogli; un gruppo o un canale privato lo si invita (in un canale il bot deve essere **amministratore**, con il permesso di pubblicare).
3. Ricava l'**ID numerico** della chat. Per un canale o un gruppo comincia con `-100`; per una chat 1:1 è l'ID dell'utente.

#### Un canale per istanza

Da `/crud/notifiers` → «Nuovo» → Telegram:

- **Token del bot**: è un segreto hexa (tipo `NOTIFIER`, nome `notifier/<istanza>/token`), cifrato con la chiave dei segreti (`app.secrets.encryption-key`). Non si rilegge mai: in modifica, vuoto significa «lascia quello salvato».
- **ID della chat**: solo il numero. Un indirizzo `@nome` indica una chat pubblica e si rifiuta senza nemmeno interrogare Telegram.
- **Proxy**: vuoto = instradamento normale (regole e proxy di default della pagina `/crud/proxies`); altrimenti una proxy HTTP nominata, da cui esce ogni chiamata di questo canale. Una regola per l'host `api.telegram.org` con l'etichetta di client `telegram` vale per tutti i canali che lasciano il campo vuoto.

Per più chat si creano più istanze: ognuna ha il suo routing (gravità minima, sorgenti, testo sì/no, lingua), il suo stato di consegna e i suoi retry, e un messaggio non viene mai rimandato a una chat che l'ha già ricevuto.

#### Solo chat private

Al salvataggio e a ogni invio il modulo legge la chat da Telegram (`getChat`):

- una chat 1:1 è sempre accettata (il suo `username` è quello della persona, non un indirizzo pubblico);
- un canale, gruppo o supergruppo è accettato solo senza `username` pubblico;
- un tipo sconosciuto o una risposta incompleta si rifiuta: nel dubbio non si invia.

Una chat pubblica non si salva (il form lo dice). Se un canale diventa pubblico dopo il salvataggio, la consegna viene scartata e un evento lo segnala. Per non raddoppiare le chiamate un controllo riuscito vale 5 minuti, quindi una chat appena resa pubblica può ricevere ancora messaggi per quella finestra.

#### Cosa arriva e quando fallisce

Il messaggio è testo semplice (gravità e titolo, poi corpo, campi e link se il canale ha «Includi il testo degli eventi»), al massimo 4000 caratteri. Gli errori seguono le regole del notifier:

| Telegram | Esito |
|---|---|
| token rifiutato (401/404), bot bloccato o rimosso (403), chat inesistente | `CONFIGURATION`: nessun retry, un evento nel registro |
| troppe richieste (429), errori del server (5xx), rete | `TRANSIENT`: retry con backoff |
| messaggio rifiutato per il contenuto (altri 400) | `PERMANENT`: scartato, un evento |
| proxy scelta inesistente o non raggiungibile | guasto di proxy (`CONFIGURATION`): mai una connessione diretta al suo posto |

#### Sicurezza e test

- Il token sta nel path dell'URL di Telegram (è la loro API): il modulo non lo mette mai in messaggi d'errore, eventi o log, ma **non attivare il DEBUG di `org.springframework.web.client`**, che stampa gli URL.
- Il bot non riceve nulla: niente webhook, niente polling, nessun endpoint pubblico da proteggere.
- L'invio a un canale è sempre l'invio di dati dell'app a un servizio esterno: attiva «Includi il testo degli eventi» solo se è accettabile.
- Nel tuo host non serve altro che il rendering della pagina (l'archetype lo include con `-DuseTelegram=true`). Per provare un invio senza Telegram punta `app.telegram.api-base-url` a un server finto in-process (default `https://api.telegram.org`); `TelegramHostTest` in `hexa-module-telegram` è il modello.

### OpenSearch (hexa-module-opensearch)

Il canale «OpenSearch»: ogni evento che l'istanza riceve diventa un **documento di log** in un indice di un cluster OpenSearch, in formato [ECS](https://www.elastic.co/guide/en/ecs/current/index.html) 8.x. Si aggiunge con la dipendenza `hexa-module-opensearch` (o `-DuseOpensearch=true` nell'archetype) e non ha nulla da configurare all'avvio né porte da usare nel codice dell'app: i canali si creano da `/crud/notifiers`.

#### Preparare il cluster

hexa **non crea** indici, template né criteri di conservazione: li prepari tu.

1. Un indice (o un **alias di scrittura** con rollover/ISM) con un template minimo: `@timestamp` come `date`, `event.id`, `event.dataset`, `hexa.source`, `labels.*` come `keyword`, `hexa.occurrences` come `long`.
2. Un utente o un token il cui ruolo può **creare documenti** nell'indice (`indices:data/write/index`, `create_index` non serve).

#### Un canale per istanza

Da `/crud/notifiers` → «Nuovo» → OpenSearch:

- **Indirizzo del cluster**: `https://host:9200` (anche con un prefisso di percorso dietro un reverse proxy). Solo http/https, senza utente o parametri; `0.0.0.0` e gli indirizzi link-local (metadata cloud) non sono ammessi, le reti private sì.
- **Indice**: nome dell'indice o dell'alias di scrittura (minuscole, cifre, `.`, `-`, `_`).
- **Autenticazione**: `basic` (utente + password), `bearer` (token nell'intestazione `Authorization`) o `none` (solo in rete fidata). Con le credenziali l'indirizzo deve essere **https**.
- **Password o token**: segreto hexa (tipo `NOTIFIER`, `notifier/<istanza>/secret`), cifrato; non si rilegge mai (in modifica vuoto = invariato).
- **Nome del servizio**: il valore di `service.name` (default `hexa`).
- **Proxy**: vuoto = instradamento normale (regole e default di `/crud/proxies`); altrimenti una proxy HTTP nominata. Una regola con l'etichetta di client `opensearch` vale per i canali che lasciano il campo vuoto.

Il salvataggio non contatta il cluster: usa «Prova invio» per verificare indirizzo, credenziali e permessi.

#### Il documento

Un esempio con «Includi il testo degli eventi» acceso:

```json
{
  "@timestamp": "2026-10-27T09:30:00Z",
  "ecs": {"version": "8.11.0"},
  "message": "Il job è fallito",
  "log": {"level": "error"},
  "event": {"kind": "event", "type": ["info"], "severity": 3, "module": "hexa",
            "dataset": "hexa.jobs", "id": "sys:42:10", "code": "job.failed"},
  "service": {"name": "hexa", "type": "hexa"},
  "url": {"full": "https://app.example/system/events?event=42"},
  "hexa": {"source": "JOBS", "title": "Job (×10)", "occurrences": 10, "repeat": true,
           "notifier": "ops", "origin": "registry", "registry_id": 42},
  "labels": {"job_name": "backup"}
}
```

- `@timestamp` è l'istante dell'**evento**, non della consegna; `event.severity` usa i livelli syslog (INFO 6, WARNING 4, ERROR 3).
- Senza «Includi il testo degli eventi» il documento ha solo gravità, sorgente, occorrenze, id e link: niente `message` dell'evento (resta il titolo), `event.code` né `labels`.
- Il titolo è nella lingua dell'istanza: per cercare in modo stabile usa `event.dataset` e `hexa.source`. `event.category` non è valorizzato.
- `_id` = id di dedupe dell'evento: la consegna è at-least-once, e un documento già presente (`409`) conta come consegnato, senza doppioni.

#### Quando fallisce

| OpenSearch | Esito |
|---|---|
| credenziali rifiutate o ruolo senza permesso (401/403), indice o indirizzo non trovato (404) | `CONFIGURATION`: nessun retry, un evento nel registro |
| troppe richieste (429), errori del server (5xx), rete, timeout | `TRANSIENT`: retry con backoff |
| documento rifiutato (conflitto di mapping, dimensione: altri 4xx) | `PERMANENT`: scartato, un evento |
| proxy scelta inesistente o non raggiungibile | guasto di proxy (`CONFIGURATION`): mai una connessione diretta al suo posto |

#### Sicurezza e test

- La credenziale non esce in log, eventi, HTML o messaggi d'errore, e non si manda in chiaro: con le credenziali si accetta solo https (il certificato del cluster si verifica col truststore della JVM: aggiungi la CA o il self-signed da «Gestione» → «Certificati fidati», vedi [truststore](./truststore.md)).
- L'invio è sempre l'invio di dati dell'app a un servizio esterno: attiva «Includi il testo degli eventi» solo se è accettabile.
- Non supportati: SigV4 (AWS OpenSearch Service), certificato client (mTLS), Bulk API, data stream.
- Per provare un invio senza un cluster punta il canale a un server finto in-process; `OpensearchHostTest` e `FakeOpensearchServer` in `hexa-module-opensearch` sono il modello.

## Interni (per chi modifica hexa)

### Notifiche verso l'esterno (`core.notifier`)

Sottosistema del CORE (nessuna dipendenza, nessuna opzione `-Duse*`): migrazione `V2026_10_22_1000__notifier.sql`. I tipi di canale sono bean `port.in.INotifierType` (modulo o host: dipendono solo dal core); il core non ne implementa nessuno; `core.events` non conosce i canali.
- **Pipeline**: `SystemEventService#store` pubblica `EventOccurredEvent(EventNotice)` dopo il commit (prima occorrenza e ripetizioni a 10/100/1000; un fallimento e' solo loggato). `IAppEvents#publish` idem ma NON scrive nel registro. `EventNotice` si costruisce in UN punto (`EventNotices`): di base gravita', sorgente, occorrenze, `registryId`; `code`/testo/attributi nel `Detail`, redatti con `kernel.TextRedactor`, e escono solo per i canali con `includeText` (la busta si riduce all'ACCODAMENTO: il payload finisce in tabella e nei backup). Mai `details` ne' `subject`.
- **Consegna** (`@Profile("!backup")`): `NotifierDispatcher` (`@EventListener` sincrono, una sola scrittura sul DB, mai rete, mai `ISystemEvents`; flag per thread contro la ricorsione; scarta la sorgente `NOTIFIER` e gli eventi `job-notifier-*`; senza canali abilitati non tocca il DB: cache `NotifierRoutes` invalidata a ogni modifica) scrive una riga in `hx_notifier_delivery` (unica per istanza ed evento) e fa `IJobs#trigger("notifier-delivery")`. `NotifierDeliveryJob` (1 min + avvio, max 20 righe, `SKIP LOCKED`) chiama `send` fuori transazione; `DeliveryPolicy` (puro) per `Kind`: TRANSIENT = backoff `30s,2m,10m,30m,1h,6h` fino a `max-attempts`; PERMANENT/CONFIGURATION = `DEAD` + UN evento; REJECTED = `DEAD` in silenzio. At-least-once: `SENDING` dopo un crash torna in coda (10 min); `PENDING` oltre `max-age-hours` = `EXPIRED` (un backup ripristinato non rispedisce). **Segreti nelle eccezioni**: ogni guasto passa da `fail`, che redige il messaggio e registra un'eccezione NUOVA senza causa (lo stack del registro non porta mai URL o token); un'eccezione non-`NotifierException` e' ridotta al nome della classe. `notifier-history-cleanup` toglie lo storico.
- **Contratto di `send`**: sincrono, timeout proprio <= 10 s (pool da 4 thread dei job), solo `NotifierException`, mai la causa originale, mai `ISystemEvents`, segreti da `NotifierSettings#secret|requireSecret` a ogni invio. Un indirizzo scrivibile dall'utente lo convalida il tipo (SSRF).
- **Istanze e segreti**: `hx_notifier` (id slug <= 20, `config` JSON SENZA segreti; routing: gravita' minima di partenza WARNING, sorgenti, `includeText` spento, lingua). Le sorgenti sono interruttori `sources.<NAME>`: somma dei bean `core.events.port.in.IEventSourceCatalog` (uno per sottosistema/modulo/host, nel suo `adapter.out.*`: un catalogo unico in `events` chiuderebbe un ciclo con `crud` e `tasks`; `NOTIFIER` non si offre); una sorgente salvata che nessun catalogo dichiara piu' resta visibile e selezionata, un nome mai dichiarato e' rifiutato; chi aggiunge un `EventSource` dichiara anche un catalogo (`EventSourceCatalogTest`). Segreti: `ISecrets` tipo gestito `NOTIFIER`, `notifier/<istanza>/<campo>` (in `CoreSecretTypes`: un sottosistema del core non implementa la `port.out` di un altro), cancellati col prefisso con l'istanza. `NotifierTypes` convalida i tipi all'avvio (slug unico, solo TEXT/INT/BOOL/SELECT/SECRET, chiavi <= 20); `NotifierFormBinder` fa per le istanze a runtime cio' che `ModuleConfigService` fa per i moduli (noti solo all'avvio). Il fragment del form NON si chiama `form` (Thymeleaf lo confonde col tag).
- **UI** = DUE CRUD (`core.notifier.adapter.in.crud`, `@Profile("!backup")`, permesso `notifier:manage` per vista e gestione, mai di base): `NotifierCrud` (`/crud/notifiers`; «Prova invio» sincrona, errore redatto nel toast, mai nel registro) e `NotifierDeliveryCrud` (`/crud/notifier-deliveries`, SOLA LETTURA: `creatable()`/`canEdit` falsi; «Riprova» e «Scarta» solo per `DEAD`/`EXPIRED`), collegati da `notifier-links` (`headerFragment`). `/notifiers` e' un redirect permanente (`LegacyNotifiersRedirect`, con `?status=` va alle consegne). Il form dipende dal TIPO (`ICrudDefinition#fields(bean)`): creazione = varianti (tipi registrati; uno solo salta il passo; `creatable()` falso senza tipi); campi `f[<chiave>]` (POJO `NotifierRowDto`: TEXT→`TEXT`, INT→`NUMBER`, BOOL→`SWITCH`, SELECT→`SELECT`, SECRET→`PASSWORD`, vuoto = lascia); sorgenti = `CHECKLIST` (il binder lega solo le opzioni dichiarate: un nome inventato si scarta); validazione di tipo e segreti in `INotifiers` (una `NotifierException` torna nel form come rifiuto atteso, anche `CONFIGURATION`). Persi voluti: `min`/`max` HTML5 degli INT (restano sul server), ultime 4 cifre del segreto, sezione comprimibile delle sorgenti. L'interruttore passa da `saveToggle` → `INotifiers#setEnabled` (non rivalida: un canale invalido o col tipo tolto resta spegnibile; col tipo tolto non si modifica — `canEdit` = tipo noto — ma si spegne e si cancella). `NotifierConfigModule` (scheda «Notifiche»): `base-url` (senza, niente link), `max-attempts`, `max-age-hours`, `history-days`.
- **Test**: `TextRedactorTest`, `EventNoticesTest` (evento "sporco": nessuno stack/subject/token), `SystemEventServiceTest`, `DeliveryPolicyTest`, `NotifierDispatcherTest`, `NotifierHostTest` (host `com.example.corehost`, connector finto: creazione, segreto mai riecheggiato, routing, retry, `DEAD`, anti-ricorsione, cancellazione), `AuthzWebTest` (403 su ogni rotta dei due CRUD, toggle e azioni). Non verificato dal vero: invio verso un servizio vero, Alpine/htmx (dialog in due passi).

### Posta (`hexa-module-mail`)

Primo connector di `core.notifier`. Trasporto Jakarta Mail (`angus-mail`, versione dal BOM di Boot) diretto, NON `spring-boot-starter-mail` (niente `JavaMailSender` ne' `spring.mail.*`); le proprieta' vanno alla `Session`, mai a `System.setProperty` (lo vieta `noClientFactoryCalledOutsideTheProxySeam`).
- **Invio**: sincrono, 4 s connessione / 5 s lettura-scrittura (`send` del notifier vuole <= 10 s). `MailMessage` rifiuta CR/LF in oggetto e indirizzi (`IllegalArgumentException`: errore di programmazione). `MailException` (sorgente `SMTP`, mai la causa del client: porta host e utente): `TRANSIENT` rete/timeout/4xx; `PERMANENT` 5xx; `CONFIGURATION` credenziali, TLS, account assente/disabilitato/senza password, STARTTLS non offerto; `REJECTED` dato non valido. NON scrive nel registro: decide il chiamante. Nessun template: testi gia' tradotti (fuori da una richiesta `Messages` usa la lingua della JVM).
- **Account** (`/crud/mail-accounts`, `mail:manage`, mai di base): `hx_mail_account`, slug immutabile 2-20 (`env` riservato), UN solo predefinito (indice unico parziale su `is_default`): il primo lo diventa, non si toglie ne' disabilita finche' ce ne sono altri, un predefinito disabilitato non esiste. Password = segreto gestito `MAIL_SMTP` (`mail/<slug>/password`, `MailSecretTypes`): mai in tabella, log, eventi o Model; senza chiave di cifratura e' `CONFIGURATION`. `STARTTLS` obbligatorio (password mai in chiaro), `SSL`, `NONE` solo senza credenziali; identita' del server sempre verificata, fiducia = truststore JVM + certificati aggiunti da UI (`MailTrust` su `ITlsTrust`, vedi [truststore](./truststore.md); sostituibile solo nei test): nessun «fidati di tutto». Host non ammessi: sintassi non valida, `0.0.0.0`, link-local `169.254.*` (metadata cloud); reti private SI (relay interni).
- **Ambiente e recupero**: `HX_MAIL_HOST|PORT|SECURITY|USERNAME|PASSWORD|FROM|FROM_NAME|REPLY_TO` (`HxMailEnvironment`): slug `env`, sola lettura, predefinito solo senza un predefinito abilitato nel DB. `HX_MAIL_RESET=true` (o `app.mail.reset`, `MailResetRunner`) cancella account, password e storico e lo scrive nel registro; da togliere dopo l'uso.
- **Prova e storico**: pannello in `fragments/core/mail-accounts :: header` (`MailAccountsPanelAdvice`, lazy; `MailAccountActionsController`: esito nel pannello, mai nel registro); `/mail/log` (voce «Notifiche» del gruppo Monitoraggio: solo le email). `hx_mail_log`: esito, origine, n. destinatari, il primo MASCHERATO (`m***@dominio`), errore redatto, mai oggetto ne' corpo; `mail-history-cleanup` (6 h, `history-days` 30).
- **Canale `email`** (`mail.channel`, dipende solo da `mail.smtp.port.in` e `domain`): campi solo testo (`to`, `account`, `prefix`): le opzioni di una SELECT sono statiche e non seguirebbero gli account creati dopo. `send` converte `MailException` in `NotifierException` con lo stesso `Kind` (un `REJECTED` diventa `CONFIGURATION`, cosi' l'amministratore lo vede) senza causa; HTML con escape, link solo `http(s)`; senza `includeText` solo severita', titolo, link.
- **Limiti voluti**: SMTP NON passa da `core.proxy` (solo HTTP/HTTPS); niente XOAUTH2; nessuna coda propria (outbox del notifier, o un `IJob`); STARTTLS non offerto si riconosce dal TIPO di eccezione (`MessagingException` nudo, senza causa), non dal testo.
- **Test**: `MailAddressesTest`, `MailMessageTest`, `MailServiceTest`, `MailAccountServiceTest` (senza Spring), `JakartaMailTransportTest` (GreenMail; TLS col certificato di `hexa-test-support`), `EmailNotifierTypeTest`, `MailHostTest` (host `com.example.mailhost`: CRUD, password mai riecheggiata, 403 su ogni rotta, prova, storico, impostazioni, notifier → email). Stringhe attese con `TestMessages.italian()`: il filtro di richiesta di Spring azzera il `LocaleContextHolder` dopo la prima chiamata MockMvc. Non verificato dal vero: server SMTP vero (Gmail, Microsoft 365, relay aziendale), Alpine/htmx del pannello di prova.

### Telegram (`hexa-module-telegram`)

Bot che INVIA soltanto (niente webhook/polling/endpoint pubblico) verso chat private. `TelegramNotifierType` (adapter `in`) → `port.in.ITelegramChannel` (`TelegramChannelService`) → `port.out.ITelegramApi` (`TelegramBotClient`, `RestClient`). Nessuna `EventSource` propria: i guasti li registra il core con sorgente `NOTIFIER`.
- **Una chat per istanza** (un elenco farebbe rimandare da un retry anche ai canali gia' raggiunti, e il routing e' per istanza). Campi: `token` (`SECRET` tipo `NOTIFIER`, `notifier/<istanza>/token`), `chat` (SOLO `-?\d+`: `@nome` e' pubblico, rifiutato senza rete), `proxy` (vuoto = instradamento normale, altrimenti id di proxy nominata).
- **Privata = senza username pubblico** (`ChatPrivacy`, pura): `private` sempre accettata; `channel`/`group`/`supergroup` solo senza `username` e `active_usernames`; tipo sconosciuto o risposta incompleta = rifiutata (fail-closed). `PrivateChatGuard` legge `getChat`: al salvataggio senza memoria (`REJECTED` nel form, anche per guasto di rete) e a ogni invio con via libera POSITIVO ricordato 5 min in memoria (chiave istanza+chat, mai il token): chat divenuta pubblica = `CONFIGURATION` (`DEAD`, UN evento), nessun invio. Finestra nota: fino a 5 min.
- **Invio**: `POST /bot<token>/sendMessage`, testo semplice (`NotifierMessage#plainText`, no `parse_mode`), `disable_web_page_preview`, max 4000 car. HTTP → `Kind`: 401/404/403 e 400 «chat not found» = `CONFIGURATION`; 429/5xx/rete = `TRANSIENT`; altri 400 = `PERMANENT`. Mai la causa del client (porta l'URL = token) ne' la `description` di Telegram. Il token e' nel path: il formato si controlla prima di comporlo (un `:` in una variabile di template verrebbe codificato) e il DEBUG di `org.springframework.web.client` lo mostrerebbe.
- **Proxy**: factory dell'etichetta `telegram` (`ProxyClientLabels.TELEGRAM`, 4 s/6 s: il default di Boot ha 120 s di lettura, `send` vuole <= 10 s); scelta per istanza da `IProxyScope#runVia` ([proxy](./proxy.md)): un guasto di proxy nella catena delle cause tiene messaggio e `Kind` (`CONFIGURATION`).
- `app.telegram.api-base-url` (default `https://api.telegram.org`, in codice; per test o Bot API server locale). Non fa: ricevere, comandi, allegati, markdown, risolvere `@nome`.
- **Test**: `ChatPrivacyTest`, `PrivateChatGuardTest`, `TelegramNotifierTypeTest` (API finta), `TelegramBotClientTest` (`FakeTelegramServer`: payload, mappa stati, mai il token), `TelegramHostTest` (host `com.example.telegramhost`: `_variant=telegram` e `f[...]`, token solo nei segreti, chat pubblica e `@nome` rifiutate), `ProxyLabelsTest` (etichetta `telegram`, `runVia`). Non verificato dal vero: un bot e le API Telegram vere. Archetype: `-DuseTelegram=true`.

### OpenSearch (`hexa-module-opensearch`)

Scrive ogni evento come documento di log in un indice di un cluster OpenSearch, in formato ECS 8.x. `OpensearchNotifierType` (adapter `in`, con `EcsDocument` puro) → `port.in.IOpensearchChannel` (`OpensearchChannelService`) → `port.out.IOpensearchApi` (`OpensearchClient`, `RestClient`). Nessuna `EventSource` propria: i guasti li registra il core con sorgente `NOTIFIER`.
- **Una istanza = un indice** (`url`, `index`, `auth` none|basic|bearer, `username`, `secret` = `SECRET` tipo `NOTIFIER`, `service`, `proxy` come Telegram). `OpensearchEndpoint` (domain, puro) porta le regole: solo http/https senza utente, query o frammento; host non ammessi `0.0.0.0` e link-local `169.254.*` (reti private SI); indice `[a-z0-9][a-z0-9._-]{0,254}`; con credenziali SOLO https (la password non esce in chiaro). Nessuna chiamata di rete al salvataggio: la verifica e' «Prova invio». Il segreto non e' mai in `toString`.
- **Invio**: `PUT <url>/<indice>/_create/<id>` con `_id` = id di dedupe della busta (`sys:42`, `sys:42:10`, `app:<uuid>`; la prova usa `test:<istanza>:<ms>`): l'at-least-once dell'outbox non crea doppioni e un `409` vale come consegnato. Stati → `Kind`: 401/403 e 404 = `CONFIGURATION`; 400/413 e altri 4xx = `PERMANENT`; 429/5xx/rete = `TRANSIENT`; guasto di proxy = `CONFIGURATION` col suo messaggio. Mai la causa del client (porta l'URL), mai il corpo della risposta.
- **Formato** (`EcsDocument`): `@timestamp` = istante dell'EVENTO (non della consegna), `ecs.version` 8.11.0, `message` (testo se l'istanza lo ha chiesto, altrimenti il titolo), `log.level`, `event.{kind,type,severity (syslog 6/4/3),module,dataset=hexa.<sorgente>,id,code}`, `service.{name,type}`, `url.full`, `hexa.{source,title,occurrences,repeat,notifier,origin,registry_id}` (fuori da ECS), `labels.*` dagli attributi (chiavi sanificate). Senza `includeText` niente testo, codice ne' attributi. Non imposta `event.category`. hexa non crea indici ne' template (rollover, ISM e mapping sono dell'amministratore del cluster).
- **Core**: `NotifierMessage#notice` porta la busta redatta (`EventNotice`) ai connector strutturati; `null` per la prova di invio. Proxy: etichetta `opensearch` (`ProxyClientLabels.OPENSEARCH`, 4 s/6 s) + `IProxyScope#runVia` per istanza.
- **Limiti voluti**: niente SigV4 (AWS OpenSearch Service), mTLS client, Bulk API, data stream (non permettono l'`_id` idempotente), lettura/ricerca. TLS: truststore JVM, nessun «fidati di tutto».
- **Test**: `EcsDocumentTest`, `OpensearchEndpointTest`, `OpensearchClientTest` (`FakeOpensearchServer`: path, intestazioni, mappa stati, mai il segreto), `OpensearchNotifierTypeTest`, `OpensearchHostTest` (host `com.example.opensearchhost`: segreto mai riecheggiato, https obbligatorio con le credenziali, prova → documento ECS), `ProxyLabelsTest` (etichetta `opensearch`). Non verificato dal vero: un cluster OpenSearch vero (versioni, security plugin, ISM). Archetype: `-DuseOpensearch=true`.
