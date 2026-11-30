# Brief mobile per l'host

Cosa deve fare **l'app host** per l'interfaccia mobile di hexa (PWA su smartphone, 375x812, verifica a 412, 768 e 1280 px). Layout, kit UI, chat e ricerca sono delle librerie hexa e arrivano con l'aggiornamento di `hexa.version`: qui solo la parte dell'host. Le regole di pagina e il kit per Claude Code stanno in `docs/design/claude-ui.md`; gli screenshot di riferimento in `docs/design/host/` (indice: `docs/design/host/README.md`).

## Decisioni gia' prese (valgono per ogni host)

- Layout mobile sotto `md` (768 px); da `md` navbar e sidebar fisse come oggi. Il pannello parametri della chat e' laterale da `lg`.
- Barra di navigazione in basso con al massimo 5 voci, fornite dall'host. La barra di stato sotto `md` e' nascosta e i suoi contenuti passano nel menu account.
- Eliminazioni sempre con conferma (`hx-confirm`); niente «Undo».
- Il primario e' `brand`. Niente colori fuori da `theme.extend.colors`.

## Token e scala del testo

La config dell'host, `src/main/tailwind/tailwind.config.js`, ha gia' i token del brief (`raised`, `line-subtle`, `elev`, `warning`) e la scala `theme.extend.fontSize` (`caption`, `small`, `meta`, `compact`, `body`). E' la fonte dei valori: un host esistente copia le voci mancanti dall'archetype, non dai numeri scritti in un documento. I token sono variabili CSS con il colore come ripiego (`hexaTokens`, vedi la testata del file): chi parte da una config con `{ DEFAULT, dark }` a mano continua a funzionare, e passa alla forma a variabili copiando dall'archetype `hexaTokens`, le righe dei token **e** il nuovo `ThemeContrastTest` (il vecchio legge solo la forma storica). I valori seguono la tavola `docs/design/token-e-componenti.png`, e un componente nuovo si confronta con essa prima di inventare un aspetto. Nelle pagine si usano i nomi della scala (`text-meta`), mai valori in rem arbitrari.

## Cosa fornisce l'host

1. **Voci della barra in basso**: implementa `ILayoutContributor#bottomNav(request)` (un bean, nel tuo package) e restituisci fino a 5 `BottomNavEntry(path, messageKey, icon)`: `path` senza context path, `messageKey` = chiave del TUO bundle (in entrambe le lingue), `icon` = un nome di `fragments/core/icon` (home, chat, plus, photo, search, user, menu, book...; uno sconosciuto ricade su un cerchio). Filtra le voci per permesso con `IAccess`, come per `manageMenu`. Senza voci non compaiono barra, menu account e margini dedicati; con le voci, sotto `md` compaiono la barra in basso e il menu account (la barra di stato diventa un foglio dal basso, con la navigazione di `nav.html :: links(inline=true)` in testa) e sparisce il menu a scomparsa. `fragments/app/nav.html :: links` resta per la navbar desktop E per il menu account: tienilo completo. Se una pagina a tutta altezza (es. la chat) non deve avere la barra, implementa anche `hideBottomNav(request)` nello stesso contributor (`true` per quel path, senza context path): spariscono solo barra e margine, il menu account e l'header restano; le voci della barra diventano raggiungibili SOLO dal menu account, quindi devono stare tutte in `nav.html :: links`.
2. **Menu account**: contiene gia' la navigazione completa, il tema e gli extras della barra di stato (`fragments/app/status-extras :: container`, UNA sola istanza: un interruttore proprio dell'host va li', non altrove). Le voci di «Gestione» arrivano da `nav.html :: links` e da `manageMenuEntries`.
3. **Pagine di dominio**: seguono `docs/design/claude-ui.md`. Il fragment dei parametri e le sezioni comprimibili vengono dal core: l'host li usa con `th:replace` e parametri nominati.
4. **Test di rendering** di ogni pagina toccata (pagina intera e fragment htmx) e, se cambia cio' che l'utente vede, il manuale (`manual/it/01-uso/`).

## Verifica: cosa controlla il test e cosa resta a chi rivede

`DesignConformanceTest` (`HexaTemplateRules` di `hexa-test-support`, senza Docker: `mvn test -Dtest=DesignConformanceTest,ThemeContrastTest`) legge i template e il `tailwind.config.js` dell'host. Una violazione si corregge nel template, non allentando la regola; l'unica eccezione prevista e' il riquadro che non e' un riquadro con contenuto (riga di tabella, dialog...), che si marca con `<!--/* hexa-allow: panel — motivo */-->` subito prima del tag (vedi `convenzioni-web.md`). Cio' che un'analisi statica non decide resta a chi rivede o a una prova nel browser (si fanno quando serve, non di default; gli screenshot con dati reali non vanno nel repo).

| Regola (dettagli in `claude-ui.md`) | Verificato da |
| --- | --- |
| Colori solo dal tema (nessun `bg-black`, eccezioni `bg-red-600` del badge e `bg-black/60` dello scrim; nessun valore arbitrario come `bg-[#fff]`) | test |
| Colori negli attributi `style` (i fragment nello shadow DOM di un Web Component non vedono le classi Tailwind) | chi rivede |
| Token in `theme.extend.colors` (righe di `hexaTokens`, o la forma storica `{ DEFAULT, dark }`), e scala `fontSize`: nomi e valori come nella tavola | test |
| Classe di un token con la variante `dark:` corrispondente | chi rivede |
| Nessun `<button>` a mano, nessuna `<select>` fuori da `pinesSelect` (o da `select :: field`), nessun `confirm()` nativo | test |
| Campi testo/ricerca/data/numero con `clear-field :: wrap` | test |
| Pulsanti a sola icona con `title` (quindi `aria-label`) | test |
| `<a>` a sola icona con `aria-label` o `title` | test |
| `<svg>` a se' con nome accessibile | chi rivede |
| Campi di testo a 16 px (niente `text-xs`/`text-sm`/`text-[Npx]` sotto 16) | test |
| Select con ricerca (`data-searchable`): aprendola sul telefono la tastiera non fa scorrere la pagina, voci da 44 px sotto `md`, Esc chiude solo la select | chi rivede (nel browser) |
| Pagine con `layout:decorate`; breadcrumb su ogni pagina tranne Home | test |
| Voci della barra in basso: al massimo 5, con chiavi presenti in entrambi i bundle | chi rivede (nessun test nell'host) |
| Un solo primario per vista; azioni di form a destra con `form-actions :: row` | chi rivede |
| `dvh` al posto di `vh`/`h-screen`; nessun controllo rivelato dal solo hover; `fixed bottom-0` con `env(safe-area-inset-bottom)`; testo arbitrario solo fino a 0,7 rem (micro-badge) | test |
| Target >= 44 px, funzioni essenziali senza hover | chi rivede (nel browser) |
| Eliminazione con conferma (`hx-confirm`) | chi rivede |
| Nessuno scroll orizzontale a 375, 412 e 768 px; nessuna regressione a 1280 px; l'ultima riga raggiungibile con barra in basso e barre fisse | browser |
| `dvh` con la tastiera aperta, notch e barra home nella PWA installata | browser |
| Focus che torna al pulsante che ha aperto drawer, sheet e dropdown; chiusura con tap, scrim e Esc | browser |
| Contrasto del testo >= 4.5:1 in entrambi i temi | `ThemeContrastTest` |
