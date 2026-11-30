package org.dual.resurrection.assistant.domain;

/**
 * Un esito ATTESO della lettura di una foto: il modello rifiuta, non vede un'etichetta o un piatto, o risponde con valori impossibili. Non e' un guasto e non si
 * registra: si chiede alla persona di riprovare o di scrivere i valori. {@code reason} e' una frase in inglese per il modello.
 */
public class VisionUnreadableException extends RuntimeException {

    public VisionUnreadableException(String reason) {
        super(reason);
    }
}
