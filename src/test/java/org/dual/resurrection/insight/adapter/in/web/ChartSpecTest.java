package org.dual.resurrection.insight.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Il JSON finisce in un {@code <script>}: nessuna etichetta lo deve poter chiudere, i buchi restano null e i numeri restano numeri col punto. */
class ChartSpecTest {

    private static ChartSpec spec(String label) {
        return new ChartSpec("it-IT", List.of(label), List.of(label), null,
                List.of(new ChartSpec.Series("main", label, "bar", "left", "brand", Arrays.asList(new BigDecimal("12.5"), null), false, false, false)),
                new ChartSpec.Axis(true, 0), null, null, false);
    }

    @Test
    void markupInALabelCannotCloseTheScriptTag() {
        String json = spec("</script><b>&").json();

        assertThat(json).doesNotContain("<").doesNotContain(">").doesNotContain("&");
        assertThat(json).contains("\\u003c/script\\u003e\\u003cb\\u003e\\u0026");
    }

    @Test
    void numbersGapsAndNullablePartsAreSerializedAsJson() {
        String json = spec("x").json();

        assertThat(json).contains("\"values\":[12.5,null]").contains("\"reference\":null").contains("\"locale\":\"it-IT\"");
    }
}
