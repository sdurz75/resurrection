package org.dual.resurrection.shared.adapter.in.web;

import java.math.BigDecimal;

/** Lettura tollerante di un numero scritto da una persona: virgola o punto decimale, spazi ai lati. Un valore non leggibile e' {@code null}. */
public final class Decimals {

    private Decimals() {
    }

    public static BigDecimal parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(text.strip().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
