# Resurrection

Applicazione basata su [hexa](https://git.trenolab.com/treno-live/hexa) (`hexa-core` + `hexa-module-ai` + `hexa-module-pwa`): Spring MVC + Thymeleaf, htmx, Alpine e Tailwind senza build frontend.

**Avvio**

```
cp .env.example .env                 # imposta HX_DB_PASSWORD
docker compose up -d                 # PostgreSQL di sviluppo
mvn spring-boot:run                  # http://localhost:7070
mvn test                             # richiede Docker (Testcontainers)
mvn -Ptailwind clean package         # consigliato in produzione: CSS compilato invece del Play CDN
```

**Dove mettere le mani**: `CLAUDE.md` descrive le convenzioni e come aggiungere una pagina. La slice `example` (pagina `/example`) e' un modello da copiare e poi cancellare.

**Documenti**: `docs/guida/` e' la guida di chi sviluppa (non e' servita dall'app); `manual/` nel classpath e' il manuale dell'utente; `docs/design/` (`claude-ui.md`, `mobile/compiti-host.md`, screenshot in `host/`) descrive look and feel e componenti della UI; le skill in `.claude/skills/` guidano Claude Code: `hexa-ui` sulle pagine, `hexa-feature` sul backend.

**Backup**: `java -jar target/resurrection-1.0-SNAPSHOT.jar export backup.dfb` e `import backup.dfb` (vedi la documentazione di hexa-core).
