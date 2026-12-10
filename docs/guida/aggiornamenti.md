# Aggiornamenti per gli host

Cosa deve fare un host quando alza `hexa.version`. Le voci vanno dalla più recente alla più vecchia, e per ognuna c'è:
- cosa cambia;
- come capire se l'host è toccato;
- i passi da seguire;
- come verificare.

Chi lavora su un host (persona o agente) legge le voci successive alla versione da cui parte **prima** di cambiare `hexa.version`. Quando una modifica di hexa chiede qualcosa agli host, chi la fa aggiunge una voce qui.

## 0.9.0: nuovo layout (colonna laterale, menu account, `/manage`, icone Lucide)

**Cosa cambia.** La navigazione di default è una colonna a sinistra da 1024 px (in fondo il menu account, in alto una barra sottile con la campanella); sotto i 1024 px resta app bar, ☰ e, su mobile, la barra in basso. Il menu account c'è sempre (impostazioni, eventi, `status-extras`, tema, lingua, versione) e la barra fissa in basso con la versione non esiste più. «Gestione» è la pagina `/manage` con un riquadro per gruppo, non più un menu a tendina. Le icone sono Lucide (https://lucide.dev/icons); i vecchi nomi (`home`, `chat`, `book`…) funzionano ancora.

**Come capire se l'host è toccato.** Sempre, se ha `fragments/app/nav.html`; inoltre se chiama `button :: navToggle`, `slideover :: drawer`, `button :: accountToggle`, se ha un `ILayoutContributor` che mostra l'utente, o test che cercano stringhe dell'HTML del layout.

**Passi.**
1. `hexa.version` a `0.9.0-SNAPSHOT`. Per tenere la barra in alto: `app.layout.nav: top` in `application.yml`; altrimenti nessuna chiave.
2. In `nav.html` il menu «Gestione» (`navMenu(... header.menu.manage ...)`) diventa `<a th:replace="~{fragments/core/header :: navManageLink}">Gestione</a>`; `navManage` resta, con le voci dell'host seguite da `header :: navSystemCore` (la pagina `/manage` lo mostra nel riquadro «Applicazione»).
3. Le voci passano da `navLink(path, text)` a `navItem(path, text, icon)` (nome Lucide). Gruppi di sottovoci: `navGroup(label, icon, items, inline)` o `navMenu` senza icona. La voce della pagina aperta si evidenzia da sola: via gli `aria-current` scritti a mano.
4. Ricerca: con la colonna laterale la lente di `app.layout.search-path` non compare; se era l'unico accesso, «Ricerca» va fra le voci mostrate con `inline=true`.
5. Firme cambiate: `button :: navToggle(open, title, visibility)` (era `(open, content, title)`), `slideover :: drawer(wide, body)` (era `(persistent, body)`), `button :: accountToggle(title, visibility)` (era `(title)`).
6. Versione in basso: `app.layout.footer` ora vale `false`; `true` la riattiva.
7. OAuth2: avatar ed «Esci» stanno nel menu account; un `ILayoutContributor` che mostra l'utente usa gli slot `accountIdentity(request)` (contenuto del bottone) e `accountMenu(request)` (voci in testa al menu).
8. Test che cercano stringhe nell'HTML: vecchia barra di stato (`hidden rounded-t-2xl md:inset-x-auto`, footer `max-md:hidden fixed inset-x-0 bottom-0 z-30 …`), assenza di `id="header-drawer"` (ora c'è sempre con la colonna), una voce di Gestione nella Home (ora è in `/manage`), un'icona tramite il tracciato SVG (ora `<use href="…/lucide.svg?v=0.460.0#nome">`).

**Verificare.** `mvn test`; a 1280 px la colonna mostra voci con icona e pagina aperta evidenziata, il bottone in fondo apre il menu account; «Gestione» porta a `/manage`; a 375 px barra in basso e menu account come prima. Le griglie a colonne fisse (`lg:grid-cols-3`) possono risultare strette accanto alla colonna: meglio `grid-cols-[repeat(auto-fill,minmax(min(100%,16rem),1fr))]`.

## 0.8.0: backup e ripristino da `/backup`, modalità manutenzione

**Cosa cambia.** Il core ha una pagina **Gestione → Backup** (`/backup`) per scaricare un backup completo e ripristinarne uno senza entrare nel container, e una **modalità manutenzione** (`IMaintenance`) che il ripristino usa. In dettaglio:
- **Due permessi nuovi**, mai di base: `backup:export` e `backup:import`. L'amministratore li ha già; agli altri ruoli vanno dati a mano, se serve.
- **Una variabile nuova**: `HX_BACKUP_DIR` (default `./data/backup`), la cartella di lavoro dei backup fatti dalla pagina. Sta fuori dallo storage dei binari.
- **Il ripristino finisce con un riavvio controllato**: il processo esce con il codice `3`. Senza una restart policy l'app resta spenta dopo il ripristino.
- **L'archivio caricato è il corpo grezzo della richiesta**, fino a `app.backup.max-upload-size` (default `20GB`): un reverse proxy con un limite più basso lo rifiuta.
- **In manutenzione un filtro risponde a ogni richiesta** prima di Spring Security, dei permessi e del PIN, e job, task e risposte della chat si fermano.
- **Una SPI nuova**: `IMaintenanceParticipant`. La implementa solo chi ha thread propri che scrivono nel database.
- I servizi del backup (`IBackupExport`, `IBackupImport`) ora esistono anche fuori dal profilo `backup`. I comandi del jar non cambiano.

**L'host è toccato se** vale almeno una di queste condizioni:
- gira in un container o sotto un supervisore (quasi sempre): serve la restart policy e un volume per `HX_BACKUP_DIR`;
- ha un reverse proxy davanti all'app;
- ha thread propri (non `IJob` né `ITask`) che scrivono nel database;
- il suo `.env.example` elenca le variabili (il `ConfigPolicyTest` dell'archetype chiede le variabili lette dalle librerie che l'host documenta).

**Passi:**
1. Nel compose (o nell'unità systemd) dell'app: `restart: unless-stopped` (o `on-failure`, o `Restart=on-failure`). Il `compose.yaml` dell'archetype avvia solo PostgreSQL: la policy va nel deploy dell'app.
2. In un container, monta `HX_BACKUP_DIR` su un volume, come `HX_STORAGE_IMAGES_DIR` e `HX_SESSIONS_DIR`. Aggiungi `#HX_BACKUP_DIR=./data/backup` al `.env.example` accanto alle altre cartelle dei dati.
3. Nel reverse proxy, alza il limite delle richieste almeno per `/backup/restore/upload` (`client_max_body_size 20g;` in nginx), il timeout di lettura e, su quel percorso, `proxy_request_buffering off;` (altrimenti nginx scrive tutto l'archivio su disco prima di passarlo).
4. Se l'host ha thread propri che scrivono nel database, implementa `IMaintenanceParticipant`: fermali su `onEnter`, rispondi `quiet()` quando hanno finito, ripartono su `onExit` (esempio in [manutenzione](./manutenzione.md#thread-propri-dellhost-imaintenanceparticipant)).
5. Se l'host aveva un modo proprio di esportare (per esempio un endpoint che lancia `java -jar app.jar export` in un processo figlio), può appoggiarsi a `IBackupExports` o toglierlo.

**Verifica:**
- `mvn test` dell'host passa (architettura e `ConfigPolicyTest` compresi);
- con un utente amministratore, **Gestione → Backup** crea un backup scaricabile;
- in un ambiente di prova, un ripristino dalla pagina porta l'app in manutenzione, la riavvia e il registro eventi mostra «Backup ripristinato».

Dettagli: [storage-segreti-backup](./storage-segreti-backup.md#backup-e-ripristino-dalla-ui-backup).

## 0.8.0: ricerca web agnostica, Tavily in un modulo a parte

**Cosa cambia.** `hexa-module-ai` non contiene più Tavily. La ricerca web dell'assistente (tool `searchWeb`, toolkit `web`) usa un fornitore qualunque attraverso la SPI `IWebSearchProvider`. Tavily è ora il modulo opzionale `hexa-module-tavily`. In dettaglio:
- **Senza fornitore il tool sparisce**, senza errori all'avvio: il modello non vede `searchWeb` né la sezione `deep-chat.section.web` del prompt. `IWebSearch#available()` è falso e `IWebSearch#search` lancia `WebSearchUnavailableException` (`CONFIGURATION`).
- **La variabile si rinomina**: `HX_AI_TAVILY_API_KEY` diventa `HX_TAVILY_API_KEY`. Il vecchio nome non è più letto.
- **Il blocco `tavily:` è uscito da `ai.yml`**. Restano valide le proprietà `tavily.country`, `tavily.language` e `tavily.base-url` nell'`application.yml` dell'host.
- **La porta in uscita `IWebSearchGateway` non esiste più**. Al suo posto c'è `IWebSearchProvider`, in `com.trenolab.hexa.ai.chat.port.in`.
- **L'etichetta della sorgente eventi `WEB_SEARCH` è ora «Ricerca web»**, senza «(Tavily)».

**L'host è toccato se** vale almeno una di queste condizioni:
- usa `hexa-module-ai` e vuole la ricerca web nella chat;
- un suo job o servizio usa `IWebSearch`;
- `HX_AI_TAVILY_API_KEY` compare nel `.env`, nel `.env.example`, in `application.yml`, nel deploy (compose, segreti della CI) o in `CLAUDE.md`;
- implementa o cita `IWebSearchGateway`.

Per trovare le occorrenze: `grep -rn "HX_AI_TAVILY_API_KEY\|IWebSearch\|tavily" --exclude-dir=target .`

**Passi per tenere Tavily:**
1. Aggiungi la dipendenza `hexa-module-tavily` accanto a `hexa-module-ai`, senza versione (arriva da `hexa-bom`).
2. In `src/main/resources/META-INF/spring-devtools.properties` aggiungi la riga `restart.include.hexa-module-tavily=/hexa-module-tavily-[\\w\\d.\\-]+\\.jar`. Senza, `spring-boot:run` non trova i bean del modulo.
3. Rinomina `HX_AI_TAVILY_API_KEY` in `HX_TAVILY_API_KEY` ovunque compaia: `.env`, `.env.example`, commenti di `application.yml`, `CLAUDE.md`, compose, segreti del deploy.
4. Se `application.yml` ha un blocco `tavily:`, lascia solo `country`, `language` e `base-url`. Una riga `api-key: ${HX_AI_TAVILY_API_KEY:}` va tolta: la chiave la legge il modulo da `HX_TAVILY_API_KEY`.
5. Nei test che fissavano `tavily.api-key=` (per esempio un test del profilo `backup`), scrivi invece `HX_TAVILY_API_KEY=`.

**Se l'host non vuole la ricerca web:** non serve aggiungere niente. Togli le righe Tavily da `.env.example` e `CLAUDE.md`, perché nessuno le legge più (il `ConfigPolicyTest` dell'archetype rifiuta le variabili che nessuno legge). Un job che usa `IWebSearch` deve controllare `available()` oppure gestire `WebSearchUnavailableException` (registrandola con `ISystemEvents#record`, come ogni errore remoto).

**Se l'host vuole un altro fornitore:** implementa `IWebSearchProvider` in un adapter dell'host. Il contratto è nel javadoc della SPI e in [ai](./ai.md), «Ricerca web»; deve esserci al massimo un fornitore. Un bean dell'host è visto da `@ConditionalOnBean` senza accorgimenti.

**Verifica:**
- `mvn test` dell'host passa, compresi `ConfigPolicyTest` e l'architettura;
- con la dipendenza, nel contesto c'è un bean `IWebSearchProvider` e il toolkit `web` è fra gli `IChatToolkit`;
- avviando l'app con `HX_TAVILY_API_KEY` impostata, la chat cerca sul web; senza chiave, il registro eventi mostra «La ricerca web non è configurata: imposta HX_TAVILY_API_KEY».

Dettagli del modulo: [tavily](./tavily.md).
