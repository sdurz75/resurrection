# Salute e Apple Health

La pagina **Salute** porta in Resurrection i dati di Apple Health: calorie consumate (attive e a riposo), passi, peso, sonno e allenamenti. Servono soprattutto per il **bilancio calorico**: calorie assunte meno consumate, nell'**Andamento** e nel **Report**.

Sono dati tuoi: li vedi solo tu, anche se l'app ha più utenti.

## Importare

1. Su iPhone, con l'app **Health Auto Export** esporta in formato **JSON** un periodo di qualche settimana.
2. In **Salute** scegli il file e premi **Importa**.

Puoi reimportare lo stesso periodo quante volte vuoi: i dati si aggiornano, senza doppioni. Un file che contiene solo alcune metriche, per esempio i soli passi, non cancella le altre. Il primo e l'ultimo giorno di un export possono essere parziali: reimportando più tardi si completano.

Il file può pesare al massimo **12 MB**. Quasi tutto il peso sono i dettagli minuto per minuto degli allenamenti, che Resurrection non usa: se il file è troppo grande, esporta un periodo più breve o togli i dettagli degli allenamenti in Health Auto Export.

## Giorni e allenamenti

Sotto l'importazione ci sono due schede: **Giorni** (energia, passi, peso e sonno giorno per giorno) e **Allenamenti**. Ognuna è paginata, **30 righe per pagina** dal più recente: i numeri e le frecce in fondo all'elenco passano alle pagine più vecchie. Cambiando scheda l'altra riparte dalla prima pagina.

## Giornate parziali

Se un giorno non hai indossato l'orologio, o l'hai indossato poco, le calorie consumate risultano più basse del vero e falserebbero le medie. Resurrection lo riconosce da solo: un giorno con **meno di 6 ore in piedi**, o con energia attiva o a riposo molto sotto la tua tipica, è **parziale** ed è escluso da calorie consumate e bilancio. Anche oggi resta fuori finché è in corso.

Nella scheda **Giorni**, la colonna **Nelle statistiche** dice per ogni giorno se conta. Puoi decidere tu:

- **Escludi**: il giorno non conta, anche se all'app sembra completo;
- **Includi**: il giorno conta, anche se all'app sembra parziale;
- **Automatico**: torna alla decisione dell'app.

La tua scelta resta anche quando reimporti. Nell'Andamento la tessera delle calorie consumate dice quanti giorni parziali sono stati esclusi.

## Bilancio calorico

Il bilancio è **calorie assunte meno consumate**, solo nei giorni che hanno sia i pasti registrati sia i dati di Salute completi. Un giorno senza uno dei due non è un deficit: semplicemente non conta. Il segno meno è un deficit, il più un surplus: un numero, non un giudizio.

## Correzione del watch

L'orologio stima le calorie consumate, e di solito sbaglia: spesso ne segna dal 10 al 30% in più del vero. La bilancia invece non mente, anche se è lenta: se per settimane mangi meno di quanto consumi, il peso scende. Resurrection usa questo per **correggere il consumo dell'orologio**.

**Come funziona.** Su un periodo di **6 settimane** confronta tre cose: le calorie del diario, il consumo dell'orologio e quanto è cambiato il peso. Un chilo di peso corporeo vale circa **7.700 kcal**: se in 6 settimane hai perso 2 kg, il tuo deficit vero è stato di circa 370 kcal al giorno. Se l'orologio diceva 700, sovrastimava il consumo, e il **fattore** che lo corregge è minore di 1. Per esempio **0,87** vuol dire «l'orologio segna il 13% in più»: il consumo corretto è quello dell'orologio per 0,87. Il fattore si ricalcola per ogni giorno, sulle 6 settimane che finiscono quel giorno, e segue i cambiamenti (un orologio nuovo, una stagione diversa).

**Quali giorni usa.** Solo quelli di cui si fida:

- l'orologio deve essere stato indossato (vedi [Giornate parziali](../01-uso/09-salute-apple-health.md#giornate-parziali)) e il consumo non deve essere anomalo, cioè molto più alto del tuo solito; se un giorno l'hai **escluso** tu non conta, se l'hai **incluso** tu conta sempre;
- il diario deve essere completo: un giorno senza pasti registrati non conta, e nemmeno uno con meno della metà delle tue calorie abituali (probabilmente hai dimenticato qualcosa). Puoi anche segnare tu un giorno come **Giornata incompleta**, in **Oggi** (scheda Riepilogo), con l'interruttore sotto i totali: il giorno resta nel diario e nelle medie, ma la correzione non lo usa;
- oggi non conta mai, perché è in corso.

Nella scheda **Giorni** di Salute la colonna **Calibrazione** dice, per ogni giorno, se è stato usato o perché no.

**Il peso.** La bilancia oscilla ogni giorno di qualche etto, e a volte di più: un pasto salato, una ricarica di carboidrati, il ciclo, una pesata vestiti. Per questo il peso non si legge come differenza fra il primo e l'ultimo giorno, ma come **tendenza** di tutte le pesate del periodo, calcolata in modo che pochi valori strani non la spostino:

- una pesata molto lontana da quelle dei giorni vicini (oltre 0,8 kg e oltre il solito rumore) è scartata come misura sbagliata;
- la tendenza confronta solo pesate distanti almeno una settimana: uno sbalzo di acqua o glicogeno che dura qualche giorno conta poco, anche se capita proprio alla fine del periodo.

**Il giro vita**, se lo misuri, non entra nel calcolo, ma fa da controllo: se il peso scende mentre il giro vita sale (o viceversa), parte della variazione di peso è probabilmente acqua o glicogeno, e la stima diventa più prudente.

**Quando non c'è.** Servono, nelle ultime 6 settimane, pesate che coprano almeno **4 settimane** (almeno **12** pesate, cioè due o tre a settimana) e almeno **20 giorni**, metà del periodo, con diario completo e orologio indossato. Senza, la correzione non c'è e l'app lo dice: non inventa mai un fattore. Non c'è nemmeno quando il risultato non è plausibile (un fattore sotto 0,70 o sopra 1,30), di solito perché il diario è molto incompleto o la bilancia ha fatto un salto.

**Quanto è sicura.** Con poche pesate o una bilancia ballerina la stima è incerta: in quel caso viene **avvicinata a 1** (un orologio senza errore), tanto più quanto è incerta. La scheda dice anche fra quali valori sta **probabilmente** il fattore.

### Dati dell'orologio o corretti

In **Andamento**, **Corpo**, **Carico di allenamento** e **Report**, sopra i dati c'è la scelta **Consumo: Dati dell'orologio / Corretti**. Cambia il consumo e quindi il bilancio di tutta la pagina; sotto è scritto il fattore applicato (per esempio «orologio × 0,87 (−13%)»). La scelta vale finché non la cambi, su tutte le pagine; la prima volta è **Corretti**. Se la correzione non c'è, **Corretti** è spento e sotto è scritto perché.

Nella pagina **Corpo** la scheda **Calibrazione dell'orologio** spiega la stima più recente: il fattore e fra quali valori sta probabilmente, il periodo usato, quanti giorni e quante pesate (e quante scartate), di quanto cambia il peso a settimana, il giro vita e quali giorni sono rimasti fuori e perché. Il grafico mostra il fattore nel tempo con la sua banda; la linea di riferimento a 1 è un orologio senza errore, un giorno senza stima resta vuoto.

### Cosa tenere a mente

- Il fattore corregge **l'errore insieme di orologio e diario**. Se il diario dimentica sempre qualcosa (l'olio, uno spuntino), anche quello finisce nel fattore, che sembrerà un orologio che sovrastima. Più il diario è completo, più il fattore parla davvero dell'orologio.
- Sui giorni usati per stimarlo, il bilancio corretto coincide per costruzione con quello che dice il peso: che i due vadano d'accordo **non è una conferma**, è il modo in cui il fattore è calcolato. Il suo valore sta nel correggere i giorni e i periodi in cui il peso non c'è o non dice ancora nulla.
- Resurrection importa una sola pesata al giorno, l'ultima: pesarsi sempre alla stessa ora (la mattina, prima di mangiare) rende la tendenza più pulita.
- 7.700 kcal per chilo è una media: il valore vero dipende da quanto di quello che perdi è grasso.

## Allenamenti e carico

Nella scheda **Allenamenti** vedi, per ognuno, durata, calorie attive e sforzo (da 1 a 10). Lo sforzo con l'asterisco è stimato dall'orologio, quello senza l'hai indicato tu, e vale il tuo. Il **carico di allenamento**, nella scheda omonima di Andamento, è una stima ispirata a quella di Apple, non lo stesso valore: sforzo per minuti, con la media degli ultimi 7 giorni confrontata a quella degli ultimi 28. Servono 28 giorni di allenamenti; quelli senza sforzo non sono contati.

Nella scheda **Carico di allenamento** di Andamento trovi due grafici: il carico per giorno (per settimana oltre i 90 giorni) e la media giornaliera a 7 e a 28 giorni. Coi chip scegli il periodo e, se vuoi, un solo tipo di allenamento («Tutti» li somma). La linea tratteggiata è il consumo calorico medio del periodo (attivo più a riposo, dai giorni di Apple Health che contano): resta sempre sul grafico, qualunque tipo scegli, e si legge sull'asse destro in kcal. Prima del primo allenamento importato non c'è dato; dopo, un giorno senza allenamenti vale zero.

## Corpo nel tempo

La pagina **Corpo** (scheda «Corpo» di Andamento) mostra peso e giro vita con l'**apporto calorico** sovrapposto: la linea piena è il dato di salute (asse sinistro), le barre tenui sono le calorie medie per giorno registrato (asse destro). Un giorno senza pasti registrati non ha barra, non è «zero»; oggi, ancora in corso, non è contato. Peso e giro vita si misurano ogni tanto: i punti noti sono uniti da una linea. Su 182 giorni ogni punto è la media di una settimana; su 90 giorni la linea tratteggiata del consumo è una media di 5 giorni (il suggerimento lo dice), per togliere il rumore degli allenamenti, mentre su 30 giorni resta il valore di ogni giorno.

Sotto c'è sempre il grafico del **Bilancio**: ogni barra è il bilancio calorico del giorno (o della settimana, su 182 giorni), verso l'alto se è un surplus e verso il basso se è un deficit; i giorni senza bilancio non hanno barra. La linea piena è la **tendenza** (media di 7 giorni, solo sui periodi giornalieri) e la tratteggiata il **bilancio medio** del periodo. Toccando una barra vedi apporto e consumo di quel giorno. Sopra il grafico il riepilogo dice la media, il totale accumulato e quanti kg equivalgono (7700 kcal per kg: un'equivalenza indicativa, non il tuo peso reale). I chip **Apporto** e **Consumo** valgono per peso e giro vita (apporto a barre tenui, consumo a linea tratteggiata, entrambi sull'asse destro in kcal); il grafico del bilancio non cambia.

Sotto, **Cuore e respiro**: frequenza cardiaca a riposo e camminando, HRV, VO2 max e respiro, una alla volta, con il **peso** a confronto (linea tratteggiata, asse destro). Se due linee vanno insieme non significa che una causi l'altra.

Il giro vita e le metriche cardio arrivano dallo stesso export (`waist_circumference`, `resting_heart_rate`, `walking_heart_rate_average`, `heart_rate_variability`, `vo2_max`, `respiratory_rate`). Nei giorni con più campioni si usa la media, per giro vita e VO2 max l'ultimo valore del giorno.

## Dalla chat

Alla domanda «come sto andando?» la chat riporta anche le calorie consumate e il bilancio, corretti o no secondo la tua scelta (vedi [Dati dell'orologio o corretti](../01-uso/09-salute-apple-health.md#dati-dell-orologio-o-corretti)).

Se le chiedi della **correzione del watch** («di quanto sbaglia il mio orologio?», «perché la correzione non c'è?») legge la stessa stima della scheda in Corpo: il fattore e la sua banda, il periodo, quanti giorni e quante pesate ha usato, di quanto cambiano peso e giro vita a settimana, quanti giorni sono rimasti fuori e perché, oppure perché la stima manca. Solo leggere: non può cambiare la tua scelta né segnare giorni.

Se le chiedi se il **peso segue quello che mangi** («perché non dimagrisco?», «il deficit funziona?») la chat guarda un periodo di settimane (di solito le ultime 12) e riporta: la tendenza del peso in kg a settimana con la sua incertezza, l'apporto medio, quanta energia dice il peso che sia entrata o uscita davvero a confronto con diario meno consumo grezzo dell'orologio (la differenza è l'errore combinato di diario e orologio) e la correlazione settimanale fra apporto e variazione di peso, con la variazione per ogni +100 kcal al giorno. Servono almeno 6 pesate su due settimane e 7 giorni di diario; per la correlazione almeno 6 coppie di settimane con abbastanza pesate e giorni registrati. Senza, dice cosa manca. Oggi non conta mai e i giorni che hai segnato incompleti restano fuori. Una correlazione non prova la causa: acqua, glicogeno e cibo dimenticato nel diario spostano il peso quanto le calorie. Solo leggere.

Dei dati di Salute arrivano al modello solo il consumo, il bilancio e, quando chiedi della correzione o del legame fra peso e calorie, questi valori della stima (che comprendono la tendenza di peso e giro vita). Le singole pesate, i passi, il cuore, il sonno e gli allenamenti no.
