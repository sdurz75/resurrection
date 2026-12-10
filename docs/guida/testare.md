# Testare

`mvn test` richiede Docker: i test con contesto Spring usano un container PostgreSQL di `hexa-test-support`, mai il database di sviluppo.

## Uso in un host

### Cosa c'e' nell'app

- `ConfigReferenceTest` (librerie) e `ConfigPolicyTest` (host, dall'archetype): le variabili d'ambiente del codice e quelle documentate coincidono (politica «tutti e soli» in [riferimento](./riferimento.md)); senza Docker.
- `ArchitectureTest`: le regole di layering (vedi [architettura](./architettura.md)); si lancia da solo e non richiede Docker.
- `PagesRenderingTests`: le pagine rendono col layout, i fragment htmx non includono il layout.
- `ApplicationTests`: il contesto parte.
- `BackupBlobColumnsTest`: ogni colonna di binari e' dichiarata a `IBlobReferences`.
- Un test di servizio con un doppio della porta `out` (`ExampleServiceTest`): i servizi si provano senza contesto.
- Un test che arriva a un riavvio controllato (un ripristino da `/backup`, un lavoro in manutenzione) sostituisce `IApplicationExit` con `@MockitoBean`, altrimenti il processo dei test esce; vedi [manutenzione](./manutenzione.md#testare).

### Regole pratiche

I test `@SpringBootTest` condividono il database: quelli che scrivono sono `@Transactional` o ripuliscono a mano. I bundle dell'app sono disgiunti da quelli delle librerie: un test di rendering verifica anche che i testi risolvano. Nei test non si chiamano mai servizi esterni veri: si sostituiscono i gateway con `@MockitoBean` o `MockRestServiceServer`.

Il package `hexa-test-support` (`HexaArchitectureRules`, `HexaTemplateRules`, container di test) non e' nel javadoc generale: si legge nei sorgenti del modulo.

## Interni (per chi modifica hexa)

Le regole sui test delle librerie (DB di test, `@SpringBootTest` solo in `hexa-integration-tests`, helper come test-jar, flag Maven) stanno in [architettura](./architettura.md#test) e [moduli](./moduli.md#moduli).
