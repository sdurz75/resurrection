# Certificati fidati

Sottosistema del core (`core.truststore`): certificati X.509 aggiunti da UI che i client TLS accettano oltre al truststore della JVM. Manuale: `manual/it/01-uso/04-certificati-fidati.md`. Gemello per l'uscita HTTP: [proxy](./proxy.md) (stesso seam, stesso schema di enforcing e di guasti).

## Uso in un host

Un amministratore con il permesso `truststore:manage` aggiunge da `/crud/trusted-certificates` (menu «Gestione» → «Certificati fidati») certificati X.509 che i client TLS dell'app accettano **oltre** al truststore della JVM: niente `keytool` e niente riavvio. Vale per ogni client che nasce da hexa; questa guida dice cosa fare per i tuoi.

### Cosa copre e cosa no

- **Client HTTP**: ogni `RestClient.Builder` iniettato e ogni client etichettato ricevono da soli la fiducia (la applica il seam delle proxy, vedi [Proxy HTTP](./proxy.md)). Nel tuo client non scrivi nulla: usa il builder iniettato, come sempre.
- **SMTP** (`MailTrust`) e **relay delle proxy https** (`ProxyTrust`): usano la stessa fiducia.
- **Non coperti**: client che costruiscono un proprio stack (vietato dalle regole di architettura)) e l'SDK OpenAI (chat ed embedding: OkHttp, usa il truststore della JVM). Per questi la CA va ancora importata nel truststore della JVM.
- Il nome host resta SEMPRE verificato: un certificato non rende fidato un host che non nomina (SAN). Non esiste un «fidati di tutto».

### Se scrivi codice che apre connessioni TLS fuori da `RestClient`

Inietta la porta `ITlsTrust` (`core.truststore.port.in`): `trustManager()` restituisce un `X509TrustManager` STABILE (legge i certificati a ogni verifica, non va ricostruito quando cambiano) e `context()` un `SSLContext` che lo usa. Non costruire un contesto che si fida di tutto.

### Guasti di certificato

Come la proxy ha i suoi guasti, un certificato non fidato, scaduto o che non nomina l'host è un guasto da **configurare**, mai da ritentare. `TlsFailures#isCertificateProblem(errore)` (kernel) lo riconosce per TIPO nella catena delle cause, mai per testo, e `TlsFailures.UNTRUSTED_KEY` è il messaggio che dice dove aggiungere il certificato. `RestClientTranslator` (quindi ogni client che usa `remote.call`) lo fa già; un client che classifica i propri errori lo controlla PRIMA del ramo «rete = transitorio». Il guasto lo registra il servizio chiamante, con la sua sorgente. Stesso schema per gli header di risposta troppo lunghi: `HttpFailures` ([proxy](./proxy.md#header-di-risposta-lunghi)).

### Regole di architettura

Contesti TLS, trust manager e default globali (`SSLContext.getInstance/setDefault`, `TrustManagerFactory`, `HttpsURLConnection.setDefault*`, provider di sicurezza) sono vietati nel codice dell'host dall'`ArchitectureTest` generato (`HexaArchitectureRules`), come gli stack HTTP propri ([27](./proxy.md)): si riceve `ITlsTrust`.

### Per i test

Un test che ha bisogno di fidarsi di un certificato di prova sostituisce il bean `ProxyTrust`/`MailTrust` (come per le proxy https), oppure implementa `ITlsTrust`. `ITrustedCertificates` aggiunge, abilita e rimuove i certificati; i rifiuti attesi (PEM non valido, chiave privata, scaduto, duplicato) sono `TrustedCertificateException` con la chiave di bundle `truststore.error.*`.

### Limiti da conoscere

- Una rimozione vale per le connessioni NUOVE: una connessione aperta, o una sessione TLS ripresa dalla cache del client, resta valida fino alla chiusura o alla scadenza.
- Se i certificati non sono leggibili dal database (per esempio prima di Flyway) si usa il solo truststore della JVM: meno fiducia, mai di piu'.

## Interni (per chi modifica hexa)

- **Cosa e'**: sottosistema del core (`hx_trusted_certificate`, un X.509 per riga, PEM normalizzato, fingerprint SHA-256 unico, alias unico) con CRUD `/crud/trusted-certificates` (`TrustedCertificateCrud`, gruppo Configurazione, permesso `truststore:manage`, MAI di base). Il PEM e' pubblico: non e' un segreto, nessun `IImageStorageService`/`IBlobReferences`; il backup prende la tabella da solo.
- **Fiducia additiva**: `DynamicTrustManager` (un `X509ExtendedTrustManager` UNICO) accetta una catena se la accetta il truststore della JVM O l'insieme dei certificati abilitati; l'errore riportato e' quello della JVM. Mai «fidati di tutto»; la verifica del nome host resta del client: le varianti `Socket`/`SSLEngine` si inoltrano sempre ai delegati (quella senza la salterebbe).
- **Rilettura**: `DynamicTrustEngine` legge i certificati in modo PIGRO alla prima verifica dopo `invalidate()` (generazione, come `ModuleProxyConfig`); mai alla costruzione (i bean HTTP nascono prima di Flyway). Lettura fallita = sola JVM, senza mettere in cache il guasto (solo log: e' un caso atteso prima di Flyway e registrarlo passerebbe dal DB e dal notifier, cioe' da una verifica TLS). Nessuna cache per istanza: un solo processo.
- **Dove si applica**: (1) il seam, `ProxyingRequestFactoryBuilder#build(settings, label)`, mette in `HttpClientSettings` un `SslBundle` col trust manager dinamico (`SslManagerBundle.from(TrustManager...)`) se l'host non ne ha scelto uno (`spring.http.clients.ssl.bundle` prevale); tutte le factory etichettate e la prova di instradamento ereditano. (2) `ProxyTrust` (relay https) e `MailTrust` (SMTP) sono lo stesso wrapper sottile: `ITlsTrust#context()`, oppure `TlsContexts#jvmDefault()` (kernel) con i costruttori senza argomenti, il caso «solo JVM» dei test e sostituibile con una CA di prova. Altro codice con TLS proprio inietta `ITlsTrust`.
- **Guasti** (come `ProxyFailures` per le proxy, ma senza tipo di eccezione proprio): `TlsFailures#isCertificateProblem` (kernel) riconosce per TIPO, mai per testo (`CertificateException`, `CertPathBuilderException`, `CertPathValidatorException` nelle cause: non fidato, scaduto o host non nominato) un guasto di certificato. `RestClientTranslator`, `OpensearchClient`, `TelegramBotClient` e `JakartaMailTransport` lo trasformano in un guasto da CONFIGURARE (mai ritentato) col messaggio `truststore.error.untrusted` (`TlsFailures.UNTRUSTED_KEY`, bundle del core), che dice dove aggiungere il certificato. Il guasto lo registra il servizio chiamante sotto la propria sorgente (il certificato e' una proprieta' del servizio remoto, non un servizio a se'); `TRUSTSTORE` resta la sorgente del solo registro delle modifiche. Un client nuovo che classifica i propri errori usa `TlsFailures` prima del ramo «rete = transitorio».
- **Validazione** (`X509CertificateReader`, `TrustedCertificateService`): un solo certificato X.509 per PEM; un PEM con una chiave privata e' rifiutato prima di ogni altra cosa e mai riecheggiato; scaduti, duplicati (fingerprint) e alias gia' usati rifiutati. I CA sono ammessi ma segnalati nella lista.
- **Registro**: aggiunta, attivazione, disattivazione e rimozione = `ISystemEvents#info` (sorgente `TRUSTSTORE`, subject `truststore:<id>`, solo alias e primi 16 caratteri del fingerprint).
- **Enforcing** (ArchUnit): `noTlsTrustBuiltOutsideTheTruststore` (`TlsTrustRules`: `SSLContext.getInstance/getDefault/setDefault`, `TrustManagerFactory.getInstance`, `HttpsURLConnection.setDefault*`, `Security.addProvider/insertProviderAt` solo in `core.truststore.adapter.out.tls` e `core.kernel.remote`; per gli host in `HexaArchitectureRules`, senza eccezioni; `hexa-test-support` escluso), non vacuita' `theTruststoreReallyBuildsTheTlsContext`. Gemella di `noHttpStackOutsideTheProxySeam`: una violazione si corregge nel codice.
- **Confini**: gli SDK OpenAI (chat ed embedding) e Anthropic (chat, strumenti e visione con `HX_LLM_PROVIDER=anthropic`), entrambi OkHttp, NON usano questa fiducia (restano sul truststore della JVM; l'SDK accetta un customizer di `OpenAiHttpClientBuilderCustomizer`, da valutare). Una rimozione non chiude connessioni in pool ne' invalida le sessioni TLS riprese dei client gia' costruiti (provato: serve un client nuovo). Nessun `SSLContext.setDefault` ne' provider di sicurezza globale (OkHttp e Reactor non leggono il default dal contesto).
- **Test**: `X509CertificateReaderTest`, `TrustedCertificateServiceTest`, `ArchitectureTest` (regole TLS), `OpensearchClientTest`/`TelegramBotClientTest`/`JakartaMailTransportTest` (messaggio per un certificato non fidato), `ProxyTrustSeamTest` (server https con self-signed: rifiutato, aggiunto senza ricostruire il client, rimosso; nome host non coperto rifiutato), `AuthzWebTest` (403 su `/crud/trusted-certificates`).
