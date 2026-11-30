package org.dual.resurrection.assistant.domain;

import java.util.List;

/** La stima di un piatto fotografato: un titolo breve e i componenti. */
public record PlateEstimate(String title, List<PlateComponent> components) {
}
