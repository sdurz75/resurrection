package org.dual.resurrection.insight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.dual.resurrection.assistant.adapter.in.ai.TrackerChatToolkit;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.health.domain.CorrectionMode;
import org.dual.resurrection.health.port.in.IHealth;
import org.dual.resurrection.health.port.in.IWatchCalibration;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IIntakeDayFlags;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * La correzione del consumo dell'orologio su un database vero, con dati inventati: 70 giorni in cui l'orologio segna il 15% in piu' del vero (2760 kcal
 * contro 2400), il diario 1900 kcal e il peso scende di conseguenza. Toggle su ogni pagina, scelta ricordata, scheda di calibrazione, colonna in Salute,
 * giornata incompleta e chat.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WatchCorrectionPagesTest {

    private static final int DAYS = 70;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IHealth health;

    @Autowired
    private IFoods foods;

    @Autowired
    private IIntakeLog intake;

    @Autowired
    private IIntakeDayFlags flags;

    @Autowired
    private IWatchCalibration calibration;

    @Autowired
    private TrackerChatToolkit toolkit;

    private static String at(LocalDate d) {
        return d.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + " 12:00:00 +0100";
    }

    /** I giorni da {@code DAYS} giorni fa a ieri: orologio 960 + 1800 kcal, peso che scende di 500 kcal al giorno (7700 kcal/kg), diario 1900 kcal. */
    private void importHistory(boolean withDiary) {
        LocalDate today = intake.today();
        List<String> active = new ArrayList<>();
        List<String> basal = new ArrayList<>();
        List<String> weight = new ArrayList<>();
        Food base = withDiary ? foods.save(new FoodDraft(null, "Base", FoodUnit.G, new Nutrients(new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO), FoodSource.MANUAL, null)) : null;
        for (int i = DAYS; i >= 1; i--) {
            LocalDate d = today.minusDays(i);
            int n = DAYS - i;
            active.add("{\"date\":\"%s\",\"qty\":960}".formatted(at(d)));
            basal.add("{\"date\":\"%s\",\"qty\":1800}".formatted(at(d)));
            double kg = 85 - n * 500.0 / 7700 + 0.2 * Math.sin(n * 1.7);
            weight.add(String.format(Locale.ROOT, "{\"date\":\"%s\",\"qty\":%.2f}", at(d), kg));
            if (withDiary) {
                intake.logFood(base.getId(), new BigDecimal("1900"), d.atTime(13, 0).atZone(ZoneId.systemDefault()).toInstant(), IntakeSource.UI);
            }
        }
        String json = """
                {"data":{"metrics":[
                 {"name":"active_energy","units":"kcal","data":[%s]},
                 {"name":"basal_energy_burned","units":"kcal","data":[%s]},
                 {"name":"weight_body_mass","units":"kg","data":[%s]}
                ],"workouts":[]}}""".formatted(String.join(",", active), String.join(",", basal), String.join(",", weight));
        health.importAutoExport(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    private String page(String url, String... params) throws Exception {
        var request = get(url);
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void theCorrectionIsEstimatedAndAppliedByDefault() throws Exception {
        importHistory(true);

        var c = calibration.calibrate(intake.today().minusDays(29), intake.today());
        assertThat(c.latestEstimate().orElseThrow().factor()).isBetween(0.80, 0.93);

        String body = page("/body");
        assertThat(body).contains("data-watch-toggle", "Dati dell&#39;orologio", "Corretti", "orologio ×", "Calibrazione dell&#39;orologio", "Fattore 0,",
                "body-chart-calibration", "#correzione-del-watch");
        assertThat(body).contains("watch=corrected\" aria-current=\"page\"");

        String trends = page("/trends", "days", "30");
        assertThat(trends).contains("Consumate (corrette)", "watch=corrected\" aria-current=\"page\"");
        assertThat(page("/training-load")).contains("data-watch-toggle", "watch=corrected\" aria-current=\"page\"");
        assertThat(page("/reports")).contains("data-watch-toggle", "Consumate (corrette)", "name=\"watch\" value=\"corrected\"");
    }

    @Test
    void theChoiceTravelsInTheLinksAndIsRemembered() throws Exception {
        importHistory(true);

        String raw = mockMvc.perform(get("/trends").param("days", "30").param("watch", "raw").header("HX-Request", "true").header("HX-Target", "dashboard"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(raw).doesNotContain("<html").contains("watch=raw\" aria-current=\"page\"", "href=\"/trends?days=7&amp;metric=kcal&amp;grain=day&amp;watch=raw\"",
                "name=\"watch\" value=\"raw\"", "senza correzione").doesNotContain("Consumate (corrette)");
        assertThat(calibration.preferred()).isEqualTo(CorrectionMode.RAW);

        // senza parametro vale la scelta ricordata, anche su un'altra pagina
        assertThat(page("/body")).contains("watch=raw\" aria-current=\"page\"", "kcal=intake,burned&amp;watch=raw");
        page("/body", "watch", "corrected");
        assertThat(calibration.preferred()).isEqualTo(CorrectionMode.CORRECTED);
    }

    @Test
    void withoutEnoughDataTheCorrectedChipIsDisabledAndSaysWhy() throws Exception {
        importHistory(false);

        String body = page("/body");
        assertThat(body).contains("data-watch-toggle", "aria-disabled=\"true\"", "Correzione non disponibile", "watch=raw\" aria-current=\"page\"");
        assertThat(calibration.calibrate(intake.today().minusDays(29), intake.today()).available()).isFalse();
    }

    @Test
    void theHealthTableSaysHowTheCalibrationUsesEachDay() throws Exception {
        importHistory(true);
        flags.setIncomplete(intake.today().minusDays(3), true);

        String page = page("/health");
        assertThat(page).contains("Calibrazione", "usato", "segnato incompleto", "La calibrazione dell&#39;orologio");
    }

    @Test
    void aDayIsMarkedIncompleteFromTodayWithAnExplicitValue() throws Exception {
        LocalDate day = intake.today().minusDays(2);

        String on = mockMvc.perform(post("/days/{d}/incomplete", day.toString()).param("incomplete", "true").param("tab", "riepilogo")
                        .header("HX-Request", "true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(on).contains("id=\"today-incomplete\"", "checked", "Giornata incompleta");
        assertThat(flags.isIncomplete(day)).isTrue();
        // ripetere non cambia nulla; senza il valore (interruttore spento) il segno si toglie
        mockMvc.perform(post("/days/{d}/incomplete", day.toString()).param("incomplete", "true").header("HX-Request", "true")).andExpect(status().isOk());
        assertThat(flags.isIncomplete(day)).isTrue();
        mockMvc.perform(post("/days/{d}/incomplete", day.toString()).header("HX-Request", "true")).andExpect(status().isOk());
        assertThat(flags.isIncomplete(day)).isFalse();
        // un giorno futuro non si segna
        flags.setIncomplete(intake.today().plusDays(3), true);
        assertThat(flags.isIncomplete(intake.today().plusDays(3))).isFalse();
    }

    @Test
    void theChatGetsTheCorrectedBurnButNeverTheFactor() {
        importHistory(true);

        String answer = toolkit.analyzePeriod(intake.today().minusDays(14).toString(), "yesterday");
        assertThat(answer).contains("corrected for the watch's bias").doesNotContainIgnoringCase("factor").doesNotContain("kg");

        calibration.prefer(CorrectionMode.RAW);
        assertThat(toolkit.analyzePeriod(intake.today().minusDays(14).toString(), "yesterday")).contains("Energy burned (Apple Health, active + resting): ")
                .doesNotContain("corrected");
    }

    /** Lo strumento di sola lettura della chat: la calibrazione spiegata quando la persona la chiede, o perche' manca. */
    @Test
    void theChatCanReadTheCalibrationOnRequest() {
        importHistory(true);
        flags.setIncomplete(intake.today().minusDays(3), true);

        String answer = toolkit.watchCalibration();
        assertThat(answer).contains("Factor 0.", "95% band", "days used", "weigh-ins", "kg per week", "marked incomplete by the user 1",
                "combined error of watch and diary", "corrected (when an estimate exists)");
    }

    @Test
    void withoutAnEstimateTheChatToolSaysWhy() {
        importHistory(false);

        assertThat(toolkit.watchCalibration()).contains("No estimate:", "never corrected").doesNotContain("Factor");
    }

    /**
     * Peso e calorie: con questo storico (orologio 2760 contro 2400 veri, diario 1900, peso che scende di 500 kcal al giorno) il peso dice -500 kcal al
     * giorno, i registri -860: lo scarto e' l'errore combinato. Con l'apporto sempre uguale non c'e' nulla da correlare fra settimane.
     */
    @Test
    void theChatCanReadHowTheWeightFollowsTheCalories() {
        importHistory(true);

        String answer = toolkit.weightVsCalories(null, null);

        assertThat(answer).contains("70 days logged in the diary", "average intake 1900 kcal", "Weight trend: -0.4", "kg per week",
                "the trend implies -5", "the diary minus the raw watch burn (average 2760 kcal) says -860 kcal per day", "Weekly correlation: not available",
                "Caveats:");
    }

    @Test
    void theWeightLinkNeedsTheDiaryAndSaysWhatIsMissing() {
        importHistory(false);

        String answer = toolkit.weightVsCalories(null, null);

        assertThat(answer).contains("0 days logged in the diary", "too few for an average", "Weight trend: -0.4", "Energy balance: not compared",
                "Weekly correlation: not available, too few days logged");
    }

    @Test
    void theWeightLinkRefusesAPeriodTheDiaryRefuses() {
        assertThat(toolkit.weightVsCalories("2020-01-01", "yesterday")).containsAnyOf("Refused", "must be between");
        assertThat(toolkit.weightVsCalories("today", "today")).contains("No complete day");
    }

    /** I link della scheda e delle pagine del manuale portano alle sezioni giuste. */
    @Test
    void theManualHasTheSectionsTheLinksPointTo() throws Exception {
        assertThat(page("/manual/salute-apple-health")).contains("id=\"correzione-del-watch\"", "id=\"dati-dell-orologio-o-corretti\"");
    }
}
