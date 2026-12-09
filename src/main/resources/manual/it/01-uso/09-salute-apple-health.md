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

## Allenamenti e carico

Nella scheda **Allenamenti** vedi, per ognuno, durata, calorie attive e sforzo (da 1 a 10). Lo sforzo con l'asterisco è stimato dall'orologio, quello senza l'hai indicato tu, e vale il tuo. Il **carico di allenamento**, nella scheda omonima di Andamento, è una stima ispirata a quella di Apple, non lo stesso valore: sforzo per minuti, con la media degli ultimi 7 giorni confrontata a quella degli ultimi 28. Servono 28 giorni di allenamenti; quelli senza sforzo non sono contati.

Nella scheda **Carico di allenamento** di Andamento trovi due grafici: il carico per giorno (per settimana oltre i 90 giorni) e la media giornaliera a 7 e a 28 giorni. Coi chip scegli il periodo e, se vuoi, un solo tipo di allenamento («Tutti» li somma). La linea tratteggiata è il consumo calorico medio del periodo (attivo più a riposo, dai giorni di Apple Health che contano): resta sempre sul grafico, qualunque tipo scegli, e si legge sull'asse destro in kcal. Prima del primo allenamento importato non c'è dato; dopo, un giorno senza allenamenti vale zero.

## Corpo nel tempo

La pagina **Corpo** (scheda «Corpo» di Andamento) mostra peso e giro vita con l'**apporto calorico** sovrapposto: la linea piena è il dato di salute (asse sinistro), le barre tenui sono le calorie medie per giorno registrato (asse destro). Un giorno senza pasti registrati non ha barra, non è «zero»; oggi, ancora in corso, non è contato. Peso e giro vita si misurano ogni tanto: i punti noti sono uniti da una linea. Su 182 giorni ogni punto è la media di una settimana.

Sotto c'è sempre il grafico del **Bilancio**: la linea è il bilancio calorico medio, sopra lo zero surplus e sotto deficit; i giorni senza bilancio restano vuoti. Con i chip **Apporto** e **Consumo** scegli che cosa sovrapporre a tutti e tre i grafici, ognuno per conto suo: l'apporto sono le barre tenui, il consumo (attivo più a riposo) la linea tratteggiata, entrambi sull'asse destro in kcal.

Sotto, **Cuore e respiro**: frequenza cardiaca a riposo e camminando, HRV, VO2 max e respiro, una alla volta, con il **peso** a confronto (linea tratteggiata, asse destro). Se due linee vanno insieme non significa che una causi l'altra.

Il giro vita e le metriche cardio arrivano dallo stesso export (`waist_circumference`, `resting_heart_rate`, `walking_heart_rate_average`, `heart_rate_variability`, `vo2_max`, `respiratory_rate`). Nei giorni con più campioni si usa la media, per giro vita e VO2 max l'ultimo valore del giorno.

## Dalla chat

Alla domanda «come sto andando?» la chat riporta anche le calorie consumate e il bilancio. Dei dati di Salute arrivano al modello solo questi due valori: passi, peso, giro vita, cuore, sonno e allenamenti no.
