# Ricerca web con Tavily (hexa-module-tavily)

Modulo opzionale sopra `hexa-core` e `hexa-module-ai`: il fornitore della ricerca web dell'assistente (tool `searchWeb`, toolkit `web`) sull'API di [Tavily](https://tavily.com), a crediti per richiesta. La chat non conosce Tavily: usa la SPI `IWebSearchProvider` di hexa-module-ai, che questo modulo implementa (vedi [ai](./ai.md), «Ricerca web»).

## Uso in un host

**Dipendenza.** Si aggiunge `hexa-module-tavily` (versione dal BOM) accanto a `hexa-module-ai`. Non servono file da importare né codice. Nell'archetype c'è il flag `-DuseTavily=true`, valido solo con `useAi=true`: aggiunge la dipendenza, la riga in `spring-devtools.properties`, la variabile commentata nel `.env.example` e la voce in `CLAUDE.md`. In un host esistente queste cose si aggiungono a mano, compresa la riga `restart.include.hexa-module-tavily=/hexa-module-tavily-[\\w\\d.\\-]+\\.jar`.

**Cosa cambia.**
- **Con il modulo**: il modello vede il tool `searchWeb` e la sua sezione di prompt, e `IWebSearch#available()` è vero.
- **Senza il modulo** (e senza un altro `IWebSearchProvider`): il tool non c'è, e `IWebSearch#search` lancia `WebSearchUnavailableException`. Questo vale anche per un job dell'host che usa `IWebSearch`.

**Configurazione.**
- `HX_TAVILY_API_KEY` è la chiave. È un parametro di deploy, ha una variabile e sta in [riferimento](./riferimento.md). Senza la chiave nessuna richiesta parte: la ricerca risponde che non è configurata, con un errore `CONFIGURATION` registrato dal tool.
- `tavily.country` è il paese dei risultati, con il nome inglese minuscolo (es. `italy`).
- `tavily.language` è la lingua dei risultati, in ISO 639-1 (es. `it`).
- `tavily.base-url` è l'indirizzo dell'API (default `https://api.tavily.com/`).

`tavily.country`, `tavily.language` e `tavily.base-url` stanno nell'`application.yml` dell'host, senza variabile. Paese e lingua vuoti non vengono inviati.

**Costi.**
- Ogni ricerca è una ricerca `basic`, che costa 1 credito.
- Il tool fa al più 3 ricerche per turno e nessuna nei turni non richiesti.
- Il client non ritenta mai.

**Proxy.** Il traffico passa dalla factory con etichetta `websearch` di `core.proxy`: una regola di `/crud/proxies` con client `websearch` vale per Tavily (vedi [proxy](./proxy.md)).

**Test dell'host.** Mai l'API vera. Per gli `@SpringBootTest` basta lasciare vuota `HX_TAVILY_API_KEY`: nessuna richiesta parte.

## Interni (per chi modifica hexa)

- **Package** `com.trenolab.hexa.tavily.search` (un solo sottosistema):
  - `adapter/out/http`: `TavilySearchClient`, che implementa `IWebSearchProvider` ed estende `RestRemoteClient` con prefisso `tavily`, `RetryPolicy.NONE`; poi `TavilySearchException`, `TavilySearchRequest` e `TavilySearchResponse`.
  - `adapter/out/i18n/TavilyMessagesConfig`: il bundle `messages-tavily`.
  - Non ci sono `domain`, `application` né porte proprie: il modulo è soltanto un adapter della SPI di ai.
- **Dipendenze.**
  - È l'unico modulo opzionale che conosce hexa-module-ai, e solo `ai.chat.port.in` e i `domain`: `IWebSearchProvider`, `WebSearchResult`, `AiEventSource.WEB_SEARCH`.
  - `ArchitectureTest.tavilyKnowsOnlyCoreAndAi` vieta le altre librerie opzionali.
  - `ArchitectureTest.otherLibrariesDoNotKnowTavily` vieta che il core, ai o un altro modulo conosca tavily.
  - `SourceImportsTest` ammette l'eccezione tavily → ai.
- **Autoconfigurazione.** `HexaTavilyAutoConfiguration` è `afterName` di `HexaCoreAutoConfiguration` e `beforeName` di `HexaAiAutoConfiguration`. `WebSearchTool` di ai è `@ConditionalOnBean(IWebSearchProvider.class)`, una condizione valutata durante lo scan di ai: il bean del fornitore deve essere già registrato. Se togli il `beforeName`, il tool sparisce in silenzio (lo copre `TavilyHostTest`).
- **Richiesta.** `POST <base-url>search` con `Authorization: Bearer <chiave>`. Il corpo chiede 5 risultati, `search_depth=basic`, `topic=general`, senza risposta generata e senza contenuto integrale delle pagine. La query viene tagliata a 400 caratteri. Dagli estratti si tolgono i tag e si risolvono le entità HTML.
- **Errori** (`TavilySearchException`, sorgente `WEB_SEARCH`):

  | Caso | Kind |
  |---|---|
  | Chiave mancante | `CONFIGURATION` |
  | 401/403 (chiave rifiutata) | `CONFIGURATION` |
  | 432/433 (crediti o limite del piano) | `CONFIGURATION` |
  | 429 e 5xx | `TRANSIENT` (ma non si ritenta) |
  | Altri 4xx | `PERMANENT` |

  I messaggi sono `tavily.error.*`, in entrambe le lingue, e nominano `HX_TAVILY_API_KEY`.
- **Test:**
  - `TavilySearchClientTest`: `MockRestServiceServer`, corpo, header e mappa degli stati;
  - `TavilyHostTest`: host di prova `com.example.tavilyhost` con ai; verifica che il toolkit `web` ci sia, che senza chiave si abbia `CONFIGURATION` e che il bundle sia registrato;
  - `ProxyLabelsTest` e `ProxyRoutingWiringTest` in `hexa-integration-tests`: il client segue la regola con etichetta `websearch`.
