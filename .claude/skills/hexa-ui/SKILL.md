---
name: hexa-ui
description: Use whenever creating or changing a page, template, fragment or
  any UI in a hexa host app (Thymeleaf, HTMX, Alpine, Pines, Tailwind).
---

# Generare UI in un host hexa

1. Leggi `docs/design/mobile/compiti-host.md` (regole dell'host) e guarda la tavola `docs/design/token-e-componenti.png` (token e componenti). Per le pagine di riferimento usa `docs/design/host/README.md`.
2. Inventario: i fragment del core sono nel catalogo `docs/guida/catalogo-fragment.md` (layout, header, bottom-nav, bottom-sheet :: dialog, bottom-tray :: panel, collapsible-section, back-to-top, icon, breadcrumbs, lightbox…) e i componenti Pines supportati sono in `docs/guida/convenzioni-web.md`. Usa quelli; non ricrearli.
3. Pagina di dominio = layout hexa + fragment hexa + contenuto dell'host. Il contenuto nuovo segue i pattern del design, con le pagine di `docs/design/host/` come riferimento (ricette per l'elenco e il dettaglio, «Nuova ricetta» per il form con parametri):
   - elenco: chip filtro con conteggi; scegli schede o tabella come nelle pagine di riferimento (la tabella e' il registro eventi da `md`), azioni in «⋯»
   - form: sezioni comprimibili, stepper, campi disabilitati col motivo
   - descrizioni lunghe dietro «?» su mobile, una riga sotto l'h1 da `md`
4. Se serve qualcosa che hexa non offre ed è riusabile da altri host: non implementarlo nell'host, proponilo come modifica a hexa.
5. Prima di chiudere: lancia `DesignConformanceTest` e `ThemeContrastTest` (`mvn test -Dtest=DesignConformanceTest,ThemeContrastTest`), il test di rendering della pagina, e controlla le voci della tabella «Verifica» di `docs/design/mobile/compiti-host.md` che restano a chi rivede (bersagli da 44 px, focus, nessuno scroll orizzontale).
