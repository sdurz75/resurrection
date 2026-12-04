// Sorgente UNICA della config Tailwind. Consumata da:
//  - Tailwind CLI (profilo Maven "tailwind"): `module.exports` in Node;
//  - Play CDN (default, fragments/core/layout.html del core): caricata come risorsa statica (/js/tailwind.config.js, vedi pom.xml)
//    con uno shim `var module = {}` e assegnata a `tailwind.config`.
// Per questo deve restare un unico `module.exports = {...}` senza require(): le sole altre cose ammesse sono le funzioni `hexaTokens` e `hexaScale` qui sotto
// (nomi distintivi: in modalita' CDN il file gira come script globale accanto agli altri). `content` e' ignorato dal Play CDN (scansiona il DOM).

// Token di colore chiaro/scuro: `nome: ['#chiaro', '#scuro']` diventa { DEFAULT, dark }, usato come `bg-nome dark:bg-nome-dark`. Ogni valore e' una variabile CSS
// con il colore scritto qui come ripiego: `rgb(var(--hexa-nome, R G B) / <alpha-value>)` (`--hexa-nome` per il chiaro, `--hexa-nome-dark` per lo scuro; canali
// separati da spazi). Senza nessuno che definisca la variabile il colore e' quello di questo file, cioe' il comportamento di sempre; chi la definisce su :root
// (es. hexa-module-theme) cambia il colore a runtime, senza ricompilare. Il nome della variabile e' derivato dalla chiave: non si scrive a mano.
function hexaTokens(tokens) {
    function channels(hex) {
        if (!/^#[0-9a-fA-F]{6}$/.test(hex)) {
            throw new Error('hexaTokens: atteso #rrggbb, trovato ' + hex);
        }
        return parseInt(hex.slice(1, 3), 16) + ' ' + parseInt(hex.slice(3, 5), 16) + ' ' + parseInt(hex.slice(5, 7), 16);
    }
    function colour(variable, hex) {
        return 'rgb(var(--hexa-' + variable + ', ' + channels(hex) + ') / <alpha-value>)';
    }
    var result = {};
    Object.keys(tokens).forEach(function (name) {
        result[name] = { DEFAULT: colour(name, tokens[name][0]), dark: colour(name + '-dark', tokens[name][1]) };
    });
    return result;
}

// Scala di forma: `padding`, `margin`, `gap`, `space` e `borderRadius` leggono una variabile CSS che moltiplica il valore di Tailwind: `calc(1rem * var(--hexa-space-scale, 1))`
// (spaziature) e `calc(0.5rem * var(--hexa-radius-scale, 1))` (raggi). Senza nessuno che definisca la variabile il fattore e' 1, cioe' il comportamento di sempre; chi la
// definisce su :root (es. hexa-module-theme) cambia angoli e densita' a runtime. Restano letterali `0`, `px`, `auto`, `none` e `full` (non hanno senso scalati). Larghezze, altezze
// e posizioni NON si scalano: i bottoni e i controlli ad altezza fissa (44px minimi sul telefono) e le barre fisse restano quello che sono; i campi di testo e le select hanno l'altezza dal padding e seguono la scala. Il nome della variabile e' quello passato qui: non si scrive altrove.
function hexaScale(values, variable) {
    var literal = ['0', '0px', 'px', 'auto', 'none', 'full', '9999px'];
    var result = {};
    Object.keys(values).forEach(function (key) {
        var value = values[key];
        result[key] = (literal.indexOf(key) >= 0 || literal.indexOf(String(value)) >= 0)
            ? value
            : 'calc(' + value + ' * var(--hexa-' + variable + ', 1))';
    });
    return result;
}

// `content` e' ignorato dal Play CDN (scansiona il DOM).
module.exports = {
    content: [
        'src/main/resources/templates/**/*.html',
        'src/main/java/**/*.java',
        // Template di hexa-core (e hexa-module-ai) estratti dal profilo "tailwind": le classi che usano vanno scansionate.
        'target/hexa-templates/templates/**/*.html',
    ],
    darkMode: ['selector', '[data-theme="dark"]'],
    corePlugins: { preflight: true },
    theme: {
        extend: {
            // Token chiaro/scuro (vedi hexaTokens): quelli di questo elenco sono del core (il layout li usa), aggiungi i tuoi sotto.
            // Breakpoint: quelli di Tailwind. Il layout mobile e' SOTTO `md` (768px): `max-md:` per cio' che vale solo su mobile, `md:` per il desktop.
            colors: {
                ...hexaTokens({
                    canvas:           ['#ffffff', '#0d1117'],
                    surface:          ['#f6f8fa', '#161b22'],
                    ink:              ['#1f2328', '#e6edf3'],
                    'ink-muted':      ['#59636e', '#8b949e'],
                    line:             ['#d0d7de', '#30363d'],
                    brand:            ['#0969da', '#5ea1ff'],
                    'brand-contrast': ['#ffffff', '#0d1117'],
                    danger:           ['#cf222e', '#ff7b72'],
                    warning:          ['#9a6700', '#d29922'],
                    // success: esito riuscito (bordo del toast di successo, INotifications); gli host possono usarlo per i propri stati «ok».
                    success:          ['#1a7f37', '#3fb950'],
                    // raised/line-subtle: livelli del layout mobile (elemento attivo, menu a comparsa, segnaposto; divisori di header e barre).
                    raised:           ['#eaeef2', '#21262d'],
                    'line-subtle':    ['#d8dee4', '#21262d'],
                    // elev: menu a comparsa e dropdown (chiaro: bianco, con l'ombra del pannello).
                    elev:             ['#ffffff', '#1c2128'],
                    // favourite: usato dai fragment del kit UI (stella dei preferiti nei tag-chips).
                    favourite:        ['#ec4899', '#f472b6'],
                    // tint-*: tinte delle scorciatoie di «Oggi» (una per bottone, in sequenza). Si usano sempre con l'opacita' (`bg-tint-violet/10`, `border-tint-violet/40`):
                    // il testo resta `ink`, cosi' il contrasto e' quello del testo normale e la tinta e' tenue.
                    'tint-violet':    ['#8250df', '#a371f7'],
                    'tint-teal':      ['#0e7c7b', '#39c5bb'],
                    'tint-orange':    ['#bc4c00', '#f0883e'],
                    'tint-rose':      ['#bf3989', '#f778ba'],
                    'tint-sky':       ['#0b7fa8', '#58c4ee'],
                    'tint-olive':     ['#5f7a12', '#a5c93a'],
                }),
                // scrim/scrim-contrast: overlay (lightbox, scrim della sidebar mobile), sempre nero/bianco a prescindere dal tema: costanti, non variabili.
                scrim:             { DEFAULT: '#000000', dark: '#000000' },
                'scrim-contrast':  { DEFAULT: '#ffffff', dark: '#ffffff' },
            },
            // busy-slide: barra indeterminata dell'overlay "operazione in corso" (fragments/core/busy-overlay.html).
            keyframes: {
                'busy-slide': {
                    '0%': { transform: 'translateX(-100%)' },
                    '100%': { transform: 'translateX(300%)' },
                },
                'grid-scroll': {
                    '0%': { transform: 'translateY(-32px)' },
                    '100%': { transform: 'translateY(0)' },
                },
            },
            // grid-scroll: griglia dello sfondo della fascia alta (fragments/core/header-backdrop.html, Retro Grid di Pines UI).
            // Senza questa voce la griglia resta ferma.
            animation: {
                'busy-slide': 'busy-slide 1.4s ease-in-out infinite',
                'grid-scroll': 'grid-scroll 15s linear infinite',
            },
            fontFamily: {
                sans: ['-apple-system', 'BlinkMacSystemFont', '"Segoe UI"', 'Roboto', 'Helvetica', 'Arial', 'sans-serif'],
                mono: ['ui-monospace', 'SFMono-Regular', 'Menlo', 'Consolas', 'monospace'],
            },
            // Scala del testo del kit (rem): i template del core usano questi nomi al posto di `text-[0.85rem]`. Senza queste voci quelle dimensioni
            // spariscono (il testo torna alla dimensione del contenitore). Aggiungi i tuoi sotto, non cambiare i valori.
            fontSize: {
                caption: '0.75rem',
                small: '0.8rem',
                meta: '0.85rem',
                compact: '0.9rem',
                body: '1rem',
            },
        },
        // Forma (vedi hexaScale): a questo livello e non in `extend`, perche' sostituiscono i valori di base; derivano da `spacing`, quindi includono anche quello che l'host
        // aggiunge in `extend.spacing`. Un `extend.padding|margin|gap|space|borderRadius` dell'host con valori letterali annullerebbe la scala per quelle voci: non scriverlo.
        padding: function (o) { return hexaScale(o.theme('spacing'), 'space-scale'); },
        gap: function (o) { return hexaScale(o.theme('spacing'), 'space-scale'); },
        space: function (o) { return hexaScale(o.theme('spacing'), 'space-scale'); },
        margin: function (o) {
            var margins = hexaScale(o.theme('spacing'), 'space-scale');
            margins.auto = 'auto';
            return margins;
        },
        // I raggi di Tailwind per intero (anche DEFAULT, sm, xl, 3xl che il kit non usa: un host che li usa non li perde).
        borderRadius: function () {
            return hexaScale({
                none: '0px', sm: '0.125rem', DEFAULT: '0.25rem', md: '0.375rem', lg: '0.5rem',
                xl: '0.75rem', '2xl': '1rem', '3xl': '1.5rem', full: '9999px',
            }, 'radius-scale');
        },
    },
};
