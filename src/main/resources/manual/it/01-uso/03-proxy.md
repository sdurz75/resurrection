# Proxy di rete

Se l'applicazione esce su internet attraverso una proxy aziendale, la si configura dal menu **Gestione** → **Proxy**. Serve il permesso «Modificare le impostazioni: Proxy». Le modifiche valgono dalla richiesta successiva, senza riavviare l'applicazione.

La pagina ha quattro parti, una sotto l'altra: la **proxy di default**, il riquadro per **provare una destinazione**, l'elenco delle **proxy** e l'elenco delle **regole di instradamento**. Le proxy e le regole si aggiungono con **Nuovo**, si modificano con la matita e si eliminano con il cestino (con conferma). Se un dato non è valido, o una regola punta a una proxy che non esiste, il salvataggio viene rifiutato e il motivo compare nel modulo: nulla cambia.

## Le proxy

Ogni proxy ha un identificativo (es. `corp`, che si sceglie alla creazione e poi non cambia), un host, una porta, un protocollo (`HTTP`, o `HTTPS` se la proxy stessa parla TLS) e, se serve, un utente e una password. La password è un segreto: una volta salvata non si legge più (l'elenco ne mostra solo le ultime cifre), e lasciata vuota in modifica resta quella salvata. Per toglierla, si elimina la proxy e la si ricrea senza password.

Se la proxy è `HTTPS` con un certificato autofirmato o di una CA aziendale, il certificato si aggiunge da **Gestione** → **Certificati fidati** (vedi quella pagina del manuale). Una proxy che una regola o la proxy di default stanno ancora usando non si può eliminare: prima si cambia la regola o il default.

Se il gestore del server ha impostato una proxy di emergenza, compare nell'elenco come **env**, «da ambiente»: si può usare come destinazione, ma non si modifica né si elimina da qui.

## Le regole

Una regola dice quale proxy usa una destinazione. La destinazione è:

- un host esatto, come `api.example.com`: vale solo per quell'host;
- `*.example.com`: vale per i sottodomini, non per `example.com` stesso;
- `*`: vale per tutte le destinazioni.

Una regola può essere limitata a un **client**: `searxng` (ricerca web), `webdav` (file remoti), `fetch` (download di file), `oauth2` (accesso con il provider), `telegram` o `opensearch` (notifiche), `crawl` (recupero di pagine web come fonti di conoscenza) o `anthropic` (completamenti del modello linguistico Anthropic, `ILlmCompletion`). Lasciato vuoto, la regola vale per tutti i client che passano dalla proxy. Il traffico verso il modello linguistico della chat e il download del modello di ricerca non hanno client: per loro vale la proxy di default o una regola senza client.

Vince la regola più specifica, qualunque sia l'ordine in cui sono state create: prima l'host esatto, poi il sottodominio con il suffisso più lungo, poi `*`. Il target è una delle proxy dell'elenco oppure **Diretta**, che esclude la destinazione dalla proxy e la fa uscire direttamente.

## La proxy di default

È il riquadro in cima alla pagina. Vale per le destinazioni che nessuna regola copre. Lasciata su «Nessuna», le destinazioni escono direttamente, a meno che il gestore del server abbia impostato una proxy di emergenza (in quel caso è lei il default). Scegliere **Diretta** esclude comunque le destinazioni dalla proxy di emergenza. L'elenco delle scelte segue le proxy che esistono: aggiungendone o eliminandone una si aggiorna da solo.

## Provare una destinazione

Sotto la proxy di default c'è il riquadro **Prova una destinazione**: si scrive un indirizzo completo (per esempio `https://example.com/`) e si preme **Prova (HEAD)**. L'applicazione invia una richiesta `HEAD` (senza scaricare nulla) seguendo le regole e le proxy di quel momento, e mostra la risposta con la durata e la **strada scelta**: quale proxy è stata usata e perché (una regola, la proxy di default) oppure se è uscita direttamente. Se il server risponde con un errore (per esempio 404) la strada funziona: è l'indirizzo a non andare. Se la proxy non risponde o rifiuta le credenziali, lo dice.

Le regole limitate a un **client** (vedi sopra) scattano solo per quel client: per provarle si sceglie il client nella lista **Client da simulare**. Lasciato su «Nessuno» valgono le regole senza client e la proxy di default.

Gli indirizzi locali (`localhost`, `127.x`) non passano mai dalla proxy e non si provano, e non vanno inseriti utente e password nell'indirizzo. La prova non scrive nel registro eventi.

## Cosa non cambia

- Gli indirizzi locali (`localhost`, `127.x`, `::1`) non passano mai dalla proxy.
- Se la proxy scelta non risponde, la richiesta **fallisce**: non ripiega sulla connessione diretta.

## Se la proxy non risponde

Se la proxy scelta non accetta connessioni, rifiuta le credenziali o non riesce a stabilire il TLS, la richiesta fallisce e il registro eventi mostra un evento di origine **Proxy**, con l'identificativo, l'host e la porta della proxy. Non è un guasto del servizio, e il registro lo distingue: correggere la proxy in questa pagina, poi riprovare.

## Cosa passa dalla proxy

La proxy vale per tutto il traffico verso l'esterno che l'applicazione fa: la ricerca web (SearXNG), i file remoti (WebDAV, download), il provider di accesso OAuth2 (discovery, scambio del codice e chiavi per verificare l'accesso), il modello linguistico della chat (chiamate OpenAI-compatibili o Anthropic, anche in streaming), e il download del modello della ricerca semantica.

Restano fuori due casi: i modelli linguistici che non passano dal client OpenAI-compatibile, e la connessione al database, che non passa mai dalla proxy.
