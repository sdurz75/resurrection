# Certificati fidati

Se l'applicazione deve collegarsi a un servizio interno con un certificato **autofirmato** (o emesso da una CA privata), senza questa pagina la connessione fallisce con «certificato del server non riconosciuto». Dal menu **Gestione** → **Certificati fidati** si aggiunge il certificato e da quel momento tutti i collegamenti dell'applicazione lo riconoscono, senza riavviare e senza toccare il server. Serve il permesso «Gestire i certificati fidati», che non viene dato di base: aggiungere un certificato cambia di chi l'applicazione si fida.

## Aggiungere un certificato

Con **Nuovo** si dà un nome al certificato e si incolla il testo in formato PEM, quello che comincia con `-----BEGIN CERTIFICATE-----` e finisce con `-----END CERTIFICATE-----`. Lo fornisce chi gestisce il servizio (o si esporta dal browser). Si incolla **un solo** certificato alla volta e **mai una chiave privata**: se il testo ne contiene una viene rifiutato e non viene conservato.

Il salvataggio è rifiutato, con il motivo nel modulo, se il testo non è un certificato valido, se è già scaduto, se è già presente o se il nome è già usato.

## Cosa copre

L'elenco mostra, per ogni certificato, il soggetto, gli **host coperti** (i nomi che il certificato dichiara), l'impronta SHA-256 e la scadenza. Un certificato rende fidato **solo l'host che nomina**: se il servizio è raggiunto con un nome o un indirizzo che il certificato non contiene, la connessione fallisce comunque. In quel caso va rigenerato il certificato del servizio includendo quel nome.

Un certificato segnato **CA** è un'autorità: fidarsene significa fidarsi di tutti i certificati che essa emette. Aggiungila solo se è davvero la CA della tua organizzazione.

Valgono per i collegamenti HTTPS (archivio WebDAV, ricerca web, notifiche, accesso con il provider, modello linguistico dove supportato), per la posta SMTP e per le proxy HTTPS. I certificati normali dei siti pubblici continuano a funzionare come prima: questa pagina **aggiunge** fiducia, non sostituisce quella del sistema.

## Disattivare o rimuovere

Con l'interruttore **Attivo** si sospende un certificato senza perderlo; con il cestino lo si rimuove (con conferma). Il cambiamento vale subito per i nuovi collegamenti. Un collegamento già aperto, o ripreso da una sessione precedente, può restare valido fino a che si chiude o scade; per interromperlo subito riavvia l'applicazione.

Ogni aggiunta, attivazione, disattivazione e rimozione è annotata nel registro eventi con l'impronta del certificato.
