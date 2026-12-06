package org.dual.resurrection.intake.adapter.in.web;

/**
 * Una voce della selezione unica di «Registra» in Oggi: un cibo a peso, una porzione con nome ({@code p<id>}) o un pasto ({@code m<id>}). {@code unit} e'
 * il testo accanto alla quantita' (simbolo dell'unita', o «porzioni»/«volte», gia' tradotto); {@code last} e' la quantita' proposta scegliendola (l'ultima
 * registrata per un cibo, 1 per una porzione o un pasto, vuota per un cibo mai registrato).
 */
public record FoodChoice(String value, String label, String unit, String last) {
}
