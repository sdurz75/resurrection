package org.dual.resurrection.insight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.health.port.in.IHealth;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** La pagina «Corpo» su un database vero: peso e giro vita con l'apporto sovrapposto, cardio a parte col peso; dati inventati. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BodyPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IHealth health;

    @Autowired
    private IFoods foods;

    @Autowired
    private IIntakeLog intake;

    private static String at(LocalDate d) {
        return d.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + " 08:00:00 +0100";
    }

    private void importDays() {
        LocalDate d1 = LocalDate.now().minusDays(5);
        LocalDate d2 = LocalDate.now().minusDays(2);
        String json = """
                {"data":{"metrics":[
                 {"name":"weight_body_mass","units":"kg","data":[{"date":"%s","qty":82.4},{"date":"%s","qty":81.6}]},
                 {"name":"waist_circumference","units":"cm","data":[{"date":"%s","qty":91},{"date":"%s","qty":90}]},
                 {"name":"resting_heart_rate","units":"count/min","data":[{"date":"%s","qty":60},{"date":"%s","qty":58}]}
                ],"workouts":[]}}""".formatted(at(d1), at(d2), at(d1), at(d2), at(d1), at(d2));
        health.importAutoExport(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void showsWeightWaistAndKcalBarsThenCardioWithWeight() throws Exception {
        importDays();
        Food pasta = foods.save(new FoodDraft(null, "Pasta", FoodUnit.G, new Nutrients(new BigDecimal("350"), new BigDecimal("12"), new BigDecimal("72"),
                new BigDecimal("1.5"), new BigDecimal("0.3")), FoodSource.MANUAL, null));
        intake.logFood(pasta.getId(), new BigDecimal("200"), LocalDate.now().minusDays(3).atTime(13, 0).atZone(ZoneId.systemDefault()).toInstant(),
                IntakeSource.UI);

        String page = mockMvc.perform(get("/body")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("id=\"body\"", "Peso (kg)", "Giro vita (cm)", "da 82,4 a 81,6 kg (−0,8)", "da 91 a 90 cm", "apporto (kcal)", "Cuore e respiro",
                "FC a riposo", "<hexa-chart", "\"dashed\":true", "href=\"/body?days=30&amp;metric=resting&amp;kcal=intake,burned&amp;watch=corrected\"",
                "role=\"tab\"", "Nutrizione", "href=\"/trends\"");
    }

    @Test
    void balanceIsAlwaysShownAndIntakeAndBurnedAreIncludedOrExcludedOnTheirOwn() throws Exception {
        importDays();

        String both = mockMvc.perform(get("/body")).andReturn().getResponse().getContentAsString();
        String none = mockMvc.perform(get("/body").param("kcal", "none")).andReturn().getResponse().getContentAsString();
        String legacy = mockMvc.perform(get("/body").param("kcal", "balance")).andReturn().getResponse().getContentAsString();

        assertThat(both).contains("Apporto", "Consumo", "Bilancio (kcal)", "Nessun consumo da Apple Health").doesNotContain("kcal=balance");
        assertThat(none).contains("Bilancio (kcal)", "kcal=intake", "kcal=burned").doesNotContain("kcal=balance", "apporto (kcal)", "consumo (kcal)");
        assertThat(legacy).contains("Bilancio (kcal)").doesNotContain("apporto (kcal)", "consumo (kcal)");
    }

    @Test
    void theChipsSwapOnlyThePanelAndAnUnknownMetricFallsBack() throws Exception {
        importDays();

        String fragment = mockMvc.perform(get("/body").param("days", "182").param("metric", "nope").header("HX-Request", "true").header("HX-Target", "body"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(fragment).startsWith("<div id=\"body-panel\"").doesNotContain("<html");
        assertThat(fragment).contains("media di una settimana", "FC a riposo");
    }

    @Test
    void withoutDataItInvitesToImport() throws Exception {
        String page = mockMvc.perform(get("/body")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Nessun dato di salute nel periodo", "Nessun apporto registrato nel periodo");
    }
}
