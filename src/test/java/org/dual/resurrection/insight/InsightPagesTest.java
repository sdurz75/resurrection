package org.dual.resurrection.insight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.intake.port.in.IWeekStart;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Andamento, obiettivi e report su un database vero: pagina intera, fragment htmx, export. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InsightPagesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IFoods foods;

    @Autowired
    private IIntakeLog intake;

    @Autowired
    private IWeekStart weekStart;

    private Food pasta() {
        return foods.save(new FoodDraft(null, "Pasta", FoodUnit.G, new Nutrients(new BigDecimal("350"), new BigDecimal("12"), new BigDecimal("72"),
                new BigDecimal("1.5"), new BigDecimal("0.3")), FoodSource.MANUAL, null));
    }

    private void eatYesterday(Food food, String grams) {
        LocalDate yesterday = intake.today().minusDays(1);
        intake.logFood(food.getId(), new BigDecimal(grams), yesterday.atTime(13, 0).atZone(java.time.ZoneId.systemDefault()).toInstant(), IntakeSource.UI);
    }

    @Test
    void theDashboardShowsTilesChartAndTable() throws Exception {
        eatYesterday(pasta(), "200");

        String page = mockMvc.perform(get("/trends")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        // 200 g x 350 kcal / 100 = 700 kcal, l'unico giorno registrato
        assertThat(page).contains("aria-label=\"Percorso\"", "Andamento", "id=\"dashboard\"", "hx-push-url=\"true\"", "700", "1 su 7",
                "serie attuale: 1 giorno", "media di 1 giorno registrato", "role=\"img\"", "Calorie per giorno (kcal)", "Mostra i dati", "non registrato", "Nessun obiettivo impostato",
                "role=\"tab\"", "Nutrizione", "href=\"/body\"");
        // il grafico e' un <hexa-chart> con la spec in JSON: una serie a barre, un link per giorno, i numeri col punto decimale
        assertThat(page).contains("<hexa-chart", "type=\"application/json\"", "\"type\":\"bar\"", "\"links\":[\"/?date=");
        assertThat(page).doesNotContain("<svg viewBox=\"0 0 360");
    }

    @Test
    void theFiberGoalIsFixedShownReadOnlyInTheFormAndOnTheFiberChart() throws Exception {
        eatYesterday(pasta(), "100");
        assertThat(mockMvc.perform(get("/goals")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("id=\"goal-fiber\"", "value=\"25\"", "disabled");
        assertThat(mockMvc.perform(get("/trends").param("days", "30").param("metric", "fiber")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("\"reference\":{\"value\":25");
        assertThat(mockMvc.perform(get("/").param("tab", "riepilogo")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("obiettivo 25 g");
    }

    @Test
    void theChipsSwapOnlyTheBodyAndTheGoalLineAppearsOnceGoalsAreSet() throws Exception {
        eatYesterday(pasta(), "100");
        mockMvc.perform(post("/goals").param("kcal", "2000").param("protein", "").param("fat", ""))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/trends"));

        String fragment = mockMvc.perform(get("/trends").param("days", "30").param("metric", "satfat").header("HX-Request", "true")
                        .header("HX-Target", "dashboard"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(fragment).startsWith("<div id=\"dashboard-body\"").doesNotContain("<html");
        assertThat(fragment).contains("Grassi saturi per giorno (g)", "tetto 22,2 g", "\"reference\":{\"value\":", "obiettivo 2.000", "aria-current=\"page\"");
        // i chip del nutriente tengono la finestra di 30 giorni come tale, non come date fisse
        assertThat(fragment).contains("href=\"/trends?days=30&amp;metric=kcal&amp;grain=day&amp;watch=corrected\"");
        // la progressione: tre serie (kcal, proteine, saturi), la media dei precedenti tratteggiata e i tre passi giorno/settimana/mese
        assertThat(fragment).contains("Progressione rispetto ai periodi precedenti", "Media dei precedenti", "\"dashed\":true",
                "grain=week", "grain=month");
    }

    @Test
    void theCurrentWeekStartsOnTheChosenDayAndTheChipsKeepIt() throws Exception {
        eatYesterday(pasta(), "100");
        // la settimana comincia oggi: ieri resta fuori, il periodo e' il solo oggi
        LocalDate today = intake.today();
        weekStart.configure(today.getDayOfWeek());

        String fragment = mockMvc.perform(get("/trends").param("days", "week").header("HX-Request", "true").header("HX-Target", "dashboard"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(fragment).contains("Questa settimana", "0 su 1", "href=\"/trends?days=week&amp;metric=fiber&amp;grain=day&amp;watch=corrected\"");
        // dal giorno prima la settimana contiene anche ieri
        weekStart.configure(today.minusDays(1).getDayOfWeek());
        assertThat(mockMvc.perform(get("/trends").param("days", "week")).andReturn().getResponse().getContentAsString()).contains("1 su 2");
    }

    /** «Indietro» con la cache di htmx vuota: la richiesta ha HX-Request ma nessun bersaglio, e deve avere la pagina intera col layout. */
    @Test
    void aHistoryRestoreGetsTheWholePage() throws Exception {
        String page = mockMvc.perform(get("/trends").param("days", "30").header("HX-Request", "true").header("HX-History-Restore-Request", "true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("<html", "aria-label=\"Percorso\"", "id=\"dashboard-body\"");
    }

    @Test
    void anInvalidWindowFallsBackToSevenDaysWithAMessage() throws Exception {
        String page = mockMvc.perform(get("/trends").param("from", "2026-12-31").param("to", "2026-01-01")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();

        assertThat(page).contains("Periodo non valido");
    }

    @Test
    void goalsRefuseUnreadableAndNonPositiveValues() throws Exception {
        assertThat(mockMvc.perform(post("/goals").param("kcal", "tanta")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Scrivi solo numeri");
        assertThat(mockMvc.perform(post("/goals").param("kcal", "-5")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("maggiori di zero");
        assertThat(mockMvc.perform(get("/goals")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("aria-label=\"Percorso\"", "Grassi saturi, tetto");
    }

    @Test
    void theReportIsPrintableAndTheCsvIsSafeForSpreadsheets() throws Exception {
        Food sneaky = foods.save(new FoodDraft(null, "=HYPERLINK(\"http://x\";\"y\")", FoodUnit.G, new Nutrients(new BigDecimal("100"), BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO), FoodSource.WEB, null));
        eatYesterday(sneaky, "12.5");
        String from = intake.today().minusDays(6).toString();
        String to = intake.today().toString();

        String report = mockMvc.perform(get("/reports").param("from", from).param("to", to)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        assertThat(report).contains("aria-label=\"Percorso\"", "Medie giornaliere", "Giorno per giorno", "print:hidden", "/reports/export.csv?from=");

        var csv = mockMvc.perform(get("/reports/export.csv").param("from", from).param("to", to)).andExpect(status().isOk()).andReturn().getResponse();
        String body = new String(csv.getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(csv.getHeader("Content-Disposition")).contains("attachment", ".csv");
        assertThat(body).startsWith("﻿Data;Ora;Cibo");
        // l'apostrofo disinnesca la formula; il nome contiene il separatore, quindi va tra virgolette; 12,5 g -> 12,5 kcal con la virgola
        assertThat(body).contains("\"'=HYPERLINK(\"\"http://x\"\";\"\"y\"\")\"", ";12,5;g;12,5;");
    }

    @Test
    void anOverlongExportIsRefused() throws Exception {
        mockMvc.perform(get("/reports/export.csv").param("from", "2020-01-01").param("to", intake.today().toString())).andExpect(status().isBadRequest());
    }

    @Autowired
    private org.dual.resurrection.health.port.in.IHealth health;

    /** Con i dati di Salute: tessere consumate e bilancio, chip, grafico col segno, colonne della tabella e del report. */
    @Test
    void theCalorieBalanceAppearsWithHealthData() throws Exception {
        eatYesterday(pasta(), "600");
        String day = intake.today().minusDays(1) + " 00:00:00 +0100";
        health.importAutoExport(new java.io.ByteArrayInputStream(("{\"data\": {\"metrics\": ["
                + "{\"name\": \"active_energy\", \"units\": \"kcal\", \"data\": [{\"date\": \"" + day + "\", \"qty\": 500}]},"
                + "{\"name\": \"basal_energy_burned\", \"units\": \"kcal\", \"data\": [{\"date\": \"" + day + "\", \"qty\": 1700}]}]}}")
                .getBytes(StandardCharsets.UTF_8)));

        // 600 g di pasta = 2100 kcal assunte, 2200 consumate: bilancio -100
        String page = mockMvc.perform(get("/trends")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("Consumate", "2.200", "Bilancio", "−100", "assunte − consumate, 1 giorno con entrambe", "Consum.");

        String chart = mockMvc.perform(get("/trends").param("days", "7").param("metric", "balance").header("HX-Request", "true")
                .header("HX-Target", "dashboard")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(chart).contains("Bilancio per giorno (kcal)", "−100 kcal", "non disponibile");

        String report = mockMvc.perform(get("/reports")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(report).contains("Consumate", "−100 kcal");
    }

    @Test
    void withoutHealthDataTheBalanceChipsAreNotOffered() throws Exception {
        String page = mockMvc.perform(get("/trends").param("metric", "balance")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        assertThat(page).doesNotContain("metric=balance").contains("Calorie per giorno (kcal)");
    }
}
