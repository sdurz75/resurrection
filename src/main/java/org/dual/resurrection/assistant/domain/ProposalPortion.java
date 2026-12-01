package org.dual.resurrection.assistant.domain;

import java.math.BigDecimal;

/** L'unica porzione di un nuovo cibo «solo porzione» («1 barretta» = 35 g): {@code amount} e' nell'unita' di base del cibo. */
public record ProposalPortion(String label, BigDecimal amount) {
}
