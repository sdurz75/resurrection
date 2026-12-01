package org.dual.resurrection.assistant.domain;

/** Un cibo «solo porzione» senza il nome o la quantita' della porzione: va chiesto alla persona, non e' un errore. */
public class PortionNeededException extends RuntimeException {

    public PortionNeededException(String message) {
        super(message);
    }
}
