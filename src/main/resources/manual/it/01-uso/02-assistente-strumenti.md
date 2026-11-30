# Cosa può leggere l'assistente

L'assistente può rispondere a domande sullo stato dell'applicazione, ma solo se l'amministratore lo ha permesso. Le risposte sono **di sola lettura**: l'assistente non cambia nulla, e non mostra mai password, token, PIN o chiavi.

## Accendere uno strumento

Ogni strumento ha due chiavi, entrambe necessarie:

1. In **Impostazioni** → **Assistente: strumenti di sistema** si accende lo strumento. Di partenza sono tutti spenti.
2. In **Ruoli** il permesso «Chiedere … all'assistente» compare solo mentre lo strumento è acceso, e si assegna al ruolo di chi deve poterlo usare.

Se uno strumento si spegne, il suo permesso sparisce dall'elenco dei ruoli: chi lo aveva non lo usa più, e il permesso torna se lo si riaccende.

## Gli strumenti

| Strumento | Cosa può leggere |
|---|---|
| Stato dei job in background | quali job girano, quando, l'ultimo esito |
| Registro eventi | gli ultimi eventi di sistema, senza i dettagli tecnici |
| Crediti dei servizi | il credito residuo dei servizi a pagamento e, per quelli senza saldo, quanto è stato usato (chiamate e token, oggi e questo mese) |
| Stato dell'indice di ricerca | quanti documenti sono indicizzati, se è in corso un aggiornamento |
| Utenti | l'elenco degli utenti, il loro stato e i loro ruoli |
| Ruoli e permessi | i ruoli e i permessi che concedono |
| Segreti (solo metadati) | nomi, scadenze e stato dei segreti; mai i valori |
| Stato del PIN | se il blocco con PIN è attivo e chi ha un PIN; mai il PIN |
| Impostazioni dei moduli | i valori dei campi; i segreti solo come «impostato» |
| Registro delle estensioni | quali estensioni sono attive e il loro stato, senza segreti |

Gli strumenti che riguardano persone (utenti, PIN) danno accesso a dati personali: accendili e assegnali solo a chi amministra.
