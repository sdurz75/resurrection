# Accesso con OAuth2

Cancello opzionale OIDC (`hexa-module-oauth2`) che lascia entrare solo utenti registrati e abilitati.

## Uso in un host

Questa pagina riguarda le app generate con `-DuseOauth2=true` (dipendenza `hexa-module-oauth2`). L'app chiede di accedere con un provider OAuth2/OIDC (Google, Microsoft, Keycloak, Authentik...) e lascia entrare **solo gli utenti registrati** (la pagina `/crud/users`): essere autenticati da Google non basta. Non serve codice.

### Le tre cose che contano

- **Spento di default e invisibile.** A cancello spento nessuna richiesta cambia risposta: l'app è aperta come senza la libreria. Si gestisce dalla sezione «Accesso OAuth2» di `/settings` (menu «Gestione», voce «Impostazioni») e si accende da lì o con `HX_OAUTH2_ENABLED=true` (autorevole: la UI non lo spegne).
- **Fallisce chiuso.** Acceso senza provider o senza un amministratore che possa entrare, nessuno entra. Per questo dalle Impostazioni si può accendere solo dopo aver configurato un provider, avuto un amministratore (registrato, o l'email di `HX_OAUTH2_ADMIN_EMAIL`) e fatto un **accesso di prova** riuscito («Prova accesso»).
- **Gli utenti registrati decidono.** Un account autenticato dal provider ma non registrato (e abilitato) non ottiene mai una sessione, salvo che una **regola di ammissione** (claim dell'id token, vedi «Ammissione e ruoli da claim») lo accetti. Non esiste una lista di email o domini ammessi: il dominio dell'email non basta mai.

### Essere operativi con poche variabili

Nel `.env` (vedi `.env.example`, sezione OAuth2) bastano:

| Variabile | Significato |
| --- | --- |
| `HX_OAUTH2_PROVIDER` | `google` (l'issuer è implicito) oppure vuoto per un OIDC generico |
| `HX_OAUTH2_ISSUER_URI` | l'issuer OIDC (non serve per `google`); per Microsoft quello del tenant |
| `HX_OAUTH2_CLIENT_ID`, `HX_OAUTH2_CLIENT_SECRET` | le credenziali del client registrato presso il provider |
| `HX_OAUTH2_ADMIN_EMAIL` | l'email di chi diventa il **primo amministratore** al primo accesso (vedi «Chi può entrare») |
| `HX_OAUTH2_ENABLED` | `true` accende il cancello all'avvio |
| `HX_OAUTH2_RESET` | `true` lo spegne all'avvio (recupero) |
| `HX_OAUTH2_REMEMBER_COOKIE` | il nome del cookie del token «ricordami» (default `HEXA_REMEMBER`); vedi «Sessione e token del dispositivo» |

Il provider d'ambiente compare nelle Impostazioni in sola lettura e il suo segreto non viene mai salvato né scritto nei log. esistono come property `app.oauth2.*` (`enabled`, `reset`, `provider`, `issuer-uri`, `client-id`, `client-secret`, `title`, `admin-email`, `remember-cookie`) e prevalgono sulle variabili.

L'indirizzo di ritorno da registrare presso il provider è `<indirizzo dell'app>/login/oauth2/code/<identificativo>`, dove l'identificativo è `google` o `sso` per il provider d'ambiente; la sezione mostra quello esatto nella riga di ogni provider salvato (e nel riquadro del provider d'ambiente). Dietro un reverse proxy servono `server.forward-headers-strategy=framework` e l'`X-Forwarded-Prefix` per un sottopercorso, altrimenti l'indirizzo calcolato non è quello pubblico.

### Altri provider, da UI

La sezione permette di aggiungere provider come righe: identificativo, nome, issuer, client ID e **segreto del client**. Ogni riga salvata ha il suo «Prova accesso» e l'indirizzo di ritorno; «Prova accesso» usa la configurazione salvata, quindi con modifiche non ancora salvate lascia il posto all'invito a salvare. Il segreto è un campo `SECRET` del modulo di configurazione: si salva cifrato come segreto di tipo `OAUTH2_CLIENT` (lo vedi in `/crud/secrets`, ma si cambia solo da qui), non compare mai nella pagina e lasciarlo vuoto lo conserva. La configurazione OIDC si legge da `<issuer>/.well-known/openid-configuration` (con il `RestClient.Builder` dell'app) e si tiene in cache qualche minuto.

**Niente provider ripetuti.** Una riga con lo stesso issuer e lo stesso client ID del provider d'ambiente (o di un'altra riga) è rifiutata: la pagina di accesso mostrerebbe due bottoni per lo stesso client. Un duplicato salvato prima di questo controllo non blocca il resto della sezione, ma compare un avviso nella sua riga nelle Impostazioni e negli eventi di sistema all'avvio. Il rimedio, quando il doppione è il provider d'ambiente, è togliere le variabili:

1. fai «Prova accesso» sulla riga che resta (il suo indirizzo di ritorno, `/login/oauth2/code/<identificativo>`, deve essere registrato presso il provider);
2. togli dal `.env` `HX_OAUTH2_PROVIDER`, `HX_OAUTH2_ISSUER_URI`, `HX_OAUTH2_CLIENT_ID`, `HX_OAUTH2_CLIENT_SECRET` e `HX_OAUTH2_TITLE` (o le property `app.oauth2.*` corrispondenti) e riavvia. `HX_OAUTH2_ENABLED` e `HX_OAUTH2_ADMIN_EMAIL` restano.

Come ogni cambio di provider, l'identità legata agli utenti, gli accessi di prova e i token «ricordami» si azzerano: ognuno rientra una volta. In alternativa si toglie la riga dalla sezione e resta il provider d'ambiente.

### Chi può entrare

- **Un utente registrato e abilitato** (da `/crud/users`): l'email si confronta dopo aver tolto gli spazi e messa in minuscolo, e solo se il provider dichiara `email_verified`. Al primo accesso si lega all'identità del provider (`issuer` + `sub`): da quel momento solo quell'identità vale per quell'utente.
- **A multiutenza spenta** l'app è a utente singolo e chi entra agisce da amministratore: entrano solo gli amministratori registrati; un utente non amministratore aspetta che la multiutenza sia accesa ([Autorizzazione](./authz.md)).
- **Il primo amministratore**: se l'email verificata è quella di `HX_OAUTH2_ADMIN_EMAIL` e non esiste ancora nessun amministratore abilitato, al primo accesso viene registrata con il ruolo `admin` e legata all'identità. Non vale se un amministratore c'è già, né a multiutenza accesa, né per un'email che è già di un utente: da quel momento gli utenti si gestiscono da `/crud/users`.

Con il cancello acceso non si può togliere l'ultimo provider. L'identità legata a un utente e gli accessi di prova si azzerano quando cambiano i provider.

### Ammissione e ruoli da claim

Con la **multiutenza accesa** si possono ammettere persone senza crearle a mano, in base a un claim dell'id token. Le regole stanno nel gruppo «Regole di ammissione» di `/settings`: ognuna ha un nome, il **provider** (l'identificativo di una riga o quello d'ambiente: `google`/`sso`), il **claim**, il **valore** richiesto e il **ruolo** concesso (vuoto = `user`). Il claim corrisponde se è una stringa uguale al valore o una lista che lo contiene; un percorso con i punti scende nei claim annidati (`realm_access.roles`, `resource_access.<client>.roles`). Un claim assente o di un altro tipo non corrisponde mai.

| Provider | Claim consigliato | Note |
|---|---|---|
| Google Workspace | `hd` = `azienda.it` | gli account `@gmail.com` non hanno il claim e non corrispondono mai (voluto); l'id token non porta gruppi |
| Keycloak | `realm_access.roles` o `resource_access.<client>.roles` | di default Keycloak non mette i ruoli nell'id token: nel client si attiva «Add to ID token» sul mapper dei ruoli |
| Microsoft Entra | `tid`, oppure `roles` (App Roles) | meglio degli omonimi gruppi: oltre ~200 gruppi il claim `groups` non c'è |

Non usare mai il suffisso dell'email come regola (in Entra l'email è modificabile e può non essere verificata).

#### Come si scrive una regola

Una regola è una frase: **«chi accede con il provider P e ha nell'id token il claim C uguale a V entra con il ruolo R»**. Cinque campi:

| Campo | Che cosa mettere | Esempio |
|---|---|---|
| Nome regola | un'etichetta tua: minuscole, cifre e trattino (2-20 caratteri) | `dipendenti` |
| Provider | l'identificativo del provider (quello della riga nella sezione «Provider», oppure `google`/`sso` per il provider d'ambiente) | `google` |
| Claim | il nome del claim dell'id token, o un percorso con i punti per i claim annidati | `hd`, `realm_access.roles` |
| Valore richiesto | il valore che il claim deve avere (o contenere, se è una lista) | `azienda.it` |
| Ruolo concesso | il nome di un ruolo esistente (`/crud/roles`); vuoto = `user` | `user`, `contabilita` |

Nella UI i campi «Provider» e «Ruolo» propongono quelli esistenti (si può scegliere dall'elenco o scrivere) e i segnaposto mostrano la forma attesa; sotto il gruppo c'è il link al capitolo del manuale (`/manual/accesso-oauth2`, nel jar del modulo: `manual/it/oauth2/01-accesso-oauth2.md`, registrato da `Oauth2ManualContributor`) con gli esempi per chi amministra. Il capitolo c'è sempre, con il modulo; il link compare a chi ha `manual:read`. Un provider o un ruolo che non esistono sono rifiutati al salvataggio con il nome della regola nel messaggio.

**Come si confronta il claim** (`ClaimRules`):

- il confronto è **esatto e sensibile alle maiuscole**: `Employee` non corrisponde a `employee`; gli spazi a inizio e fine dei campi della regola si tolgono;
- claim **stringa**: deve essere uguale al valore. Claim **lista**: basta che una voce (stringa) sia uguale al valore. Qualunque altro tipo (numero, booleano, oggetto) o claim assente: non corrisponde mai;
- **percorso con i punti**: `realm_access.roles` legge `claims["realm_access"]["roles"]`. Se il nome del claim stesso contiene punti (un URL, o un client Keycloak come `my.client`) si prova prima il nome intero, poi i prefissi: `resource_access.my.client.roles` funziona senza escape;
- una regola con provider, claim o valore vuoti **non corrisponde a nessuno** (mai «vuoto = tutti»);
- **più regole** dello stesso provider che corrispondono **sommano i ruoli**; una regola di un altro provider non conta.

**Esempi**

*Tutta l'azienda con Google Workspace.* Provider `google`, claim `hd`, valore `azienda.it`, ruolo vuoto → chiunque abbia un account `@azienda.it` entra come `user`. Gli account `@gmail.com` non hanno il claim `hd` e restano fuori, anche se hanno la stessa email.

| Nome | Provider | Claim | Valore | Ruolo |
|---|---|---|---|---|
| `azienda` | `google` | `hd` | `azienda.it` | *(vuoto = user)* |

*Tutto un tenant Microsoft Entra.* Il valore è l'ID tenant (il GUID del portale Azure), non il nome del dominio.

| Nome | Provider | Claim | Valore | Ruolo |
|---|---|---|---|---|
| `tenant` | `entra` | `tid` | `3f1c9a52-7b0e-4d4f-9a3e-0d2f6b8c1e77` | `user` |

*Ruoli diversi per gruppi diversi con Keycloak.* Due regole sullo stesso provider: chi ha il ruolo del realm `employees` entra come `user`, chi ha anche `accounting` ottiene in più il ruolo `contabilita` (i ruoli si sommano).

| Nome | Provider | Claim | Valore | Ruolo |
|---|---|---|---|---|
| `dipendenti` | `keycloak` | `realm_access.roles` | `employees` | `user` |
| `amministrazione` | `keycloak` | `realm_access.roles` | `accounting` | `contabilita` |

*Ruoli del client Keycloak (non del realm).* Claim `resource_access.hexa.roles`, dove `hexa` è il client ID della riga del provider. In entrambi i casi su Keycloak va attivato «Add to ID token» sul mapper dei ruoli, altrimenti il claim non c'è.

*Microsoft Entra, App Role.* Claim `roles`, valore il nome dell'App Role assegnato all'applicazione (`Employee`). Preferibile ai gruppi: oltre circa 200 gruppi il claim `groups` non arriva più nel token.

**Se una persona non entra.** Ogni rifiuto scrive un evento «Accesso OAuth2» di tipo avviso: `NO_RULE_MATCH` (il provider ha regole ma nessuna corrisponde: controlla maiuscole, valore, e che il claim sia davvero nell'id token) oppure `NOT_LISTED` (nessuna regola per quel provider, o l'email è già di un altro utente, o il ruolo è sparito). Gli eventi non riportano i claim: per vederli si decodifica l'id token del provider (per esempio dagli strumenti per sviluppatori del provider o da un token di prova), mai incollandolo in un sito esterno.

**Modificare o togliere una regola.** I ruoli concessi da regole si riallineano a ogni accesso: cambiando valore o ruolo, o togliendo la regola, le persone già registrate perdono (o prendono) i ruoli **al loro prossimo accesso dal provider**, non subito, e non dal token «ricordami» già consegnato. Chi è già registrato continua a entrare in ogni caso: la regola è solo il modo di ammettere chi non lo è ancora.

- **Chi entra.** Un utente già registrato entra come sempre. Uno non registrato entra solo se almeno una regola del suo provider corrisponde: viene registrato (`IUserDirectory#provision`) con i ruoli delle regole e legato a `issuer`+`subject`. Senza regola che corrisponde: nessuna sessione (`NO_RULE_MATCH` negli eventi). Restano obbligatori `email_verified` e l'identita' `issuer`+`subject`; un utente disabilitato, o un'email già di un altro utente, non è riammesso dalla regola.
- **Ruoli gestiti.** I ruoli concessi da regole si riallineano a ogni accesso (`syncManagedRoles`), anche se nessuna regola corrisponde più: chi esce dal gruppo del provider li perde al prossimo accesso. Quelli dati a mano restano; in `/crud/users` i ruoli da regola hanno l'etichetta «(da regola)» e non si tolgono dal form. Togliendo una regola, i suoi ruoli spariscono dagli utenti al loro prossimo accesso.
- **`admin` solo esplicito.** Una regola che concede `admin` la può scrivere solo un amministratore, e chi non lo è non può concedere ruoli con permessi che non ha. L'ultimo amministratore abilitato non perde `admin` per una regola (avviso negli eventi).
- **Multiutenza spenta.** Le regole non si applicano: l'app è a utente singolo e chi entra è amministratore.
- **Limite noto, voluto.** Il token «ricordami» (`remember-days`, default 90) rilegge l'utente dal DB, non dal provider: togliere una persona da un gruppo ha effetto dal suo prossimo accesso dal provider. Per una revoca più rapida abbassare `remember-days` o disabilitare l'utente.

### Dove si applica e che cosa lascia passare

La decisione si applica **dentro** l'autenticazione (`AllowlistOidcUserService`), prima che la sessione sia salvata, usando solo i claim dell'id token (firma, issuer, audience e scadenza li verifica Spring Security). Con il cancello acceso passano senza accesso gli asset (`/js/`, `/css/`), la pagina di accesso, i path dei flussi OIDC e quelli dichiarati dalle librerie con `ILockExemptPaths` (con `hexa-module-pwa`: manifest, service worker, pagina offline, icone: il browser li chiede senza cookie). Il resto riceve: un redirect alla pagina di accesso (navigazione), un 401 con `HX-Redirect` (htmx, tranne se già sulla pagina di accesso) o un 401 secco (SSE, immagini, fetch).

### Sessione e token del dispositivo

L'accesso vive in due cookie. `JSESSIONID` è la sessione (inattività scorrevole `session-days`, tetto `session-max-days`, persistente se «Ricorda l'accesso» è attivo). Poiché il sistema operativo può chiudere una PWA e portarsi via il cookie di sessione, a ogni accesso il dispositivo riceve anche un **token «ricordami»** (cookie `HEXA_REMEMBER` di default, `HttpOnly`, `SameSite=Lax`, `Secure` su HTTPS), valido `remember-days` giorni (default 90, 0 = spento; variabile `HX_OAUTH2_REMEMBER_DAYS`).

**Il nome del cookie è configurabile** con `HX_OAUTH2_REMEMBER_COOKIE` (property `app.oauth2.remember-cookie`; vuoto = `HEXA_REMEMBER`). Serve quando due app stanno sullo stesso host: i cookie non distinguono la porta, quindi con lo stesso nome una app leggerebbe, scarterebbe o cancellerebbe il token dell'altra; dare a ognuna un nome diverso. Sono ammessi da 1 a 64 caratteri fra lettere, cifre, `_` e `-`, diversi dal cookie di sessione (`JSESSIONID`, o `server.servlet.session.cookie.name`): un nome non valido ferma l'avvio. Si legge all'avvio (non è un campo di `/settings`) e **cambiarlo invalida i token già consegnati**: ogni dispositivo rientra dal provider una volta e riceve il cookie col nome nuovo; il vecchio resta inerte nel browser fino alla scadenza.

- **Un token per dispositivo.** Il valore è casuale (32 byte); in `hx_oauth2_remember` c'è solo il suo SHA-256, insieme ai claim che servono a ricostruire l'identità (issuer, subject, email, nome, foto).
- **Il ripristino non scavalca il cancello.** Una richiesta senza sessione ma con il cookie viene riautenticata (`RememberMeFilter`, con lo stesso `OAuth2AuthenticationToken` di un accesso vero) solo se l'utente è ancora registrato e abilitato e, a multiutenza spenta, amministratore. Altrimenti il token si cancella e si passa dal provider. Il provider non viene interpellato.
- **Scorre, ma il tetto no.** Ogni ora d'uso fa scorrere la scadenza; `session-max-days` conta sempre dal primo accesso del dispositivo.
- **Revoca.** «Esci» cancella il token del dispositivo; disabilitare o cancellare l'utente, cambiare i provider o `HX_OAUTH2_RESET` lo rendono inservibile o lo cancellano per tutti. Il provider non può revocarlo.
- **Limiti noti.** Nessuna rotazione e nessun rilevamento del riuso: all'avvio di una PWA partono richieste parallele con lo stesso cookie. Un cookie rubato vale fino alla scadenza o alla revoca, come un `JSESSIONID` persistente. Il blocco con PIN resta sopra: una sessione ripristinata nasce bloccata.

### Con il blocco con PIN

L'ordine è: prima l'accesso OAuth2, poi, se attivo, il PIN ([Blocco con PIN](./lock-pin.md)). La pagina di sblocco non è esente dall'accesso.

### Sicurezza: che cosa è diverso da un'app con Spring Security "normale"

- La catena di filtri è di `hexa-module-oauth2`: intestazioni di default e CSRF di Spring Security sono spenti (a cancello spento non devono cambiare nulla). A cancello acceso un `SameOriginFilter` rifiuta con 403 le richieste che modificano dichiarate da un altro sito (`Sec-Fetch-Site`, o `Origin` diverso dall'host); così htmx, i `fetch` degli script e gli upload funzionano senza token.
- Il client usa authorization code con **PKCE** anche se confidenziale.
- Non si introduce Spring Security a parte: una seconda catena si scontrerebbe con questa.

### Recupero

Chiusi fuori (provider cambiato, segreto scaduto, amministratore disabilitato): `HX_OAUTH2_RESET=true` nel `.env` e riavvio; il cancello si spegne e l'evento resta negli eventi di sistema. Poi togliere la riga. Se `HX_OAUTH2_ENABLED=true` è impostata senza provider o amministratore, all'avvio compare un avviso.

### Eventi di sistema

Il modulo scrive negli eventi di sistema (sorgente «Accesso OAuth2», selezionabile nel routing dei canali di notifica): ogni accesso riuscito (informazione, senza toast), gli accessi negati (avviso), il cancello acceso o spento da `/settings` con chi lo ha fatto, la registrazione del primo amministratore da `HX_OAUTH2_ADMIN_EMAIL`, la multiutenza spenta, il reset all'avvio e i guasti del provider (discovery, scambio del codice, token «ricordami»). Mai il token, il segreto del client o il cookie del dispositivo.

### Testare

Mai contro un provider vero: `hexa-module-oauth2` prova il flusso intero con un provider OIDC finto in-process (discovery, JWKS, endpoint dei token con una chiave RSA generata). Il login vero con Google/Microsoft e il comportamento dietro un reverse proxy o nella PWA installata si provano a mano.

## Interni (per chi modifica hexa)

Cancello opzionale OIDC che lascia entrare SOLO utenti registrati e abilitati (`/crud/users`, `hx_user`): nessuna lista di email o domini (migrazione `V2026_10_10_1030__registered_users_only`: le email esatte salvate diventano amministratori, i domini si perdono). Spring Security c'e' SOLO con questo modulo e la sua `SecurityFilterChain` (`OAuthSecurityConfig`) e' l'unica: non aggiungerne altre.
- **Spento = invisibile**: catena statica, interruttore = dato in memoria (`IOAuthAccess#isEnabled`, letto a ogni richiesta). A cancello spento intestazioni di default e CSRF di Spring Security DISABILITATI, nessuna richiesta cambia (`Oauth2GateOffTest`). Acceso il CSRF e' `SameOriginFilter` (`Sec-Fetch-Site`, altrimenti `Origin` contro `Host`/`X-Forwarded-Host`), mai il token: romperebbe POST htmx, `fetch` keepalive, `/lock/touch`, upload della maschera.
- **Sessione**: `SessionLifetimeFilter` (cancello acceso, utenti autenticati): `session-days` (inattivita' scorrevole, 30), `session-max-days` (tetto dal primo accesso, 0 = nessuno), `session-remember` (`JSESSIONID` con Max-Age, ri-emesso al piu' ogni ora); campi di `Oauth2ConfigModule`, letti a ogni richiesta, env `HX_OAUTH2_SESSION_DAYS`, `HX_OAUTH2_SESSION_MAX_DAYS`, `HX_OAUTH2_SESSION_REMEMBER`. I token del provider non si usano dopo l'accesso. Sessioni persistenti su `data/sessions` (`core.yml`): gli attributi devono restare `Serializable`.
- **Token «ricordami»** (`IRememberedLogins`, `RememberedLoginService`, `hx_oauth2_remember`; `remember-days` 90, 0 = spento, `HX_OAUTH2_REMEMBER_DAYS`): il sistema chiude una PWA e porta via il cookie di sessione. E' un token dell'app (il provider non si interpella piu'), cookie `HEXA_REMEMBER` (nome da `HX_OAUTH2_REMEMBER_COOKIE`/`app.oauth2.remember-cookie`, letto all'avvio da `EnvOAuthSettings#cookieName` — vuoto = default, non valido = avvio fermo — e portato da `IOAuthEnvironment#rememberCookieName` alla sola istanza di `RememberCookie` che `OAuthSecurityConfig` passa a filtri e handler; i cookie ignorano la porta: due app sullo stesso host hanno bisogno di nomi diversi; cambiarlo invalida i token gia' consegnati) (`HttpOnly`, `SameSite=Lax`, `Secure` su HTTPS; mai `JSESSIONID`: `changeSessionId` non lo tocca) da `RememberLoginSuccessHandler`, UNO PER DISPOSITIVO. 32 byte `SecureRandom`; in DB solo SHA-256 + claim (issuer, subject, email, name, picture, registrationId). `RememberMeFilter` (dopo `SameOriginFilter`, prima di `SessionLifetimeFilter`, spento a cancello spento) riautentica con un `OAuth2AuthenticationToken`/`OidcUser` ricostruito (unico tipo che `OAuthAuthenticationProvider` e `OAuthUserAdvice` riconoscono), salva il contesto e fa `changeSessionId`. **Non scavalca il cancello**: a ogni ripristino rilegge l'utente (`IUserDirectory#resolve`: registrato e abilitato; a multiutenza spenta anche amministratore), senza scrivere accessi ne' eventi; se non vale si cancella token e cookie. Scorrimento: la sessione porta l'id (`hexa.oauth2.rememberId`) e il tick orario di `SessionLifetimeFilter` sposta la scadenza e ri-emette il cookie (il token si presenta solo senza sessione: senza, scadrebbe anche per chi usa l'app ogni giorno). `session-max-days` conta dal `createdAt` del token e il ripristino lo propaga a `LOGIN_AT`. Revoca: logout (`RememberLogoutHandler`, anche senza sessione: sennò il redirect alla pagina di accesso ri-autenticherebbe), utente disabilitato/non ammesso (alla prossima richiesta senza sessione), cambio provider (listener), `HX_OAUTH2_RESET` (`OAuthStartupRunner`). Un guasto dello store si registra e si prosegue da anonimi. **Limiti noti, voluti**: nessuna rotazione e nessun rilevamento del riuso (all'avvio di una PWA partono richieste parallele con lo stesso cookie: la seconda sembrerebbe un furto), quindi un cookie rubato vale fino a scadenza o revoca (come un `JSESSIONID` persistente) e Google non puo' revocarlo; il PIN resta sopra (sessione ripristinata = bloccata). Sta qui e non nel core/PWA perche' dipende da Spring Security e dall'identita' OIDC. Non verificato dal vero: PWA installata, dietro proxy.
- **Fallisce CHIUSO**: acceso senza provider o senza un amministratore che possa entrare, nessuno entra. Da UI accendere richiede provider, amministratore (registrato e abilitato, o l'email di `HX_OAUTH2_ADMIN_EMAIL` se non ce n'e' ancora) E un accesso di prova riuscito (riga di `hx_oauth2_login`, scritta da `authorize`, svuotata al cambio provider); acceso non si toglie l'ultimo provider. Precondizioni in `IOAuthAccess#checkChange`, chiamata da `Oauth2ConfigModule#validate` (tutto-o-niente). Recupero: `HX_OAUTH2_RESET=true` (`OAuthStartupRunner`) spegne il cancello e scrive l'evento. `HX_OAUTH2_ENABLED=true` e' AUTOREVOLE: accende senza precondizioni (responsabilita' del deployer), la UI non lo spegne, se incompleto scrive un avviso.
- **Configurazione**: variabili `HX_OAUTH2_*` (`EnvOAuthSettings`, placeholder annidati, nessun yml; `app.oauth2.*` prevalgono): `ENABLED`, `RESET`, `PROVIDER` (`google` = issuer implicito, vuoto = OIDC generico), `ISSUER_URI`, `CLIENT_ID`, `CLIENT_SECRET`, `TITLE`, `ADMIN_EMAIL`, `REMEMBER_COOKIE`. Il provider d'ambiente (slug `google` o `sso`) e' VIRTUALE e in sola lettura: segreto mai salvato, loggato o nel Model (`EnvProvider#toString`). Il resto (interruttore, provider come righe `COLLECTION`, sessione) e' `Oauth2ConfigModule`; `oauth2-settings :: extra` (stato, checklist, «Esci», riquadro in sola lettura del provider d'ambiente) e `oauth2-settings :: row` (`IConfigModule#rowFragment`: in ogni riga salvata indirizzo di ritorno, «Prova accesso», nascosto con modifiche non salvate, e avviso di duplicato) prendono i dati lazy dal model via `OAuthSettingsAdvice` (un `@ModelAttribute` eager girerebbe prima del salvataggio). Un backup ripristinato con altra chiave di cifratura non apre il segreto del client: `HX_OAUTH2_RESET=true`.
- **Segreti**: il segreto del client da UI e' di tipo `OAUTH2_CLIENT` (campo `SECRET` di una riga `providers`, nome `oauth2/providers/<slug>/client-secret`, `managed`, `OAuthSecretTypes`; `IOAuthProviders#clientSecret` lo da' a `DynamicClientRegistrations`); `SecretService` aggrega TUTTI i bean `ISecretTypeCatalog`. Mai in log, eventi, toast o Model.
- **Chi entra**: la decisione e' DENTRO l'autenticazione (`AllowlistOidcUserService`, lancia `OAuth2AuthenticationException` prima che il contesto sia salvato), solo con l'id token (niente userinfo). Logica in `OAuthAccessService#decide` (senza tipi Spring Security; `EmailPolicy`: trim+minuscolo, `email_verified` obbligatorio): entra un registrato abilitato (`IUserDirectory#signIn` lega `issuer`+`subject` al primo accesso; un'altra identita' con la stessa email e' respinta). A multiutenza spenta chi entra agisce da amministratore (`LOCAL`): entra solo un amministratore registrato. **Bootstrap**: email verificata = `HX_OAUTH2_ADMIN_EMAIL` (o `app.oauth2.admin-email`) e nessun amministratore abilitato => `IUserDirectory#registerFirstAdministrator` la registra `admin` e la lega (mai se un amministratore esiste, mai a multiutenza accesa, mai se l'email e' gia' di un utente). Un rifiuto scrive `loginDenied` senza dire il motivo all'utente.
- **Regole di ammissione** (`rules`, campo `COLLECTION` di `Oauth2ConfigModule`, riga = `name`/`provider`/`claim`/`value`/`role`; max 20; nessuna variabile d'ambiente): `AccessRule` e `ClaimRules` (domain, puri: i claim sono la `Map` dell'id token; corrispondenza per uguaglianza o contenimento, percorso con punti con prova dei prefissi; regola incompleta o claim di tipo inatteso = mai). `AllowlistOidcUserService` passa a `IOAuthAccess#authorize(AccessRequest)` lo slug del provider (`ClientRegistration#getRegistrationId`), il nome e i claim; `OAuthAccessService#decide` (solo a multiutenza accesa): utente trovato = `syncManagedRoles` SEMPRE (anche con l'insieme vuoto, altrimenti non si toglierebbe nulla) e ricarica l'utente se i ruoli cambiano; utente non trovato e regole che corrispondono = `provision` (email esistente, ruolo inesistente o disabilitato = `NOT_LISTED`); nessuna corrispondenza ma regole per quel provider = `NO_RULE_MATCH`. A multiutenza spenta niente JIT ne' sync. Nel core: tabella `hx_user_managed_role` (sottoinsieme di `hx_user_role`: una colonna sulla stessa tabella verrebbe riscritta da `AppUser#update`, che fa `clear()`+`addAll()`), `AppUser#replaceRoles`, `UserService#update` non toglie i ruoli gestiti. `Oauth2ConfigModule#validate` (`validateRules`): il provider deve esistere (riga proposta o d'ambiente), il ruolo pure, e per le regole NUOVE o cambiate chi salva deve essere amministratore se concede `admin` o coprire i permessi del ruolo (stessa regola di `IUserAdmin`: senza, `settings:oauth2` basterebbe per creare amministratori). Eventi: INFO `userProvisioned`, `rolesSynced`; WARN `adminFromRule`, `lastAdminKept`; mai claim o token. **Guida nella UI**: le colonne sono `TEXT` generate dal core (una `SELECT` con le opzioni dei provider e dei ruoli non e' possibile: `fields()` e' statico e leggere i provider da li' rientrerebbe in `ModuleConfigService`), quindi i suggerimenti stanno in `oauth2-settings :: extra` (riquadro `#oauth2-rules-help`, dati da `OAuthSettingsAdvice#getProviderSlugs`/`getRoleNames`): `datalist` per provider e ruolo e segnaposto agganciati dallo script Alpine ai campi `rules.<riga>.<colonna>`, piu' il link al capitolo `accesso-oauth2` del manuale (portato dal modulo con `Oauth2ManualContributor`, parte ADMIN; visibile con `manual:read`). E' un suggerimento, non un controllo: la validazione resta `Oauth2ConfigModule#validateRules`. Test: `ClaimRulesTest`, `OAuthAccessServiceTest`, `Oauth2ConfigModuleTest`, `Oauth2ClaimRulesTest` (flusso OIDC vero, `FakeOidcProvider#extraClaims`), `ManagedRolesTest` (core).
- **Provider dinamici**: `DynamicClientRegistrations` (`ClientRegistrationRepository`, impostazioni + ambiente): discovery `<issuer>/.well-known/openid-configuration` col `RestClient.Builder` iniettato (`RestRemoteClient`, `remote.call`), controllo che l'`issuer` coincida, cache 10 min svuotata da `ModuleConfigChangedEvent`; un guasto si registra (`OAuthEventSource.OAUTH2`) e il provider risulta assente. **Duplicati** (`ProviderDuplicates`, `IOAuthProviders#duplicates`): stesso issuer normalizzato (spazi e `/` finali tolti) e stesso client id; l'originale e' il primo dell'elenco (l'ambiente, se c'e'). `Oauth2ConfigModule#validate` rifiuta (`oauth2.error.duplicateProvider`) solo le righe NUOVE o con issuer/client id cambiati rispetto a `change.current()`: `validate` vede tutto il modulo, e un duplicato gia' salvato non deve impedire di cambiare il resto. Quelli esistenti li segnalano `oauth2-settings :: row` (avviso con il rimedio nella riga che ripete, via `OAuthSettingsAdvice#duplicateOf`: il duplicato e' sempre una riga, perche' l'ambiente viene per primo) e `OAuthStartupRunner` (WARN `oauth2DuplicateProvider`). Il provider d'ambiente resta in sola lettura: la UI non lo nasconde, il rimedio e' togliere le variabili. PKCE sempre. Avvio da `/oauth2/start/{slug}` (verifica la registrazione, poi il flusso Spring); ritorno `{baseUrl}/login/oauth2/code/{slug}` (dietro proxy serve `server.forward-headers-strategy=framework`).
- **Percorsi**: esenti `/js/**`, `/css/**`, `/error`, `/favicon.ico`, `/oauth2/login`, `/oauth2/start/*`, `/oauth2/authorization/*`, `/login/oauth2/code/*` e TUTTI i path `ILockExemptPaths` (il browser li chiede senza cookie). `/unlock` NON e' esente: prima OAuth2, poi PIN. `OAuthEntryPoint` ripete le regole del PIN; la `RequestCache` salva solo navigazioni GET (mai fetch o SSE).
- **Eventi** (`OAuthEventSource.OAUTH2`, `OAuthEventSources`, `events.source.OAUTH2`): passano da `ISystemEvents` in `OAuthAccessService` (mai in un adapter, salvo i guasti): INFO `loginSucceeded` (soggetto `oauth2:user:<email>`, niente toast), WARN `loginDenied` (anche id token senza `iss`: `Reason.ISSUER_MISSING`, deciso dal servizio), INFO `gateEnabled` / WARN `gateDisabled` con chi (`ICurrentUser` via `ObjectProvider`: il modulo implementa `IAuthenticationProvider`, un riferimento diretto rischia un ciclo), WARN `firstAdministrator`, `multiUserOff`, reset e ambiente incompleto, guasti di discovery e «ricordami». **`ModuleConfigChangedEvent#keys` NON sono le chiavi cambiate** ma tutte quelle inviate dal form (`BOOL` e `COLLECTION` ci sono sempre): la transizione si ricava confrontando lo stato in memoria PRIMA del salvataggio (`reportGateChange`); con `HX_OAUTH2_ENABLED`/`RESET` non c'e' transizione (decide l'ambiente). Mai token, segreto o cookie «ricordami» in un evento.
- **Test**: provider OIDC FINTO in-process (`FakeOidcProvider`: discovery, JWKS, RSA generata) in `com.example.oauth2host`; mai un provider vero. Non verificato dal vero: Google/Microsoft, redirect URI dietro reverse proxy a sottopercorso, PWA installata.
