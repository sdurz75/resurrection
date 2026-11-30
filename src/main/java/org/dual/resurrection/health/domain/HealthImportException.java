package org.dual.resurrection.health.domain;

/** Un file che non e' un export leggibile: un esito ATTESO, un messaggio all'utente. {@code messageKey} e' del bundle dell'app. Mai il contenuto del file. */
public class HealthImportException extends RuntimeException {

    private final String messageKey;

    public HealthImportException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String messageKey() {
        return messageKey;
    }
}
