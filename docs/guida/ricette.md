# Ricette

Liste di controllo per le modifiche più frequenti.

## Uso in un host

### Una nuova pagina o feature

1. Disegnare prima le porte (tipi di dominio, mai tipi web o Spring Data), poi gli adapter; copiare la slice `example/`.
2. Controller in `adapter/in/web` che parla solo con porte `in`, template in `templates/app/` col layout del core.
3. Voce in `fragments/app/nav.html` e breadcrumbs.
4. Aggiornamento parziale: un fragment in `fragments/app/`, restituito se la richiesta è htmx.
5. Testi in entrambi i bundle; bottoni, select e campi di testo (`clear-field`) con i componenti.
6. `mvn test` verde, `ArchitectureTest` compreso.
7. Aggiornare il manuale (`manual/it/01-uso/` nell'host) se cambia ciò che l'utente vede o fa.

### Un'entity

Una nuova migrazione in `db/migration/app` (vedi [storage-segreti-backup](./storage-segreti-backup.md)). Se tiene dei file nello storage, dichiararli con `IBlobReferences`.

### Un servizio remoto

Vedi [convenzioni-web](./convenzioni-web.md): sorgente di eventi, eccezione, client con `remote.call(...)`, registrazione dell'errore dove lo si gestisce.

### Uno strumento della chat o una fonte ricercabile

Con hexa-module-ai: [ai](./ai.md) (chat, strumenti, ricerca e crediti).

### Lavoro in background e backup

- Un lavoro periodico o a evento è un `IJob`, uno avviato da una persona un `ITask` ([jobs-e-task](./jobs-e-task.md)): in manutenzione si fermano da soli.
- Un thread proprio che scrive nel database implementa `IMaintenanceParticipant` ([manutenzione](./manutenzione.md)), altrimenti un ripristino da `/backup` gli svuota le tabelle sotto i piedi.
- Una colonna con il nome di un binario va dichiarata a `IBlobReferences`, altrimenti il backup la lascia fuori ([storage-segreti-backup](./storage-segreti-backup.md#backup)).
- Deploy: restart policy, volumi per `HX_STORAGE_IMAGES_DIR`, `HX_SESSIONS_DIR` e `HX_BACKUP_DIR`, reverse proxy che lascia passare l'archivio caricato ([aggiornamenti](./aggiornamenti.md)).

### Un permesso e un controller protetto

Dichiarare il permesso con un bean `IPermissionCatalog`, le etichette `authz.permission.<id>` e `authz.area.<area>` in entrambe le lingue, annotare il controller con `@RequiresPermission(permission = "...")` e nascondere le voci con `${@access.can('...')}` (vedi [authz](./authz.md)).

### Un elenco di amministrazione (CRUD)

Un bean `ICrudDefinition<T>` (rotte fisse `/crud/{id}`: lista paginata, form nel dialog); `T` è un DTO con `jakarta.validation`, anche diverso dall'entity (la conversione sta in `find`, `save`, `page`, `delete`). I vincoli valgono sul server e, tradotti in HTML5, sul client. Controller, template e fragment non si scrivono: il permesso della definizione è l'unico cancello. Tutto ciò che segue è facoltativo (metodi `default`):

- **Hook**: bean `ICrudLifecycle<T>` con `supports(crudId)`: `beforeBind`, `onNew`, `onLoad`, `beforeValidate`, `afterValidate` (unicità, controlli fra campi), `beforeSave`, `afterSave` (stessa transazione), `afterCommit`, `beforeDelete`, `afterDelete`, `onError`. Un `CrudException` vieta e torna nel form; un guasto vero si registra con il toast.
- **Campi** (`CrudField`): `mode` (`createOnly()`/`editOnly()`), tipi `PASSWORD` (sola scrittura, vuoto = invariato in modifica) e `CHECKLIST` (proprietà `Collection` del POJO), `withStep("0.1")` per i decimali (POJO con `BigDecimal`, non `Double`), `withHelp(chiave)`, `withSearch()` per una `SELECT` con la ricerca per testo (elenchi lunghi). Gruppi di validazione `OnCreate`/`OnUpdate`. `fields(bean)` per campi che dipendono dalla riga; `readOnly(...)` per riga.
- **Colonne del form**: da `md` in su i campi si dispongono su più colonne e il dialog si allarga (≤4 campi compatti = 1, ≤10 = 2, oltre = 3 da `lg`; `TEXTAREA` e `CHECKLIST` non contano e occupano tutta la riga, ma una checklist con più di 6 opzioni porta ad almeno 2 colonne e dispone le opzioni su più colonne); sotto `md` sempre una colonna. `formColumns()` (`1..3`) lo forza; `0` (default) = automatico.
- **Righe**: `canEdit/canDelete(bean)` (il server nega: 403 o `crud.error.rowLocked`), `richCells` (`CrudCell`: testo, `code`, `badge(s)`, `chips`, `toggle` che salva al cambio con `saveToggle`), `rowActions` + `perform` (azioni con conferma e toast), `filters()` (chip sopra la tabella; `CrudFilter.text(nome, etichetta)` = campo di ricerca il cui testo arriva in `CrudQuery#filter(nome)`; nomi riservati `page`, `sort`, `dir`, `tab`), `sortable()` (default `true`: le intestazioni ordinano sul testo mostrato leggendo TUTTE le righe; `false` per elenchi enormi), `sortableInStore()` (`true` se `page(query)` onora `query.sort()` con un ORDER BY su colonne note: una sola pagina letta, per elenchi che crescono) e `sortableColumns()` (indici ordinabili, vuoto = tutte), `deleteConfirmKey()`, `itemKey()`, `notices()`, `headerFragment()` (senza parametri, dati dal model), `rejection(...)` per trasformare un'eccezione di dominio in un rifiuto atteso.
- **Aspetto della tabella**: `tableStyle()` (`CrudTableStyle.DEFAULT.withHover(true).withDividers(false)`: zebra, evidenza al passaggio, celle basse, niente linee fra le righe; di default un CRUD e' gia' compatto e a zebra con le linee, `CrudTableStyle.PLAIN` torna alla tabella semplice) e `rowDetail(bean)` (testo che si apre sotto la riga con un chevron: note, errori lunghi). Una tabella costruita a mano con `TableView` ha le stesse opzioni (`withStyle`, `TableRow#withDetail`): vedi [catalogo-fragment](./catalogo-fragment.md).
- **Creazione**: `createVariants()` + `newInstance(variant)` (un passo per scegliere il tipo), `creatable()`.
- **Modifica in linea**: `editMode()` (`FORM|INLINE|BOTH`) e `inlineColumns()`; solo da `md` in su (sotto si usa il dialog); campi `TEXT|NUMBER|EMAIL|DATE|SELECT|SWITCH`.
- **Più CRUD in una pagina**: bean `ICrudPage` (`id()`, `titleKey()`, `crudIds()`; `tabbed()` = una scheda per CRUD invece delle sezioni impilate); un salvataggio riuscito emette `crud-changed` (valore = id del CRUD).
- Un `save` che gira nella transazione del CRUD non può rileggere con `IModuleSettings` (la cache si svuota a commit avvenuto): restituite il POJO salvato.

### Una sezione di Impostazioni

Un bean `IConfigModule` con i campi e i testi nel bundle del modulo; i valori si leggono a ogni uso da `IModuleSettings` (vedi [estensioni-e-configurazione](./estensioni-e-configurazione.md)).

### Un modulo riusabile

Vedi [architettura](./architettura.md#estendere-hexa). Variabili, comandi del jar e recupero: [riferimento](./riferimento.md).

### Togliere l'esempio

Cancellare la slice `example/` con la sua migrazione, la pagina e il fragment, la voce di menu, le chiavi di bundle, i test e la pagina `01-esempio.md` del manuale. Questa guida (`docs/guida/`) si può tenere, modificare o cancellare: non è collegata al manuale dell'app.

### Riferimento API

Indice delle porte pubbliche: `docs/API.md`.
