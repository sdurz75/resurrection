# Guida di sviluppo di hexa

L'UNICA sorgente di verita' per chi sviluppa, persone e agenti: chi MODIFICA hexa (librerie, moduli, archetype) e chi USA hexa in un host. Un file per sottosistema, ciascuno con due sezioni: **«Uso in un host»** (come si usa o si estende da un'app) e **«Interni (per chi modifica hexa)»** (invarianti, scelte deliberate, limiti noti, test). Dove manca un lato la sezione non c'e'.

La cartella sta in `docs/guida/` di hexa e l'archetype ne porta una copia in ogni app generata (e il `hexa-demo-host` la legge da qui): e' documentazione di repository, NON e' nel classpath, non e' servita da `/manual` e l'assistente di chat non la legge. Il manuale dell'app (`manual/<lingua>/01-uso/`) e' solo per l'utente. I link di queste pagine restano dentro la cartella (lo verifica `DocsTreeTest`): gli altri file si citano per percorso.

## Cosa sono le librerie e come si usano

**hexa-core** fornisce l'infrastruttura di una webapp hypermedia-first (Spring MVC, Thymeleaf, htmx, Alpine): layout e componenti, registro degli eventi di sistema, segreti cifrati, storage dei binari, backup (anche da `/backup`, con la modalità manutenzione), push SSE, manuale online, utenti e permessi. I moduli opzionali (`hexa-module-ai`, `-tavily`, `-pwa`, `-oauth2`, `-dbconsole`, `-apitoken`, `-mail`, `-telegram`, `-opensearch`) si aggiungono sopra e il core non dipende mai da loro: elenco in [moduli](./moduli.md). L'app e' un host che dipende dai jar tramite `hexa-bom` (versione dalla proprieta' `hexa.version`); un'autoconfigurazione registra i sottosistemi e l'host si innesta in tre modi: implementando le SPI (`port.in`), riempiendo gli slot dei template, fornendo configurazione e bundle di messaggi. Il modello da copiare e' la slice `example/` dell'host. Le API pubbliche: `docs/API.md`.

## Percorso di lettura

1. [architettura](./architettura.md): esagoni, regole dei test di architettura, punti di estensione, checklist per una nuova feature.
2. [estensioni-e-configurazione](./estensioni-e-configurazione.md), [storage-segreti-backup](./storage-segreti-backup.md), [convenzioni-web](./convenzioni-web.md) e [catalogo-fragment](./catalogo-fragment.md): la base di ogni app.
3. Il sottosistema che si tocca (tabella sotto), poi [testare](./testare.md) e [ricette](./ricette.md).
4. [riferimento](./riferimento.md) per variabili, comandi e recupero.
5. Prima di alzare `hexa.version` in un host: [aggiornamenti](./aggiornamenti.md), le voci successive alla versione di partenza.

Quando cambi un sottosistema aggiorna insieme: la sua pagina qui, `docs/API.md` se cambia una porta, `llms.txt`, il manuale utente se cambia cio' che l'utente vede.

## Indice per sottosistema

| Pagina | Argomento | Test / altro |
|---|---|---|
| [architettura.md](./architettura.md) | Esagoni, regole `ArchitectureTest`, punti di estensione, autoconfigurazione, `HX_*`, config, filosofia/stack, checklist feature, test | `ArchitectureTest`, `SourceImportsTest`, `ApiIndexTest` |
| [moduli.md](./moduli.md) | Elenco moduli, redesign mobile, shell responsive, impostazioni e ricerca mobile, demo host | `docs/TEMPLATE.md`, `docs/design/*` |
| [estensioni-e-configurazione.md](./estensioni-e-configurazione.md) | `ILayoutContributor`, slot, menu «Gestione», `IConfigModule`/`/settings`, logo dell'app (`static/brand/`) | `HeaderCenterSlotTest`, `SettingsMobileTest`, `BrandLogoTest`, `BrandLogoHostTest`, `BrandLockExemptionsTest` |
| [authz.md](./authz.md) | Utenti, ruoli, permessi, multiutenza, push per destinatario, `IDataScope` | `AuthzServicesTest`, `AuthzWebTest`, `ManagedRolesTest` |
| [crud.md](./crud.md) | `ICrudDefinition`, hook, modifica in linea, strumenti di riga, pagine di CRUD | `CrudServiceTest`, `CrudHostTest`; `docs/crud-migrazione.md` |
| [galleria.md](./galleria.md) | `IGallerySource`, contratto web, griglia incorporata | `GalleryServiceTest`, `GalleryHostTest` |
| [jobs-e-task.md](./jobs-e-task.md) | `IJob`/`JobService`, `ITask`/`TaskService` | `JobServiceTest`, `TaskServiceTest` |
| [lock-pin.md](./lock-pin.md) | PIN per utente, cancello lato server, recupero | `LockInterceptor` test |
| [oauth2.md](./oauth2.md) | Cancello OIDC, «ricordami», bootstrap, fail-closed, ammissione e ruoli da claim | `FakeOidcProvider`, `Oauth2GateOffTest`, `ClaimRulesTest`, `Oauth2ClaimRulesTest` |
| [apitoken.md](./apitoken.md) | Token Bearer per script, filtro, esenzione dai cancelli | `ApitokenHostTest` |
| [notifier-mail-telegram.md](./notifier-mail-telegram.md) | Pipeline notifier, canali email, Telegram e OpenSearch | `NotifierHostTest`, `MailHostTest`, `TelegramHostTest`, `OpensearchHostTest` |
| [proxy.md](./proxy.md) | Seam HTTP, regole, relay TLS, `IProxyScope`, prova di instradamento | `ProxyPathsTest`, `ProxyCrudHostTest`, `ProxyLabelsTest` |
| [truststore.md](./truststore.md) | Certificati self-signed da UI, trust manager dinamico | `ProxyTrustSeamTest`, `X509CertificateReaderTest`, `TrustedCertificateServiceTest`, `JakartaMailTransportTest`, `TelegramBotClientTest`, `OpensearchClientTest`, `ArchitectureTest` |
| [theme.md](./theme.md) | Colori e forma dell'app da `/settings`: tavolozze pronte (`high-contrast`, `sepia`, `ocean`, `purple`, `trenolive`) o personalizzate, contrasto AA, variabili `--hexa-*`; il logo non e' del tema | `ThemeHostTest`, `ThemePaletteTest`, `ThemeTokensMatchConfigTest` |
| [pwa-dbconsole.md](./pwa-dbconsole.md) | Service worker, manifest; console H2 protetta | `DbConsoleHostTest` |
| [ai.md](./ai.md) | Tool di sistema della chat, immagini dei turni precedenti per i tool (`IChatAttachments`), completamento strutturato su Anthropic (`ILlmCompletion`, tetti e consumi), traccia di esecuzione per risposta, indice vettoriale, documenti condivisi, filtri di ricerca, basi di conoscenza (RAG) | `SystemToolsTest`, `ChatMemoryServiceTest`, `DeepChatTraceTest`, `ChatTraceJsonTest`, `ChatUnpromptedTurnTest`, `ChatOutcomeDuringTurnTest`, `ChatUnpromptedStateStoreTest`, `VectorIndexerTest`, `KnowledgeFlowTest`, `KnowledgeLocalEmbeddingStartupTest`, `AnthropicMessagesClientTest`, `AnthropicChatTest`, `LlmCompletionServiceTest`, `LlmCompletionWiringTest`, `LlmUsageStoreTest`, `SearchOwnershipTest`, `HostLlmCompletionRuleTest`, `ChatAttachmentsTest`, `DeepChatAttachmentsTest`, `ChatAttachmentsWiringTest` |
| [tavily.md](./tavily.md) | Ricerca web dell'assistente sull'API di Tavily (`hexa-module-tavily`, fornitore di `IWebSearchProvider`) | `TavilySearchClientTest`, `TavilyHostTest`, `ProxyLabelsTest` |
| [storage-segreti-backup.md](./storage-segreti-backup.md) | Storage locale/WebDAV, segreti, Flyway, backup (riga di comando e pagina `/backup`), manuale | `FlywayLibrariesMigrationTest`, `BackupProfileContextTest`, `BackupFromUiTest`, `BackupRestoreServiceTest`, `ArchiveCheckTest`, `ManualContentTest` |
| [manutenzione.md](./manutenzione.md) | Modalità manutenzione (`IMaintenance`): cancello prima di Spring Security, pagina senza database, `IMaintenanceParticipant` per i thread propri, riavvio controllato (codice 3) | `MaintenanceServiceTest`, `MaintenanceGateTest`, `BackupResumeAtStartupTest` |
| [convenzioni-web.md](./convenzioni-web.md) | Thymeleaf, bottoni, select, i18n e lingua per utente, errori remoti, notifiche, chat | `TemplateLayeringTest`, `ArchitectureTest`, `UserLocaleServiceTest`, `UserLocaleResolverTest`, `LocalePreferenceTest` |
| [catalogo-fragment.md](./catalogo-fragment.md) | Catalogo di TUTTI i fragment di `fragments/core` (parametri e uso) | `TemplateLayeringTest` |
| [testare.md](./testare.md) | Come si testa un host e hexa: test di architettura, rendering, Docker | `ArchitectureTest`, `PagesRenderingTests` |
| [ricette.md](./ricette.md) | Liste di controllo per le attivita' tipiche (nuova pagina, entita', servizio remoto...) | — |
| [aggiornamenti.md](./aggiornamenti.md) | Cosa fare in un host quando si alza `hexa.version` (una voce per modifica, dalla più recente) | — |
| [riferimento.md](./riferimento.md) | Variabili d'ambiente, comandi del jar (`export`, `import`, `set-pin`...), recupero | — |

Altri riferimenti (fuori da questa cartella): `docs/design/design-responsive.md` (autorevole per il layout), `docs/design/design-mappa-repo.md` (dove sta cosa, divergenze aperte), kit UI per gli host `docs/design/claude-ui.md`, `docs/TEMPLATE.md` (creare un host), `docs/API.md`.

I test citati si trovano con `git ls-files | grep <Nome>`; quelli `@SpringBootTest` stanno in `hexa-integration-tests` o negli host di prova `com.example.*` dei moduli.
