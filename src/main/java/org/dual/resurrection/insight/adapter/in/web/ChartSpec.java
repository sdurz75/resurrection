package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * La descrizione di un grafico, che il server emette come JSON e {@code hexa-chart.js} (Chart.js) disegna: il server decide COSA mostrare, il client COME.
 * Niente colori, HTML o funzioni: solo dati e token ({@code tone}: brand, ink, muted, line), cosi' il grafico segue il tema chiaro/scuro dell'app.
 * <ul>
 *   <li>{@code labels}: una per punto (asse x), gia' formattate; {@code tips}: il testo del tooltip di ogni punto, gia' tradotto (anche per i punti senza
 *       valore: «non registrato» non e' zero); {@code links}: URL relativi al contesto (opzionale, un valore vuoto = nessun link), aperti al click;</li>
 *   <li>un valore {@code null} di una serie e' un buco: nessuna barra, la linea si spezza (o prosegue, con {@code spanGaps});</li>
 *   <li>{@code locale}: tag BCP 47 per formattare i numeri degli assi; {@code reference}: la linea dell'obiettivo (estende la scala); {@code average}: la linea tratteggiata della media del periodo (opzionale).</li>
 * </ul>
 */
record ChartSpec(String locale, List<String> labels, List<String> tips, List<String> links, List<Series> series, Axis left, Axis right, Reference reference,
                 boolean legend, Reference average) {

    /** Senza la linea della media (la usa solo il grafico a barre dell'andamento). */
    ChartSpec(String locale, List<String> labels, List<String> tips, List<String> links, List<Series> series, Axis left, Axis right, Reference reference,
              boolean legend) {
        this(locale, labels, tips, links, series, left, right, reference, legend, null);
    }

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** {@code type}: {@code bar} o {@code line}; {@code axis}: {@code left} o {@code right}. */
    record Series(String id, String label, String type, String axis, String tone, List<BigDecimal> values, boolean dashed, boolean points, boolean spanGaps) {
    }

    /** {@code zeroBased}: la scala parte da zero (quantita' cumulabili), altrimenti si adatta ai dati (il peso); {@code decimals}: cifre dei numeri dell'asse; {@code unit}: unita' scritta accanto a ogni numero (opzionale). */
    record Axis(boolean zeroBased, int decimals, String unit) {

        Axis(boolean zeroBased, int decimals) {
            this(zeroBased, decimals, null);
        }
    }

    record Reference(BigDecimal value, String label) {
    }

    /** Almeno un valore nella serie {@code id}. */
    public boolean hasData(String id) {
        return series.stream().anyMatch(s -> s.id().equals(id) && s.values().stream().anyMatch(v -> v != null));
    }

    public boolean hasAxis(String side) {
        return series.stream().anyMatch(s -> s.axis().equals(side) && s.values().stream().anyMatch(v -> v != null));
    }

    /**
     * Il JSON da mettere in un {@code <script type="application/json">}: {@code <}, {@code >} e {@code &} (che in JSON compaiono solo dentro le stringhe)
     * sono scritti come {@code \\uXXXX}, cosi' un'etichetta con {@code </script>} non chiude il tag.
     */
    public String json() {
        try {
            return MAPPER.writeValueAsString(this).replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026");
        } catch (JacksonException e) {
            throw new IllegalStateException("Spec del grafico non serializzabile", e);
        }
    }
}
