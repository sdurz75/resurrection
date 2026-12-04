package org.dual.resurrection.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.port.in.IHealth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** L'import su un database vero: idempotente, per campo, per persona; la pagina e i messaggi. Dati inventati. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HealthFlowTest {

    private static final LocalDate D20 = LocalDate.of(2026, 11, 20);
    private static final LocalDate D21 = LocalDate.of(2026, 11, 21);

    @MockitoBean
    private IDataScope scope;

    @Autowired
    private IHealth health;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationEventPublisher events;

    private void actAs(String owner) {
        when(scope.ownerKey()).thenReturn(owner);
        when(scope.restrictedTo()).thenReturn(Optional.of(owner));
    }

    private static ByteArrayInputStream json(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void importingTwiceDoesNotDuplicateAndAPartialFileKeepsTheOtherFields() {
        actAs("anna");
        health.importAutoExport(AutoExportFixtures.sample());
        health.importAutoExport(AutoExportFixtures.sample());

        assertThat(health.days(D20, D21)).hasSize(2);
        assertThat(health.workouts(D20, D21.plusDays(1))).hasSize(3);

        // un file coi soli passi: il peso e l'energia del 20 restano
        health.importAutoExport(json("""
                {"data": {"metrics": [{"name": "step_count", "units": "count", "data": [{"date": "2026-11-20 00:00:00 +0100", "qty": 8000}]}]}}"""));
        HealthDay day = health.days(D20, D20).get(0);
        assertThat(day.getSteps()).isEqualTo(8000);
        assertThat(day.getWeightKg()).isEqualByComparingTo("72.00");
        assertThat(day.expenditureKcal()).isEqualByComparingTo("2000");
    }

    @Test
    void healthDataIsPersonalAndLeavesWithADeletedUser() {
        actAs("bruno");
        health.importAutoExport(AutoExportFixtures.sample());
        actAs("carla");
        assertThat(health.days(D20, D21)).isEmpty();
        assertThat(health.workouts(D20, D21.plusDays(1))).isEmpty();

        events.publishEvent(new UserDeletedEvent("bruno"));
        actAs("bruno");
        assertThat(health.days(D20, D21)).isEmpty();
        assertThat(health.workouts(D20, D21.plusDays(1))).isEmpty();
    }

    @Test
    void thePageImportsAndReportsInline() throws Exception {
        actAs("dora");
        String page = mockMvc.perform(multipart("/health/import").file(new MockMultipartFile("file", "export.json", "application/json",
                AutoExportFixtures.sampleBytes()))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("aria-label=\"Percorso\"", "Importati 2 giorni e 3 allenamenti").doesNotContain("Carico di allenamento");
        // la stima del carico sta nella scheda di Andamento
        assertThat(mockMvc.perform(get("/training-load")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("aria-label=\"Percorso\"", "role=\"tab\"", "Carico di allenamento", "Dati insufficienti", "href=\"/trends\"");

        String bad = mockMvc.perform(multipart("/health/import").file(new MockMultipartFile("file", "x.json", "application/json",
                "{\"data\": [".getBytes(StandardCharsets.UTF_8)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(bad).contains("non è un JSON leggibile");

        assertThat(mockMvc.perform(get("/health")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Importa da Apple Health", "Allenamenti");
    }

    /** «Escludi», «Includi», «Automatico» dalla pagina; un nuovo import non cancella la scelta. */
    @Test
    void theExclusionOfADayIsChosenOnThePageAndSurvivesAReimport() throws Exception {
        actAs("elio");
        health.importAutoExport(AutoExportFixtures.sample());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/health/days/2026-11-20/exclusion").param("value", "exclude"))
                .andExpect(status().is3xxRedirection());
        assertThat(health.days(D20, D20).get(0).getExcluded()).isTrue();

        health.importAutoExport(AutoExportFixtures.sample());
        assertThat(health.days(D20, D20).get(0).getExcluded()).as("l'import non tocca la scelta").isTrue();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/health/days/2026-11-20/exclusion").param("value", "auto"))
                .andExpect(status().is3xxRedirection());
        assertThat(health.days(D20, D20).get(0).getExcluded()).isNull();

        // con htmx la scelta ridisegna solo l'elenco, senza ricaricare la pagina
        String listing = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/health/days/2026-11-20/exclusion")
                        .param("value", "exclude").param("tab", "giorni").header("HX-Request", "true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(listing).contains("role=\"tablist\"", "Includi", "hx-target=\"#health-listing\"").doesNotContain("<html");
        assertThat(health.days(D20, D20).get(0).getExcluded()).isTrue();
    }

    /** Giorni e allenamenti sono due schede: ognuna mostra solo il suo elenco, e una pagina fuori range ricade sull'ultima. */
    @Test
    void daysAndWorkoutsAreTwoPagedTabs() throws Exception {
        actAs("fabio");
        health.importAutoExport(AutoExportFixtures.sample());

        String days = mockMvc.perform(get("/health")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(days).contains("role=\"tablist\"", "Escludi", "id=\"health-listing\"").doesNotContain("kcal attive");

        String workouts = mockMvc.perform(get("/health").param("tab", "allenamenti").header("HX-Request", "true")).andExpect(status().isOk())
                .andExpect(header().string("HX-Push-Url", "/health?tab=allenamenti"))
                .andReturn().getResponse().getContentAsString();
        assertThat(workouts).contains("kcal attive", "role=\"tablist\"").doesNotContain("<html", "Escludi");

        assertThat(mockMvc.perform(get("/health").param("page", "99")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Escludi");
    }
}
