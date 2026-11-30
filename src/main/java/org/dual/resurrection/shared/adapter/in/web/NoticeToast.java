package org.dual.resurrection.shared.adapter.in.web;

import com.trenolab.hexa.core.kernel.ToastMessage;

/** Un toast d'avviso per un rifiuto atteso (messaggio gia' tradotto): niente evento di sistema, solo il messaggio a chi ha cliccato. */
public record NoticeToast(String key, String message) implements ToastMessage {

    @Override
    public boolean transientFailure() {
        return false;
    }

    @Override
    public String severityName() {
        return "WARNING";
    }
}
