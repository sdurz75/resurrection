# Design e UI

Le pagine di questo host devono avere il look and feel di hexa: stessi token, stessi componenti, stesso comportamento touch. Prima di toccare layout, token o template di UI:

1. Leggi `docs/design/mobile/compiti-host.md` (regole dell'host) e `docs/design/host/README.md` (screenshot di riferimento, desktop e mobile, tema chiaro e scuro). Scegli la pagina più vicina a quella che stai costruendo e copia la struttura, non l'aspetto a memoria.
2. Per token e componenti la tavola `docs/design/token-e-componenti.png` è il riferimento: un componente nuovo si confronta con essa prima di inventare un aspetto.
3. Per ogni lavoro sulla UI usa la skill di progetto in `.claude/skills/` (procedura e checklist).

## Regole sempre valide

- Stili solo con classi Tailwind come stringhe letterali. Nessun CSS scritto a mano, nessun `style=`, nessun file CSS in `static/`.
- Colori solo dai token di `theme.extend.colors` in `src/main/tailwind/tailwind.config.js` (la fonte dei token: leggila, non ricopiarne i valori), nella forma `bg-canvas dark:bg-canvas-dark`. Un token nuovo e' una riga `nome: ['#chiaro', '#scuro']` dentro `hexaTokens({...})` (diventa una variabile CSS `--hexa-nome` / `--hexa-nome-dark` con quel colore come ripiego): mai `{ DEFAULT, dark }` scritto a mano, che non si puo' cambiare a runtime. Niente `bg-black` né valori arbitrari (`bg-[#fff]`). Eccezioni: `bg-red-600` del badge notifiche e `bg-black/60` dello scrim.
- Scala del testo `text-caption|small|meta|compact|body` (mai `text-[0.85rem]`). Testo dei campi a 16 px: mai sotto.
- Misure dalla scala Tailwind: `h-11`/`h-12` per i bersagli, `rounded-md` (campi, pulsanti), `rounded-lg` (riquadri: `card :: panel`), `rounded-2xl` (bolle, sheet), `rounded-full` (pillole). Usa `dvh` al posto di `vh`/`h-screen`; gli elementi fissi in basso hanno `env(safe-area-inset-bottom)`.
- Un solo primario (`brand`) per vista. «Reset» e simili sono secondari o testuali.
- Esito riuscito = token `success` (verde, `border-success dark:border-success-dark`; il toast di successo lo usa), mai `green-*`. Distruttivo = menu «⋯» + conferma (`hx-confirm`), testo in `text-danger`. Mai una X rossa sempre visibile.
- Touch first: bersagli di almeno 44 px sotto `md`; nessuna funzione essenziale dietro `hover`; le informazioni importanti sono testo, non tooltip.
- Campo disabilitato: il motivo è scritto in chiaro sotto o accanto al campo.

## Componenti: il kit, non HTML a mano

- Pulsanti: fragment di `fragments/core/button.html` (mai `<button>` a mano); accanto a un campo: `field-buttons`. Azioni di form e dialog (Salva, Annulla, Conferma): `fragments/core/form-actions :: row(body)`, sempre a destra.
- Campi testo, ricerca, data, numero: avvolti da `fragments/core/clear-field :: wrap(...)`.
- Select: wrapper `pinesSelect` (`fragments/core/select.html`); niente `<select>` nuda.
- Dialog: `modal :: dialog` da `md`; per conferme e dettagli su mobile `bottom-sheet :: dialog` (foglio sotto `md`, modal da `md`). Schede `tabs :: list/tab`, booleani di form `switch :: toggle`, pannello ancorato `popover :: floating`, pannello laterale `slideover :: drawer`. Contenuto largo legato alla pagina (es. la gallery contestuale della chat): vassoio dal basso `bottom-tray :: panel` (foglio sotto `md`, pannello a tutta larghezza da `md`), aperto da `button :: trayOpenIcon`.
- Parametri di una pagina: su mobile una colonna con `collapsible-section` (prima aperta, le altre chiuse con riepilogo), testi lunghi dietro «?», pulsante primario fisso in basso con `action-bar :: sticky`. Da `lg` testo a sinistra e parametri in card sticky a destra (`lg:grid-cols-3`, `lg:col-span-2`, `lg:sticky lg:top-20`) con lo stesso markup. Campi numerici con `number-field` (stepper), valore casuale con `number-field :: randomField`, coppie con `field-buttons :: swapValues`.
- Immagini in elenco: la miniatura (almeno 44 px) apre la lightbox con un tocco (`x-data="imageLightbox"`, `button :: lightboxThumb`, `lightbox :: overlay`); il dettaglio si raggiunge dal titolo della scheda.
- Conferme: `hx-confirm` oppure `window.hexaConfirm(domanda)` da JS. Mai `confirm()` nativo.
- Catalogo completo dei fragment del core: `docs/guida/catalogo-fragment.md`.

## Pagine

- Ogni pagina: `layout:decorate="~{fragments/core/layout}"` sul proprio `<html>`, contenuto in `<div layout:fragment="content">` (non `<main>`).
- Breadcrumb su ogni pagina tranne Home: `fragments/core/breadcrumbs :: trail(...)`, su mobile `hidden md:block`, mai rimosso.
- Colonna singola sotto `md`; da `md` e `lg` la stessa pagina si riorganizza con le varianti Tailwind. Mai due template per mobile e desktop.
- Stessa URL, due risposte: pagina intera, o fragment se `HX-Request`.
- Contenuto sopra la barra in basso: `pb-20 md:pb-0` quando ci sono voci. Il «torna in cima» è del layout del core: non farne uno per pagina.
- Una pagina nuova ha il suo test di rendering (pagina intera e fragment htmx).

## Fine lavoro

1. `mvn test -Dtest=DesignConformanceTest` (regole statiche su template e `tailwind.config.js`) e il test di rendering della pagina.
2. Confronta con lo screenshot di riferimento alla stessa larghezza (375 e 1280 px) e in entrambi i temi.
3. Non allentare regole o test per farli passare: correggi il template.
4. Se cambia ciò che l'utente vede o fa, aggiorna il manuale (`manual/it/01-uso/`).

## Non introdurre

- Stili fuori dal kit: niente nuove regole `@layer`, niente CSS, niente widget di terze parti. Il blocco `@layer base` sta in `input.css` e nel layout del core: non toccarlo.
- Nell'host, cio' che e' del core (shell, barra di stato, menu account, footer, «torna in cima»): arriva con l'aggiornamento di `hexa.version`.
- React, Vue o una build frontend obbligatoria.
