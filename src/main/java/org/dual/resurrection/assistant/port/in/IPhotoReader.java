package org.dual.resurrection.assistant.port.in;

import java.math.BigDecimal;
import java.time.Instant;
import org.dual.resurrection.assistant.domain.ProposalPortion;
import org.dual.resurrection.assistant.domain.ProposalView;

/**
 * Legge una foto (un'immagine gia' nello storage) col modello di visione e ne fa una proposta da confermare: un'etichetta diventa un cibo, un piatto una stima
 * da registrare. Chiamate a pagamento. Un esito atteso (foto illeggibile, valori impossibili) e' {@code VisionUnreadableException}.
 */
public interface IPhotoReader {

    /** Un'etichetta nutrizionale: proposta FOOD; {@code productName} (o {@code null}) prevale sul nome letto; {@code logQuantity} (o {@code null}) la registra anche.
     * {@code portion} (o {@code null}) fa del cibo un «solo porzione»: se ne manca la quantita' si usa la porzione stampata sull'etichetta, altrimenti
     * {@code PortionNeededException}. */
    ProposalView readLabel(String imageFilename, String productName, BigDecimal logQuantity, Instant eatenAt, ProposalPortion portion);

    /** Un piatto: proposta INTAKE coi componenti stimati; {@code hint} (o {@code null}) e' cio' che la persona ha detto del piatto. */
    ProposalView estimatePlate(String imageFilename, String hint, Instant eatenAt);
}
