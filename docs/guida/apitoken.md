# Token API

Token Bearer per script, a nome di un utente (`hexa-module-apitoken`): PIN e cancello OAuth2 non si superano da uno script.

## Uso in un host

Questa pagina riguarda le app che aggiungono la dipendenza `hexa-module-apitoken` (versione dal `hexa-bom`; nessun file da importare). Un **token Bearer** lascia a uno script (curl, un job esterno) chiamare le API dell'app **a nome di un utente**, senza la sessione di un browser: il blocco con PIN e l'accesso OAuth2 non si possono superare da uno script. L'host non scrive codice di autenticazione: annota i propri handler e il modulo fa il resto. Con la dipendenza il modulo è acceso (`app.apitoken.enabled=false` o `HX_APITOKEN_ENABLED=false` lo spegne: niente filtro, pagina né esenzione).

### Esporre un endpoint per gli script

1. Mettere gli endpoint sotto un prefisso coperto dal modulo: `app.apitoken.paths`, elenco separato da virgole, default `/api/`. Un percorso che finisce con `/` è un prefisso, gli altri sono esatti.
2. Annotare l'handler con `@PublicAccess` (senza, il controllo di accesso lo nega: l'identità non è quella di sessione) **e** controllare un permesso con `IAccess#require`.

```java
@RestController
@PublicAccess
class CatalogApiController {

    private final IAccess access;
    private final ICatalog catalog;

    CatalogApiController(IAccess access, ICatalog catalog) {
        this.access = access;
        this.catalog = catalog;
    }

    @PostMapping("/api/v1/items")
    ItemDto create(@RequestBody NewItem item) {
        access.require("catalog:write");
        return catalog.add(item);
    }
}
```

Dentro l'handler `ICurrentUser`, `IAccess` e `IDataScope` valgono per l'utente del token: niente da passare a mano. Due regole:

- l'handler deve essere **sincrono**: un thread diverso esce dallo scope dell'utente;
- il filtro autentica soltanto. Il token non ha permessi propri: eredita quelli dell'utente che lo ha emesso, riletti a ogni richiesta. Se serve un token con permessi ridotti, lo verifica l'handler.

Gli endpoint per script **non hanno altra difesa che il token**: i percorsi coperti sono esenti dal blocco con PIN e dal cancello OAuth2. Per questo la pagina di gestione (`/api-tokens`) sta fuori dai prefissi, e un token non la apre.

### Cosa risponde il filtro

`ApiTokenFilter` è un filtro (non un interceptor), così rifiuta prima che un upload multipart venga letto:

- senza token valido: `401` con `{"error":"invalid_token"}` e `WWW-Authenticate: Bearer`, mai un testo per l'utente;
- `413` se `Content-Length` supera `app.apitoken.max-request-bytes` (0 = nessun limite aggiuntivo), controllato dopo l'autenticazione; un corpo senza lunghezza resta al limite del container;
- `400` per un percorso non normalizzato (`/api/../x`) sotto un prefisso coperto.

Dallo script: `curl -H "Authorization: Bearer hxt_..." https://app.example/api/v1/items`.

### Il token e la sua gestione

Il valore è `hxt_` (`app.apitoken.prefix`) più 32 byte casuali in base64url. Nel database restano solo lo SHA-256 e le ultime 4 cifre; il valore in chiaro esce **una sola volta**, dalla risposta di creazione, mai in log, eventi, toast o model. Ha una scadenza facoltativa (l'ultimo giorno è incluso), si può revocare (resta nell'elenco come revocato) e registra l'ultimo uso, aggiornato al più una volta all'ora.

La gestione è in `/api-tokens` (menu «Gestione»), con il permesso `apitoken:manage`, mai di base: chi può emettere un token decide quali script agiscono a suo nome. Un utente vede e revoca solo i propri; un amministratore anche quelli altrui. Anche da codice, `IApiTokens` offre `create(label, scadenza)`, `list()` e `revoke(id)` per l'utente corrente.

**Un token per un altro utente.** Con la multiutenza accesa un **amministratore** può emettere un token a nome di un altro utente abilitato (`createFor(ownerId, label, scadenza)`; in pagina il campo «Per l'utente», con default «Me stesso»). Non basta `apitoken:manage`: il token dà allo script tutti i permessi del proprietario, e chi ha solo quel permesso si darebbe più permessi di quelli che ha; per tutti gli altri è un rifiuto atteso (`ApiTokenException`). È un rifiuto anche con la multiutenza spenta (esiste solo l'utente locale) e se il proprietario non esiste o è disabilitato. Etichetta e scadenza seguono le regole di `create`. Il valore si mostra una sola volta, all'amministratore che ha emesso il token; il proprietario lo vede nel suo elenco (etichetta e ultime 4 cifre) e può revocarlo, e riceve subito un toast (`INotifications#successTo`, solo per lui) che dice chi lo ha emesso.

Negli eventi di sistema (sorgente «Token API») restano la creazione e la revoca di un token (informazione, con etichetta e autore, mai il valore; per un token emesso per altri anche il proprietario), l'uso di un token scaduto o revocato o il cui utente non può più usarlo (avviso, una serie per token) e i passaggi di proprietà. Un valore sconosciuto non si registra: chiunque potrebbe riempire il registro.

### A nome di chi agisce

L'utente del token si ricalcola a ogni richiesta e **fallisce chiuso**:

- **multiutenza accesa:** serve un utente registrato e abilitato con l'id del proprietario, altrimenti `401`; mai l'utente locale o di sistema (sono amministratori);
- **multiutenza spenta** (utente singolo): vale un token dell'utente locale, e uno di un utente registrato solo se è amministratore, altrimenti il token sarebbe più potente di chi lo ha emesso;
- accendendo la multiutenza, i token dell'utente locale passano all'amministratore che la accende; un utente cancellato ne vede revocare i token; un utente disabilitato non può usarli.

### Limiti noti

Non c'è un limite per IP ai tentativi falliti (come per il PIN: si mette nel reverse proxy; il token ha comunque 256 bit); un token rubato vale fino a revoca o scadenza; il backup include la tabella (solo hash).

### Provarlo

`ApiTokenServiceTest` e `ApiTokenFilterTest` girano senza Spring. Per l'adozione in un host, un test con un handler `@PublicAccess` sotto `/api/v1/` verifica rifiuto prima del multipart, esenzione dal PIN, revoca e valore mostrato una sola volta.

### Riferimento API

Le porte sono nel package `com.trenolab.hexa.apitoken.token.port.in`: `IApiTokens` (gestione) e `IApiTokenAuthentication` (usata dal filtro).

## Interni (per chi modifica hexa)

Token Bearer per SCRIPT, a nome di un utente: PIN e cancello OAuth2 non si superano da uno script. Acceso di default con la dipendenza (`app.apitoken.enabled=false` / `HX_APITOKEN_ENABLED=false`: niente filtro, pagina ne' esenzione).
- **Host**: endpoint sotto `app.apitoken.paths` (default `/api/`; `/` finale = prefisso, gli altri esatti), `@PublicAccess` (senza, `AuthzInterceptor` li nega) PIU' `IAccess#require(<permesso>)`. Il filtro esegue la catena in `IUserScope#runAs`: `ICurrentUser`, `IAccess`, `IDataScope` valgono per l'utente del token. Handler SINCRONO (un altro thread esce dallo scope). Il filtro AUTENTICA soltanto: nessuno scope proprio, il token eredita i permessi dell'emittente, riletti a ogni richiesta.
- **Filtro, non interceptor** (`ApiTokenFilter`, `OncePerRequestFilter` dopo la catena Spring Security): il multipart si legge PRIMA di ogni interceptor, quindi un controllo piu' in basso farebbe salvare a uno sconosciuto fino a `spring.servlet.multipart.max-request-size`. 401 JSON `{"error":"invalid_token"}` + `WWW-Authenticate: Bearer` (mai un testo per l'utente); 413 se `Content-Length` > `app.apitoken.max-request-bytes` (0 = nessun limite; DOPO l'autenticazione, uno sconosciuto non scopre i limiti; senza lunghezza resta il limite del container); 400 per un path non normalizzato (`/api/../x`) sotto un prefisso coperto.
- **Esenzione dai cancelli**: `ApiTokenLockExemptions` (`ILockExemptPaths`) dichiara gli stessi prefissi, letti da PIN e cancello oauth2: un path coperto NON ha altra difesa che il token. Per questo `/api-tokens` (gestione) sta FUORI dai prefissi: pagina da browser (sessione, PIN, permesso), un token non la apre.
- **Token**: `hxt_` (`app.apitoken.prefix`) + 32 byte casuali base64url; in DB solo SHA-256 e ultimi 4 caratteri (`hx_apitoken_token`, ricerca per hash); mai in log, eventi, toast o Model: esce UNA volta dalla creazione (`IssuedApiToken`, `toString` lo maschera). Scadenza opzionale per giorno (ultimo giorno incluso, fuso del server), revoca (resta come revocato), `last_used_at` al piu' una volta all'ora.
- **Utente, fail-closed** (`ApiTokenService#authenticate`, `IUserDirectory#resolveById`): `owner_key` = `IDataScope#ownerKey` di chi crea, utente ricalcolato a OGNI richiesta. Multiutenza ACCESA: utente registrato e abilitato con quell'id, altrimenti 401; mai `LOCAL`/`SYSTEM` (sono amministratori); un token `local` residuo non vale. SPENTA: vale un token `local`, e uno di un utente registrato SOLO se amministratore (sennò il token supererebbe l'emittente). `ApiTokenOwnership`: `MultiUserEnabledEvent` passa i `local` all'amministratore che accende, `UserDeletedEvent` li revoca; un utente disabilitato non li usa.
- **Gestione** (`/api-tokens`, permesso `apitoken:manage`, mai di base: chi emette decide quali script agiscono a suo nome): etichetta 1-100 car.; un utente vede/revoca solo i propri (`IDataScope`, altrui = inesistenti), un amministratore (`data:all`) anche gli altrui. Ogni risposta rimpiazza `#token-area`. **Per un altro utente** (`IApiTokens#createFor`): solo `AuthUser#administrator` (non `apitoken:manage`: il token ha i permessi del proprietario), multiutenza ACCESA, proprietario risolto con `IUserDirectory#resolveById` (inesistente o disabilitato = rifiuto atteso; `local`/`system` non sono registrati, quindi rifiutati); `owner_key` = id del proprietario, nessuna migrazione. Verifiche in quest'ordine: amministratore, multiutenza, proprietario, etichetta, scadenza. `create` e `createFor` passano da un solo metodo privato (`issueAndRecord`: etichetta, scadenza, evento, avviso al proprietario). In pagina il campo «Per l'utente» (`forUser`, `select :: entries` con una `Map` id → nome da `IUserDirectory#enabledUsers()` meno se stesso; test di integrazione `ApiTokenForUserWebTest`, multiutenza simulata con un `IMultiUser` di prova) compare solo a un amministratore con multiutenza accesa; vuoto o se stesso = `create`.
- **Limiti noti, voluti**: nessun limite per IP ai tentativi falliti (come il PIN: reverse proxy; 256 bit comunque); token rubato valido fino a revoca/scadenza; il backup include la tabella (solo hash); permessi ridotti = verifica nell'handler.
- **Eventi** (`ApiTokenEventSource.APITOKEN`, catalogo `ApiTokenEventSources`, `events.source.APITOKEN`, messaggi `apitoken.event.*`): `ApiTokenService`: INFO `apitokenCreated`/`apitokenCreatedFor` (etichetta, proprietario, amministratore)/`apitokenRevoked` (soggetto `apitoken:<id>`, etichetta e autore, mai il valore); WARN `apitokenRejected` (scaduto/revocato) e `apitokenOwnerRejected` (valido ma utente non piu' abilitato): una serie per token. **Un valore sconosciuto NON si registra** (il filtro gira prima dell'autenticazione: chiunque riempirebbe il registro; solo 401). `ApiTokenOwnership`: INFO `apitokenReassigned`, `apitokenOwnerDeleted`, solo se toccano qualcosa. Guasto dello store nel filtro: `record` (`apitokenAuthenticate`) e 500 `{"error":"server_error"}`, non 401.
- **Test**: `ApiTokenServiceTest` (anche `createFor`: solo amministratore, multiutenza, proprietario, etichetta/scadenza), `ApiTokenFilterTest` (senza Spring); `ApitokenHostTest` (`com.example.apitokenhost`, handler `@PublicAccess` sotto `/api/v1/`: rifiuto prima del multipart, esenzione dal PIN, revoca, valore mostrato una volta); `ApiTokenOauth2GateTest` (`hexa-integration-tests`, cancello acceso: i path dei token passano, `/api-tokens` no). Non verificato dal vero: curl da reverse proxy, flusso OIDC vero.
