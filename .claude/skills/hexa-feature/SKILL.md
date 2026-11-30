---
name: hexa-feature
description: Use whenever adding or changing backend behaviour in a hexa host app -
  a new feature or slice, entity or Flyway migration, controller, permission,
  remote service call, background job, settings section or chat tool. For
  pages, templates and look and feel use the hexa-ui skill instead.
---

# Aggiungere una feature a un host hexa

Le regole complete sono in `CLAUDE.md` e in `docs/guida/`; qui l'ordine di lavoro. Una violazione si corregge nel codice, mai allentando un test o una regola.

1. **Parti da un modello.** Copia la slice `example/` (o una slice vera già presente): `domain`, `application`, `port/in` (`I<Capability>`), `port/out` (`I<Thing>Store|Gateway`), `adapter/in/web`, `adapter/out/<tecnologia>`. Disegna prima le porte con tipi di dominio, mai tipi web, Spring Data o Spring AI; interfacce sempre con prefisso `I`, implementazioni senza.
2. **Dipendenze.** `application` usa solo porte; un controller parla solo con porte `in`; `adapter.in` e `adapter.out` non si conoscono; fra sottosistemi si dipende solo da `port.in` e `domain`. Dal core ci si innesta con le SPI elencate in `docs/guida/architettura.md`, mai il contrario.
3. **Persistenza.** Ogni modifica = nuova migrazione PostgreSQL in `db/migration/app`, nome `V<AAAA>_<MM>_<GG>_<HHMM>__<descrizione>.sql`, successiva a tutte le esistenti; mai modificare un file già eseguito. Tabelle col prefisso dell'host (mai `hx_`), vincoli `pk_/uq_/fk_/idx_`, nessuna FK verso le tabelle di hexa, testo lungo `text` (mai `@Lob`). Un binario nello storage passa da `IImageStorageService` e la colonna si dichiara in `IBlobReferences` (`BackupBlobColumnsTest` lo verifica). Dettagli in `docs/guida/storage-segreti-backup.md`.
4. **Accesso.** Ogni controller ha una delle tre annotazioni (`@RequiresPermission(permission = "...")`, `@AnyUser`, `@PublicAccess`): senza, è solo per gli amministratori. Un permesso nuovo = bean `IPermissionCatalog` + etichette `authz.permission.<id>` e `authz.area.<area>` in entrambe le lingue. Dati di una persona: colonna `owner_key` e `IDataScope`; una riga altrui è un 404. Vedi `docs/guida/authz.md`.
5. **Errori e servizi remoti.** Ogni errore interno o chiamata remota passa da `ISystemEvents#record` (mai un `catch` che ingoia o solo logga); un servizio remoto ha la sua `EventSource`, un'eccezione che estende `RemoteServiceException`, un client con `remote.call(...)` e `RetryPolicy.NONE` se non è idempotente. Lavoro periodico = un bean `IJob`, mai `@Scheduled`. Vedi `docs/guida/convenzioni-web.md` e `docs/guida/jobs-e-task.md`.
6. **Testi.** Ogni testo visibile all'utente sta nei bundle `messages*.properties`, in italiano e in inglese, con chiavi `<pagina-o-componente>.<categoria>.<elemento>` disgiunte da quelle delle librerie; apostrofi raddoppiati nei messaggi con argomenti.
7. **Test.** Servizi senza contesto Spring con porte finte; adapter con `@MockitoBean` o `MockRestServiceServer`; mai chiamate vere a servizi esterni. I `@SpringBootTest` che scrivono sono `@Transactional` o ripuliscono a mano. Una pagina nuova ha il suo test di rendering. Vedi `docs/guida/testare.md`.
8. **Configurazione.** Un parametro di deploy nuovo (indirizzo, credenziale, cartella, interruttore di modulo o di integrazione) = variabile d'ambiente senza prefisso `HX_` con placeholder `${NOME:default}` in `application.yml` e riga nel `.env.example` (`ConfigPolicyTest`); soglie, tempi e testi no: restano `app.*`. Politica in `docs/guida/riferimento.md`.
9. **Documentazione.** Cambia ciò che l'utente vede o fa → manuale in `manual/it/01-uso/` (solo per l'utente). Cambia una convenzione o una porta → `docs/guida/`.
10. **Prima di chiudere:** `mvn test` verde (richiede Docker), `ArchitectureTest` compreso. Se la feature tocca la UI, usa anche la skill `hexa-ui`.
