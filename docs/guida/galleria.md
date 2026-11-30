# Galleria

La pagina `/gallery` e' del core (`core.gallery`); i dati sono dell'host, che implementa `IGallerySource`.

## Uso in un host

Il core ha una **galleria** pronta: la pagina `/gallery` con una griglia di miniature a scroll infinito, schede, filtri, ingrandimento a schermo intero, preferiti, selezione e cancellazione in blocco e aggiornamento in tempo reale. Non conosce i vostri dati: li dice la vostra app implementando una sola interfaccia, `IGallerySource`.

### Che cosa fa il core e che cosa fate voi

Il core disegna la pagina (titolo, briciole, schede, filtri, griglia, lightbox, barra di selezione, stati vuoti) e risponde alle azioni (`POST /gallery/favourite`, `POST /gallery/delete-selected-files`). Voi decidete cosa mostrare: le voci di una pagina, le schede, i filtri, i testi, il permesso, e cosa succede quando si mette una stella o si cancella.

Senza un bean `IGallerySource` la galleria non esiste: `/gallery` risponde 404 e non compare nessuna voce. Con due bean l'avvio fallisce: gli indirizzi sono fissi, una galleria per applicazione.

### L'interfaccia minima

Servono tre cose: il titolo, il permesso per vedere e la pagina di voci.

```java
@Component
class PhotoGallerySource implements IGallerySource {

    public String titleKey() { return "gallery.title"; }
    public String viewPermission() { return "photos:view"; }

    public Paged<GalleryEntry> page(GalleryQuery query) {
        Page<Photo> photos = repository.findAll(PageRequest.of(query.pageIndex(), query.pageSize()));
        return new Paged<>(photos.map(this::entry).toList(), query.pageIndex(), query.pageSize(), photos.getTotalElements());
    }
}
```

Ogni voce è un `GalleryEntry`: una chiave opaca `ref` (la galleria la rimanda a voi così com'è), il path del file (`mediaPath`, radice dell'app, senza context path), il tipo (`IMAGE` o `VIDEO`), una didascalia, una data, il path del dettaglio e se è un preferito. Il permesso va dichiarato con `IPermissionCatalog` come ogni altro.

### Le parti facoltative

Tutte con un default, così un host minimo implementa due o tre metodi:

- `tabs()`: le schede (`GalleryTab`: id, chiave del testo, se è selezionabile, se un cambio di stella ricarica la lista). Con una sola scheda il controllo non compare. Il parametro è `tab`.
- `filters()`: i filtri (`GalleryFilter.select` a scelta, `GalleryFilter.text` con i suggerimenti di `suggestions(nome)`). Ogni filtro è un parametro con il suo nome.
- `normalize(query)`: sistema i valori prima della ricerca (testi liberi, alias di vecchi indirizzi). Scheda e filtri a scelta sono già riportati a valori dichiarati.
- `emptyState(query)`: il messaggio, con un invito ad agire, a lista vuota.
- `labels()`: le chiavi dei testi che nominano il contenuto («Seleziona questa immagine», la conferma di cancellazione); quelle non indicate usano i testi neutri del core (`gallery.ui.*`).
- `headerFragment()`: un fragment senza parametri per le azioni a destra del titolo.
- `supportsFavourites()` con `setFavourite(ref, preferito)`: la stella su ogni card.
- `supportsDelete()` con `delete(refs)`: selezione e cancellazione in blocco. `managePermission()` è il permesso delle scritture (di default quello di `viewPermission()`).

La sorgente gira nella richiesta dell'utente: la proprietà dei dati (`IDataScope`) e la lingua valgono come nei vostri controller. Le chiavi dei messaggi stanno nel vostro bundle, in entrambe le lingue.

### Contratto web fisso

`GET /gallery` ha tre risposte (pagina intera, solo contenuto con `HX-Request`, sole card con `more=true` per lo scroll infinito; parametri `tab`, uno per filtro, `page`). Il controller è `@AnyUser` e i permessi li controlla il servizio con `IAccess`: gli id sono i vostri, il core non ne dichiara. Il contenitore è `#gallery-content` e la pagina porta `data-pull-refresh` (evento `refresh-list`, vedi [PWA](./pwa-dbconsole.md)). `POST /gallery/favourite` riceve lo stato NUOVO; con `refresh` risponde `HX-Trigger: gallery-update`.

### Aggiornamento in tempo reale

Quando i dati cambiano dite alla galleria di ricaricarsi con `IGalleryNotifier#changed(Audience)`, di norma da un listener di un vostro evento di dominio e con il proprietario dei dati come destinatario. L'evento SSE è `gallery-update`: elencatelo in `app.push.client-events` (e in `reconnect-events`). Mentre la selezione è accesa il ricaricamento è sospeso.

### La stessa griglia altrove

Per mostrare la stessa griglia in un popover o in un pannello della vostra app costruite un `GalleryGrid` (`GalleryGrid.of(voci, urlPaginaSuccessiva)` e i metodi `with...`) e rendete i fragment del core: `gallery :: gridOrEmpty(grid, emptyMessage)` per la prima pagina e `gallery :: cards(grid)` per quelle aggiunte dallo scroll infinito. Un fragment con parametri restituito come vista diretta richiede parametri nominati. Se la griglia sta in un contenitore con scroll proprio usate `inScrollContainer()`. Per la gallery contestuale della chat il contenitore previsto è il vassoio dal basso `bottom-tray :: panel` nello slot `below` di `/deep-chat` (vedi [ai](./ai.md)). Preferiti e selezione chiamano `/gallery/favourite` e `/gallery/delete-selected-files`, quindi servono i metodi corrispondenti della sorgente.

### Provarla

Una sorgente finta e il test dell'host minimo sono in `GalleryHostTest` (modulo `hexa-core`): pagina intera, fragment htmx, scroll infinito, filtri, preferiti, cancellazione e griglia incorporata. La composizione della pagina si prova senza Spring in `GalleryServiceTest`.

## Interni (per chi modifica hexa)

La pagina `/gallery` e' del core; i dati sono dell'host (SPI `core.gallery.port.in.IGallerySource`). Senza bean ogni rotta `/gallery...` risponde 404 e non esiste nulla; due bean = avvio fallito (indirizzi fissi). Il core non conosce le entita' dell'host: riceve `GalleryEntry` (view immutabile; `ref` e' una chiave OPACA che torna all'host per preferiti e cancellazione; path radice senza context path).
- **Contratto minimo**: `titleKey()`, `viewPermission()`, `page(GalleryQuery)`; il resto ha un default. Scheda e filtri a scelta sono riportati dal servizio a valori dichiarati PRIMA e DOPO `normalize`. I permessi li controlla `GalleryService` con `IAccess` (controller `@AnyUser`, come `SettingsController`); gli id sono dell'host.
- **Contratto web fisso**: `GET /gallery` (tre risposte: pagina intera, `content` con `HX-Request`, sole card con `more=true`), `POST /gallery/favourite` (`favourite` = stato NUOVO; con `refresh` risponde `HX-Trigger: gallery-update`), `POST /gallery/delete-selected-files` (`files` = `ref`). Eventi: `gallery-update` (da `IGalleryNotifier#changed(Audience)`; l'host lo elenca in `app.push.client-events`/`reconnect-events`), `refresh-list`, `gallery-select-toggle`, `gallery-selecting`; id `#gallery-content`, campi `gallery-<filtro>`, `gallery-<filtro>-suggestions`; `data-pull-refresh` sulla pagina.
- **Griglia incorporata**: `GalleryGrid` + `gallery :: gridOrEmpty|cards` (parametri NOMINATI; `inScrollContainer()` dove `revealed` non scatta). Preferiti e selezione passano comunque da `/gallery/...` e dalla sorgente. Testi neutri `gallery.ui.*` (`messages-core`), sostituibili con `GalleryLabels` (chiavi disgiunte).
- **Vassoio dal basso** (`bottom-tray :: panel(titleId, closeTitle, body)`, es. griglia contestuale della chat nello slot `below` di `/deep-chat`): foglio sotto `md`, da `md` ancorato al fondo (`md:max-h-[50dvh]`); stato proprio (`dialogOpen`), apertura con l'evento di window `bottom-tray-open` emesso da `button :: trayOpenIcon` (bottone e vassoio non hanno un antenato comune). Test: `BottomTrayFragmentTest`.
- **Template**: `core/gallery.html`, `fragments/core/gallery.html` (`content|grid|cards|gridOrEmpty`), `gallery-card.html`, bottoni `button :: selectToggle|selectCancel|cardStar`. Il filtro di testo usa l'id statico `gallery-filter-text` solo perche' `clear-field :: wrap` lo seleziona (a runtime vale `th:id`, come `cfg-input`).
- **Test** (in `hexa-core`): `GalleryServiceTest` (senza Spring), `GalleryHostTest` (sorgente finta), `NoGalleryHostTest` (senza sorgente niente rotte).
