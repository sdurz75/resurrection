package org.dual.resurrection.insight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.dual.resurrection.health.port.in.IHealth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** La scheda «Carico di allenamento» su un database vero: grafici per tutti gli allenamenti o per un tipo, con il consumo medio sempre tratteggiato; dati inventati. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TrainingLoadPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IHealth health;

    private static String at(LocalDate d, String time) {
        return d.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + " " + time + " +0100";
    }

    private static String workout(String id, String name, LocalDate day, int minutes, int effort) {
        return """
                {"id":"%s","name":"%s","start":"%s","end":"%s","duration":%d,"activeEnergyBurned":{"qty":300,"units":"kcal"},
                 "effortScore":{"qty":%d,"units":"appleEffortScore"}}""".formatted(id, name, at(day, "18:00:00"), at(day, "19:00:00"), minutes * 60, effort);
    }

    private void importData(boolean withEnergy) {
        LocalDate d1 = LocalDate.now().minusDays(6);
        LocalDate d2 = LocalDate.now().minusDays(4);
        LocalDate d3 = LocalDate.now().minusDays(2);
        String energy = withEnergy ? """
                {"name":"active_energy","units":"kcal","data":[{"date":"%s","qty":600},{"date":"%s","qty":700}]},
                {"name":"basal_energy_burned","units":"kcal","data":[{"date":"%s","qty":1700},{"date":"%s","qty":1700}]}
                """.formatted(at(d1, "08:00:00"), at(d2, "08:00:00"), at(d1, "00:00:00"), at(d2, "00:00:00")) : """
                {"name":"resting_heart_rate","units":"count/min","data":[{"date":"%s","qty":60}]}
                """.formatted(at(d1, "08:00:00"));
        String json = """
                {"data":{"metrics":[%s],"workouts":[%s,%s,%s]}}""".formatted(energy, workout("L1", "Corsa", d1, 40, 6), workout("L2", "Yoga", d2, 30, 3),
                workout("L3", "Corsa", d3, 50, 7));
        health.importAutoExport(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void showsTheTwoChartsWithTheTypeChipsAndTheDashedAverageBurn() throws Exception {
        importData(true);

        String page = mockMvc.perform(get("/training-load")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("id=\"load\"", "hx-push-url=\"true\"", "Carico per giorno", "Media giornaliera a 7 e 28 giorni", "id=\"load-chart-0\"", "id=\"load-chart-1\"",
                "Tutti", "Corsa", "Yoga", "3 allenamenti, carico totale", "\"id\":\"burned\"", "\"dashed\":true", "\"right\":{", "Consumo medio del periodo",
                "role=\"tab\"", "href=\"/training-load?days=90&amp;type=Corsa&amp;watch=corrected\"");
        assertThat(page.split("<hexa-chart", -1).length - 1).isEqualTo(2);
    }

    @Test
    void aSingleTypeFiltersTheLoadButTheAverageBurnStaysOnBothCharts() throws Exception {
        importData(true);

        String all = mockMvc.perform(get("/training-load")).andReturn().getResponse().getContentAsString();
        String yoga = mockMvc.perform(get("/training-load").param("type", "Yoga")).andReturn().getResponse().getContentAsString();

        assertThat(yoga).contains("1 allenamento, carico totale", "\"id\":\"burned\"");
        assertThat(yoga.split("\"id\":\"burned\"", -1).length - 1).isEqualTo(2);
        assertThat(yoga).isNotEqualTo(all);
        // un tipo sconosciuto e' «tutti»
        assertThat(mockMvc.perform(get("/training-load").param("type", "Nuoto")).andReturn().getResponse().getContentAsString()).contains("3 allenamenti, carico totale");
    }

    @Test
    void withoutEnergyDataThereIsNoDashedLineAndTheNoteSaysSo() throws Exception {
        importData(false);

        String page = mockMvc.perform(get("/training-load")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("manca la linea tratteggiata").doesNotContain("\"id\":\"burned\"");
    }

    @Test
    void theChipsSwapOnlyThePanel() throws Exception {
        importData(true);

        String fragment = mockMvc.perform(get("/training-load").param("days", "182").param("type", "Corsa").header("HX-Request", "true").header("HX-Target", "load"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(fragment).startsWith("<div id=\"load-panel\"").doesNotContain("<html");
        assertThat(fragment).contains("Carico medio al giorno, per settimana", "Oltre 90 giorni");
    }

    @Test
    void withoutWorkoutsItInvitesToImport() throws Exception {
        String page = mockMvc.perform(get("/training-load")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Nessun allenamento nel periodo", "Importa da Apple Health");
    }
}
