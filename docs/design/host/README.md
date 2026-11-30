# Screenshot di riferimento dell'host

Catture delle pagine dell'host di prova `hexa-demo-host` (il ricettario), con i dati del profilo `demo`: nessun dato reale. Sono il riferimento visivo di look and feel per le pagine nuove: copia la struttura della pagina più simile, non l'aspetto a memoria. Token e componenti restano nella tavola `../token-e-componenti.png`; le regole sono in `../claude-ui.md` e `../mobile/compiti-host.md`.

Formati: `desktop/` a 1280×800, `mobile/` a 375×812. Ogni pagina esiste in tema chiaro (`-light`) e scuro (`-dark`).

## Pagine

| File | Cosa mostra | Pattern del kit da copiare |
| --- | --- | --- |
| `home` | Home dell'host: statistiche, «Da controllare», ultime ricette | `grid-cols-2 md:grid-cols-4`, barra in basso sotto `md`. Non conforme: vedi «Da non copiare» |
| `recipes` | Elenco con ricerca, chip dei tag con conteggio, griglia di card | chip a scorrimento sotto `md` e a capo da `md`; card senza hover |
| `recipe-new` | Form con parametri: su mobile una colonna con «Salva» fisso sopra la barra in basso | `collapsible-section`, `action-bar :: sticky`, `form-actions :: row` |
| `recipe-detail` | Dettaglio di una ricetta | breadcrumb su mobile `hidden md:block`, azioni nel menu «⋯» |
| `deep-chat` | Chat: conversazioni a sinistra, messaggi al centro, impostazioni a destra | tre colonne da `lg` con `side-panel` e `collapsible-column` |
| `search` | Ricerca: campo a tutta larghezza, chip per tipo con conteggio, risultati | form unico, soglia attiva solo con testo |
| `search-filters` (solo mobile) | Filtri in un foglio dal basso, con «Azzera filtri» e «Mostra i risultati» | `bottom-sheet :: dialog` |
| `settings` | Impostazioni: schede in elenco verticale a sinistra da `md`, campi in riquadri | `tabs :: list/tab`, descrizioni dietro «?» su mobile |
| `system-events` | Registro eventi: chip di gravità con conteggio, una scheda per evento | tabella a sette colonne da `md`, «N tentativi» raggruppati |
| `account` | Menu account: foglio dal basso su mobile, dropdown ancorato all'avatar su desktop | `accountToggle`, navigazione, tema a tre scelte |

## Da non copiare

- Il campo Foto del form «Nuova ricetta» usa ancora il selettore file nativo del browser: non è un modello per i caricamenti.
- Le immagini delle ricette sono segnaposto generati dal profilo `demo`, non foto da imitare.
- La home mostra ancora le tile Chat, Cerca e Manuale e un secondo pulsante («Avvia un'attività demo») accanto a «Nuova». Il brief dell'host chiede un solo primario, senza le tile Chat, Cerca e Manuale: questa parte della cattura non è un modello.
- Il chip dei crediti non compare: la rotta che lo caricava è stata tolta.

## Come sono fatte

Catturate con Playwright dal `hexa-demo-host` avviato con il profilo `demo`; il tema si forza con `localStorage.theme`. Per rifarle dopo un cambio del kit, rifarle dall'host di prova e sostituire i file, non modificarli a mano.
