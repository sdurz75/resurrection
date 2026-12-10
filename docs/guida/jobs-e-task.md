# Job e task

Due modi di eseguire lavoro in background nel core: i **job** (periodici o a evento, senza una persona che li lancia, `core.jobs`) e i **task** (avviati da una persona, con coda, avanzamento, log e artifact, `core.tasks`).

## Uso in un host

### Job in background

Ogni lavoro periodico (un controllo che ripassa ogni ora, una riconciliazione, una pulizia) è un **job**: lo dichiara chi lo scrive, ma lo esegue, lo traccia e lo rende governabile **un solo servizio del core**. Da `/jobs` chi ha il permesso può attivarlo o disattivarlo, cambiarne la cadenza senza riavviare, lanciarlo subito; le esecuzioni riuscite e fallite si consultano da `/crud/job-runs` (link in `/jobs`), un elenco di sola lettura filtrabile per esito. `@Scheduled` non si usa: una regola di architettura lo vieta (nell'host come nei moduli), perché un lavoro schedulato per conto suo sfuggirebbe a tutto questo.

#### Scrivere un job

Un bean che implementa `IJob`: la definizione (id, testi, cadenza) e il lavoro.

```java
@Component
class StaleDraftsJob implements IJob {

    private final DraftService drafts;

    StaleDraftsJob(DraftService drafts) {
        this.drafts = drafts;
    }

    public JobDefinition definition() {
        return JobDefinition.periodic("stale-drafts", "jobs.staleDrafts.title", "jobs.staleDrafts.description", Duration.ofHours(6));
    }

    public void run(JobContext context) {
        int removed = drafts.removeStale();
        context.report(removed + " bozze");
    }
}
```

- `id`: uno slug unico (`[a-z0-9-]`, al massimo 60 caratteri); un duplicato fa fallire l'avvio.
- I testi sono chiavi del bundle del vostro modulo, in entrambe le lingue.
- `JobDefinition.onDemand(...)` dichiara un job senza cadenza (parte solo da un evento o da «Esegui ora»); `.startingUp()` lo fa partire anche all'avvio dell'applicazione.
- Il job gira in nome del sistema, su un thread del pool dei job, mai in parallelo con se stesso.
- Un'eccezione è un'esecuzione **fallita**: il core la scrive negli eventi di sistema, non serve catturarla per registrarla. `context.report(...)` lascia un breve messaggio nello storico.

#### Avviare un job a un evento

`IJobs#trigger("stale-drafts")` chiede un'esecuzione asincrona. Se il job gira già ne accoda una sola (le richieste ravvicinate si accorpano); se l'amministratore lo ha disattivato non succede nulla.

#### Cadenza e abilitazione

Il valore effettivo è, in ordine: la scelta fatta da `/jobs` (salvata), la property `app.jobs.<id>.interval` o `app.jobs.<id>.enabled`, il default della definizione. La cadenza si scrive come `30s`, `5m`, `2h` o `1d`; una cadenza sotto il minimo del job è rifiutata. Se la cadenza scatta mentre l'esecuzione precedente è ancora in corso, la nuova è registrata come «saltata».

#### Permessi, storico e limiti

`jobs:view` vede la pagina, `jobs:manage` attiva, cambia la cadenza ed esegue subito; nessuno dei due è di base. Mentre l'app è in manutenzione (per esempio durante il ripristino di un backup da `/backup`) nessun job parte: le esecuzioni in corso finiscono, le richieste nel frattempo si perdono. Lo storico si ripulisce da solo (`app.jobs.history-days`, 30 giorni): è a sua volta un job. Il pool ha `app.jobs.pool-size` thread (4). Il servizio gira in una sola istanza: con più nodi ogni nodo esegue i suoi job.

### Task avviati da una persona

I task sono un sottosistema di `hexa-core`: ogni app li ha, senza dipendenze da aggiungere né opzioni dell'archetype. Finché l'host non registra almeno un `ITask`, non compaiono né la voce «Attività» del menu, né il riepilogo, né la sezione di `/settings`. Un **task** è un lavoro avviato da una persona (generare, importare, elaborare) che può durare: ha una coda limitata, un avanzamento, un log in tempo reale, lo stop e, a fine corsa, dei file prodotti (gli *artifact*). Per i lavori periodici o a evento, senza una persona che li lancia, si usa invece un [job](#job-in-background). Il core non conosce i task dell'host: ogni bean `ITask` è un tipo di task.

#### Scrivere un task

Un bean che implementa `ITask`: la definizione (id, titolo, limiti, permesso) e il lavoro.

```java
@Component
class ExportCatalogTask implements ITask {

    static final String ID = "export-catalog";

    private final ExportService exports;
    private final Messages messages;

    ExportCatalogTask(ExportService exports, Messages messages) {
        this.exports = exports;
        this.messages = messages;
    }

    public TaskDefinition definition() {
        return new TaskDefinition(ID, "task.exportCatalog.title", 3, 1, Duration.ofMinutes(2), Duration.ofMinutes(30), "catalog:export");
    }

    public void run(ITaskContext ctx, TaskInput input) throws Exception {
        List<Item> items = exports.items(input.get("category", "all"));
        for (int i = 0; i < items.size(); i++) {
            ctx.checkCancelled();
            exports.append(items.get(i));
            ctx.progress(i + 1, items.size());
        }
        ctx.log(messages.get("task.exportCatalog.done"));
    }
}
```

- `TaskDefinition(id, titleKey, maxTickets, maxConcurrent, waitTimeout, runTimeout, requiredPermission)`; `TaskDefinition.of(id, titleKey, permission)` dà valori di partenza ragionevoli (5 ticket, 1 slot, attesa 5 minuti, esecuzione 1 ora). L'id è uno slug `[a-z0-9-]` (al massimo 60 caratteri): un duplicato fa fallire l'avvio.
- `maxTickets` è il numero di esecuzioni vive (in attesa o in corso) di quel tipo **fra tutti gli utenti**; `maxConcurrent` sono gli slot; deve valere `1 <= maxConcurrent <= maxTickets`.
- `requiredPermission` lo dichiara chi registra il task (con un `IPermissionCatalog`, vedi [Autorizzazione](./authz.md)); vuoto = basta un utente riconosciuto.
- `nonCancellable()` rende il task non fermabile: lo stop è rifiutato e il bottone «Ferma» non compare, resta solo il tempo massimo.
- Titolo e testi del log sono chiavi del bundle, risolte con `Messages`, in entrambe le lingue: mai letterali.
- Il task gira **in nome dell'utente che lo ha avviato** (`ICurrentUser`, `IAccess` e `IDataScope` valgono per lui) e nella sua lingua. Un'eccezione è un'esecuzione `FAILURE`: il modulo la scrive negli eventi di sistema, quindi il task **non** la cattura per registrarla.
- `TaskInput` porta parametri come stringhe, salvate in chiaro nello storico: mai segreti.

#### Fermarsi in modo cooperativo

Lo stop e il tempo massimo sono cooperativi: il task deve chiamare `ctx.checkCancelled()` (o leggere `ctx.isCancelled()`) fra i passi. Dopo 10 secondi di grazia il thread viene interrotto; un task che non controlla mai lo stop esce solo con l'interrupt, quindi le attese vanno fatte con chiamate interrompibili. Un task che termina normalmente dopo uno stop è comunque `SUCCESS`.

Esempio di libreria: `hexa-module-ai` registra il task `knowledge-ingest` (permesso `knowledge:use`, parametro `sourceId`) che indicizza una fonte di una base di conoscenza: estrae il testo, lo spezza, calcola gli embedding a batch di 32 con `ctx.checkCancelled()` fra un batch e l'altro e scrive i chunk in una sola transazione; un annullamento lascia la fonte com'era (vedi [ai](./ai.md#basi-di-conoscenza-e-rag-appknowledgeenabled)). Con `app.knowledge.enabled` e `app.knowledge.crawl.enabled` registra anche il task `knowledge-crawl` (permesso `knowledge:crawl`, parametro `sourceId`: visita le pagine di una fonte web con avanzamento «pagine N / massimo M», `ctx.checkCancelled()` fra una pagina e l'altra e notifica finale a chi l'ha avviato) e il job periodico `knowledge-refresh` (ogni ora, governato da `/jobs`), che accoda le fonti web scadute avviando lo stesso task come il proprietario con `IUserScope#runAs`: non scrive niente da solo.

#### Avviare un task

Dal controller dell'host, con la porta `ITasks`:

```java
TaskRunView run = tasks.submit(ExportCatalogTask.ID, TaskInput.of(Map.of("category", category)));
HtmxEvents.addHxTrigger(response, "tasks-changed", "");
```

`submit` controlla il permesso e stacca un ticket (in manutenzione rifiuta con `TaskException`, e le run vive ricevono uno stop come quello dell'utente); se i ticket del tipo sono esauriti rifiuta con `TaskException` (rifiuto atteso, messaggio all'utente, nessun record). Ritorna subito, con la run `QUEUED`. L'evento `tasks-changed` fa ricaricare il riepilogo nell'header. `ITasks` offre anche `stop`, `find`, `recent`, `history`, `log` e `artifacts`, tutti ristretti all'utente corrente (l'amministratore vede tutto; una run altrui è come se non esistesse).

Esiti: `SUCCESS`, `FAILURE`, `EXPIRED` (nessuno slot entro `waitTimeout`), `TIMEOUT` (oltre `runTimeout`), `CANCELED` (stop mentre era in coda: non parte mai), `TERMINATED` (stop in corso), `INTERRUPTED` (rimasta viva al riavvio dell'app).

#### Avanzamento, log e artifact

`ITaskContext` offre `progress(done, total)` (total 0 = non determinato), `progress(percent, messaggio)`, `log(livello, testo)` e `artifact(...)`. Lo stato vivo sta in memoria e arriva al browser in tempo reale; viene salvato nel database ogni 2 secondi e a fine corsa.

Per consegnare un file, il task lo salva con `IImageStorageService` (`restore(nome, stream)` anche per i non-immagine, nome da `StorageNames#newFilename`) e lo dichiara con `TaskArtifactSpec(filename, kind, title, meta)`. A fine corsa, **solo se `SUCCESS`**, gli artifact passano agli `ITaskArtifactHandler` dell'host (SPI facoltativa, più bean: `supports` + `accept`, in nome dell'utente proprietario), che ne crea la propria entità. Senza handler, o se questo fallisce (registrato), l'artifact resta scaricabile dalla dialog dei task, sempre come allegato e solo dal proprietario. La colonna del nome file è già dichiarata al backup dal modulo.

#### Limiti e impostazioni

I numeri della definizione si cambiano da `/settings`, scheda «Attività» (un riquadro per task: ticket, slot, attesa, esecuzione, in secondi; gli slot non superano i ticket) e valgono dalla prossima esecuzione. Gli storici si ripuliscono da soli (`app.tasks.history-days`, 30: è un job).

#### Interfaccia

Il sottosistema si innesta con `ILayoutContributor`: una barra di avanzamento globale nel centro dell'header (vuota senza task vivi), una dialog con elenco delle run, stop, log in diretta e artifact, e lo storico completo su `/tasks` (menu «Gestione»). Per sostituire il riepilogo l'host registra un proprio `ILayoutContributor` a precedenza maggiore per lo slot `headerCenter` (o `app.tasks.header-widget=false`); la dialog si apre comunque lanciando l'evento `tasks-dialog-open` su `window`.

#### Dati e permessi

Le run sono per utente (`owner_key`): quando si accende la multiutenza quelle dell'utente locale passano all'amministratore che la accende; un utente cancellato lascia le sue righe. Permessi: `tasks:view` e `tasks:cancel` (di base: valgono per le proprie run), più `settings:tasks` per le impostazioni. Il modulo gira in una sola istanza (nessun lock fra nodi) e non ha un pool a misura fissa: un thread per run, limitato dai ticket.

#### Provarlo

I test usano thread veri e uno store in memoria (`TaskServiceTest`). Nel progetto `hexa-demo-host` di hexa, `DemoCountTask` è un task di prova da copiare: conta fino a 20 riferendo avanzamento e log.

#### Riferimento API

Le porte sono nel package `com.trenolab.hexa.core.tasks.port.in`: `ITask`, `ITasks`, `ITaskContext`, `ITaskArtifactHandler`.

## Interni (per chi modifica hexa)

### Job in background (`core.jobs`)

UN solo servizio esegue, traccia e governa ogni lavoro periodico o a evento: moduli e host non schedulano da soli. **`@Scheduled` e `@EnableScheduling` sono vietati** (`nothingSchedulesOutsideTheJobsService` in `ArchitectureTest`, `noScheduledOutsideTheJobsService` in `HexaArchitectureRules`, quindi anche per gli host; `ExecutionConfig` abilita solo `@Async`). Fuori dai job, di proposito: le CODE con backoff proprio (`WebDavUploadQueue`) e i thread che servono un'operazione in corso.
- **SPI** `port.in.IJob` (id duplicato = avvio fallito): `JobDefinition(id [a-z0-9-]{1,60}, titleKey, descriptionKey, defaultInterval|null, minInterval, defaultEnabled, runOnStartup)`. Un'eccezione = run `FAILED`, registrata dal core con `ISystemEvents#record(CoreEventSource.JOBS, "job-<id>", e, id)`: il job NON cattura per registrare.
- **Chi lancia**: `IJobs#trigger` (ignorato se disattivato) e `IJobAdmin` (UI; `runNow` anche se disattivato; i permessi li controlla il chiamante). `JobException` = rifiuto atteso (niente registro).
- **Esecuzione** (`JobService`, `@Profile("!backup")`: nel profilo `backup` non gira niente): pool PROPRIO (`SpringJobScheduler`, `app.jobs.pool-size` 4; non e' un bean `TaskScheduler`), fixed-delay rischedulato a ogni modifica, run in `IUserScope#runAs(AuthUser.SYSTEM)`, UN'esecuzione per volta per job: un tick con la run in corso e' `SKIPPED` (registrato), un evento o un «Esegui ora» si accorpano in UNA run successiva. All'avvio (`ApplicationReadyEvent`) le run `RUNNING` diventano `INTERRUPTED` e i job `runOnStartup` partono (async). Una sola istanza: nessun lock fra nodi.
- **Valore effettivo** = override (`hx_job_state`) → property `app.jobs.<id>.enabled|interval` → default della definizione. Le property storiche (`app.secrets.expiry-check-*`, `app.search.reindex-interval`) alimentano i default; `app.search.enabled=false` / `app.secrets.expiry-check-enabled=false` tolgono proprio il bean. Cadenza `30s|5m|2h|1d` (`JobIntervals`), sotto `minInterval` = rifiuto.
- **Dati**: `hx_job_state`, `hx_job_run`, nessuna FK; retention = job `jobs-history-cleanup` (`app.jobs.history-days`, 30).
- **UI** `/jobs`: `#jobs-content` si aggiorna con `${pollInterval}` e salta finche' un campo ha il fuoco (`window.hexaJobsIdle()`). **Esecuzioni** = CRUD di SOLA LETTURA `/crud/job-runs` (`JobRunsCrud`, come `NotifierDeliveryCrud`; `headerFragment` `jobs :: toJobs`), permesso `jobs:view`; filtro `scope=active` (senza, compaiono anche le run dei job disattivati). Un CRUD non fa polling. `jobs:view`/`jobs:manage` mai di base; `JobsController` e `JobsLayoutContributor` sono `@Profile("!backup")`.
- **Job oggi**: `secrets-expiry`, `jobs-history-cleanup`, `storage-local-migration` (solo avvio/manuale, se `storage.migration.from-local.enabled`), in hexa-module-ai `search-reindex` (`ArchiveReindexJob`: `IArchiveIndex#reindexAsync` = `IJobs#trigger`, `reindexNow` = `IJobAdmin#runNow`; `reconcile()` registra da se' gli errori per documento, quindi la run resta `SUCCESS`).
- **Test**: `JobServiceTest` (senza Spring: precedenza, minimo, single-flight, accorpamento, disabilitazione, fallimento), `JobsHostTest` (`com.example.corehost`), `SecretExpiryJobTest`; 403 del CRUD in `AuthzWebTest`; `BackupProfileContextTest` verifica che nel profilo `backup` nessun bean schedula.

### Task (`core.tasks`)

Sottosistema del CORE (migrazione `V2026_10_16_1200__tasks`). Si innesta con `ILayoutContributor` (`headerCenter`, `bodyEnd`), `IPermissionCatalog`, `IConfigModule`, `IJob`, `IBlobReferences`. Voce «Attivita'», riepilogo, dialog e sezione di `/settings` compaiono SOLO con almeno un `ITask` (`IConfigModule#available`).
- **Limiti**: `TasksConfigModule` (campi `t-<id>-tickets|slots|wait|run`, secondi, slot <= ticket; `SettingsTaskLimits`/`ITaskLimits`; valgono dalla prossima esecuzione). `TaskDefinition#nonCancellable()`: `TaskService#stop` risponde `REJECTED`, resta il solo `runTimeout`.
- **Ciclo** (`ITasks#submit`, `TaskService`): (1) TICKET: run vive del tipo gia' `maxTickets` = `TaskException` (`REJECTED`, nessun record); (2) un thread dedicato attende uno slot (`Semaphore` equo) al piu' `waitTimeout`, poi `EXPIRED`; (3) esegue IN NOME dell'utente (`IUserScope#runAs`, lingua catturata) con timer `runTimeout` = `TIMEOUT`. `FAILURE`: l'eccezione va a `ISystemEvents#record(TasksEventSource.TASKS, "task-<id>", e, runId)`, il task NON cattura per registrare. `CANCELED` = stop da `QUEUED` (non parte mai), `TERMINATED` = stop da `RUNNING`, `INTERRUPTED` = viva al riavvio (`TaskLifecycle`).
- **Stop cooperativo** (`isCancelled/checkCancelled`, `TaskCancelledException`), dopo 10 s di grazia interrupt del thread; un task che non controlla esce solo con l'interrupt; uscita normale dopo lo stop = `SUCCESS`. Niente pool a misura fissa (le attese lo affamerebbero): un thread per run, limitati dai ticket. Una sola istanza. Pulizia: `app.tasks.history-days` (30), job `tasks-history-cleanup`.
- **Contesto**: stato vivo in memoria (`TaskRunState`: `subscribe(fromSeq, ...)` atomico, come `ChatTurnState`), nello store a batch ogni 2 s e a fine run. Testi del log dal bundle, mai letterali.
- **Dati** (`JdbcTaskStore`, nessuna entita'): `hx_tasks_run`, `hx_tasks_log` (cascade), `hx_tasks_artifact` (cascade; `filename` e' un binario di storage, dichiarato a `IBlobReferences`). Per utente: `owner_key` = `IDataScope#ownerKey`, letture con `restrictedTo()`, run altrui = 404; `MultiUserEnabledEvent` passa le `local` all'amministratore; un utente cancellato lascia le righe. Permessi `tasks:view`, `tasks:cancel` (di base: i PROPRI; l'amministratore tutti); impostazioni = `settings:tasks`.
- **Artifact**: il task salva con `IImageStorageService` (`restore`, nome da `StorageNames#newFilename`) e dichiara il nome. Solo a run `SUCCESS` passano agli `ITaskArtifactHandler` (SPI facoltativa: `supports` + `accept`, in nome del proprietario); senza handler, o se fallisce (registrato), restano scaricabili da `GET /tasks/artifacts/{id}/download` (controllo di proprieta', sempre `attachment` + `nosniff`, mai `/images/**`). Il modulo NON implementa `IGallerySource` (e' una sola per applicazione, dell'host).
- **UI**: riepilogo (`tasks-summary :: container`) nello slot `headerCenter`, DEFAULT del modulo, ricaricato da `GET /tasks/summary` al load, ogni `${pollInterval}` e su `tasks-changed`; la barra e' `tasks-summary :: bar` (contenitore `relative overflow-hidden rounded-full` + `<span>` assoluto con `:style` sul binding Alpine `progress`, valore da `data-percent`; non determinata = 33% che pulsa). Il clic lancia `tasks-dialog-open` su `window`; la dialog (`tasks-dialog :: dialog`, via `bodyEnd`, `modal :: dialog`) si ricarica da `GET /tasks/list` a dialog aperta. Il pannello del log sta FUORI dall'elenco (un refresh non lo cancella) e segue `GET /tasks/{id}/log/stream` (`SseEmitter` DEDICATO, eventi `line`/`done`, riprende da `offset`/`Last-Event-ID`, mai `/events`; Alpine `taskLog`). Override: `ILayoutContributor` a precedenza maggiore per `headerCenter` (anche `""`) o `app.tasks.header-widget=false`. Il fragment del riepilogo NON si chiama `body`: Thymeleaf lo confonderebbe col tag.
- **Test**: `TaskServiceTest` (senza Spring, thread veri, store in memoria: ticket, `EXPIRED`, `TIMEOUT`, `CANCELED` vs `TERMINATED`, `FAILURE`, artifact solo a run riuscita); `DemoTasksRenderingTest` in `hexa-demo-host` (task di prova `DemoCountTask`); `HeaderCenterSlotTest` nel core. Non verificato dal vero: Alpine/htmx nel browser (timer di refresh della dialog (`watchOpen`), `taskLog`), SSE dietro reverse proxy.
