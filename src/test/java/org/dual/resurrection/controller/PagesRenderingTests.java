package org.dual.resurrection.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Properties;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.meal.port.in.IMeals;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Le pagine rendono col layout del core: navigazione con le voci dell'app (con la barra in basso su mobile, quindi senza il drawer laterale), selettore tema, breadcrumbs, fragment htmx. */
@SpringBootTest
@AutoConfigureMockMvc
class PagesRenderingTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IFoods foods;

    @Autowired
    private IMeals meals;

    @Autowired
    private IGoals goals;

    @Test
    void homeIsTheTodayPageWithTheAppNavigation() throws Exception {
        String body = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("href=\"/meals\"", "href=\"/foods\"", "data-theme-value=\"dark\"", "id=\"today-day\"", "Registra", "Riepilogo");
        // di partenza la scheda operativa: inserimento e pasti, senza le tessere dei totali
        assertThat(body).contains("Cosa hai mangiato?", "0 kcal").doesNotContain("Proteine");
    }

    @Test
    void theDayPartsAndTimeZonePageIsInTheManagePage() throws Exception {
        // le voci di Gestione stanno nella pagina /manage (non piu' nella Home) e la Home porta a /manage
        String manage = mockMvc.perform(get("/manage")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(manage).contains("href=\"/day-parts\"", "Fasce orarie, fuso e settimana");

        String body = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("href=\"/manage\"");
        // non e' un link sotto il modulo di registrazione
        assertThat(body.substring(body.indexOf("id=\"today-add-body\""), body.indexOf("id=\"today-day-slot\""))).doesNotContain("href=\"/day-parts\"");
    }

    @Test
    void everyPageTellsTheServerTheBrowserTimeZone() throws Exception {
        String body = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("app_tz", "resolvedOptions().timeZone");
    }

    @Test
    void theSummaryTabHoldsTheTotalsAndNotTheEntryForm() throws Exception {
        String body = mockMvc.perform(get("/").param("tab", "riepilogo")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("id=\"today-day\"", "Calorie", "Proteine", "Grassi saturi", "Fibre").doesNotContain("Cosa hai mangiato?");
    }

    /** Ogni riquadro dei totali indica il suo traguardo: tetto per calorie, grassi e saturi (10% delle kcal a 9 kcal/g), obiettivo per proteine, carboidrati (45% a 4 kcal/g) e fibre. */
    @Test
    @Transactional
    void summaryTilesShowTheirCapOrGoal() throws Exception {
        goals.save(new GoalTargets(new BigDecimal("2000"), new BigDecimal("120"), new BigDecimal("70")));

        String body = mockMvc.perform(get("/").param("tab", "riepilogo")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("tetto 2000 kcal", "obiettivo 120 g", "obiettivo 225 g", "tetto 70 g", "tetto 22 g", "obiettivo 25 g");
    }

    /** La Home e' mobile-first: il riquadro «Da controllare» del core resta, in fondo alla pagina Oggi. */
    @Test
    void homeShowsTheNeedsALookCard() throws Exception {
        String body = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("Da controllare", "Niente da guardare", "href=\"/system/events\"");
    }

    /** hexa-module-pwa: ogni pagina dichiara il manifest (col nome dell'app) e registra il service worker; il worker non e' in cache. */
    @Test
    void theAppIsInstallable() throws Exception {
        String body = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("rel=\"manifest\" href=\"/manifest.webmanifest\"", "data-sw=\"/sw.js\"");

        assertThat(mockMvc.perform(get("/manifest.webmanifest")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("\"name\":\"Resurrection\"");
        assertThat(mockMvc.perform(get("/sw.js")).andExpect(status().isOk()).andReturn().getResponse().getHeader("Cache-Control")).contains("no-cache");
    }

    /** Con la barra in basso dichiarata dall'host, sotto md compaiono le voci Oggi, Andamento e Chat. */
    @Test
    void theBottomBarOffersTheTrackerEntries() throws Exception {
        String body = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("aria-label=\"Navigazione principale\"", "href=\"/meals\"", "href=\"/foods\"", "href=\"/deep-chat\"");
    }

    /** Il blocco con PIN e' del core: senza PIN l'app e' libera e la pagina PIN sta nella pagina Gestione. */
    @Test
    void theSecurityPageIsInTheManagePageAndTheAppIsFreeWithoutAPin() throws Exception {
        String page = mockMvc.perform(get("/security")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("PIN", "action=\"/security/pin\"").doesNotContain("id=\"lock-idle\"");
        assertThat(mockMvc.perform(get("/manage")).andReturn().getResponse().getContentAsString()).contains("href=\"/security\"");
    }

    @Test
    @Transactional
    void aMomentOfTheDayCanBeChosenWhenLoggingToday() throws Exception {
        Food pasta = foods.save(new FoodDraft(null, "Pasta di semola", FoodUnit.G, new Nutrients(new BigDecimal("350"), new BigDecimal("12"),
                new BigDecimal("72"), new BigDecimal("1.5"), new BigDecimal("0.3")), FoodSource.MANUAL, null));

        // il selettore del momento c'e' solo per oggi (il form dei pasti compare solo con un pasto salvato)
        String page = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("name=\"when\"", "value=\"now\"");
        assertThat(page).contains("value=\"now\"").contains("Adesso");

        String fragment = mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", String.valueOf(pasta.getId())).param("quantity", "50")
                .param("when", "evening")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(fragment).contains("20:00 · 50 g");
    }

    @Test
    @Transactional
    void aPartOfTheDayCanBeChosenWhenLoggingAPastDay() throws Exception {
        Food pasta = foods.save(new FoodDraft(null, "Pasta di semola", FoodUnit.G, new Nutrients(new BigDecimal("350"), new BigDecimal("12"),
                new BigDecimal("72"), new BigDecimal("1.5"), new BigDecimal("0.3")), FoodSource.MANUAL, null));
        String yesterday = java.time.LocalDate.now().minusDays(1).toString();

        // in un giorno passato non c'e' «adesso»: le quattro parti, con il pranzo proposto
        String page = mockMvc.perform(get("/").param("date", yesterday)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("name=\"when\"", "value=\"morning\"", "value=\"evening\"").doesNotContain("value=\"now\"");
        assertThat(page).containsPattern("value=\"lunch\"\\s+selected");

        // la registrazione prende l'inizio della fascia scelta
        String fragment = mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", String.valueOf(pasta.getId())).param("quantity", "50")
                .param("date", yesterday).param("tab", "riepilogo").param("when", "evening")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(fragment).contains("19:00 · 50 g");
    }

    @Test
    void aPartOfTheDayTabSwapsOnlyTheDay() throws Exception {
        String page = mockMvc.perform(get("/").param("tab", "riepilogo")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("id=\"today-day-slot\"", "hx-target=\"#today-day-slot\"");

        String fragment = mockMvc.perform(get("/").param("tab", "riepilogo").param("part", "evening")
                        .header("HX-Request", "true").header("HX-Target", "today-day-slot"))
                .andExpect(status().isOk()).andExpect(header().string("HX-Replace-Url", "/?tab=riepilogo&part=evening"))
                .andReturn().getResponse().getContentAsString();
        assertThat(fragment).contains("id=\"today-day\"", "part=evening").doesNotContain("<html", "id=\"today-day-slot\"");
    }

    @Test
    @Transactional
    void loggingAFoodThroughHtmxUpdatesTheDay() throws Exception {
        Food pasta = foods.save(new FoodDraft(null, "Pasta di semola", FoodUnit.G, new Nutrients(new BigDecimal("350"), new BigDecimal("12"),
                new BigDecimal("72"), new BigDecimal("1.5"), new BigDecimal("0.3")), FoodSource.MANUAL, null));

        String fragment = mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", String.valueOf(pasta.getId())).param("quantity", "80,5"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        // 80,5 g x 350 kcal / 100 = 281,75 -> 282
        assertThat(fragment).contains("id=\"today-day\"", "Pasta di semola", "282").containsPattern("\\d{2}:\\d{2} · 80\\.5 g").doesNotContain("<html");

        // anche dalla scheda Registra la riga si vede e si elimina subito, senza le tessere dei totali
        String logTab = mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", String.valueOf(pasta.getId())).param("quantity", "10").param("tab", "registra"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(logTab).contains("Pasta di semola", "Elimina", "tab=registra").doesNotContain("Proteine");
    }

    @Test
    @Transactional
    void loggingAPortionMultipliesItsAmountByTheCount() throws Exception {
        Food pane = foods.save(new FoodDraft(null, "Pane", FoodUnit.G, new Nutrients(new BigDecimal("250"), BigDecimal.TEN, new BigDecimal("50"),
                BigDecimal.ONE, BigDecimal.ONE), FoodSource.MANUAL, null));
        var fetta = foods.savePortion(null, pane.getId(), "1 fetta", new BigDecimal("30"));

        // 2 fette = 60 g = 150 kcal; senza numero, una porzione
        String two = mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", "p" + fetta.getId()).param("quantity", "2"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(two).contains("Pane").containsPattern("\\d{2}:\\d{2} · 60 g · 150 kcal");
        String one = mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", "p" + fetta.getId()).param("quantity", ""))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(one).containsPattern("\\d{2}:\\d{2} · 30 g · 75 kcal");
    }

    @Test
    @Transactional
    void aFoodNotLoggableByWeightIsHiddenButItsPortionsStay() throws Exception {
        Food pane = foods.save(new FoodDraft(null, "Pane casereccio", FoodUnit.G, new Nutrients(new BigDecimal("250"), BigDecimal.TEN, new BigDecimal("50"),
                BigDecimal.ONE, BigDecimal.ONE), FoodSource.MANUAL, null, false));
        foods.savePortion(null, pane.getId(), "1 fetta", new BigDecimal("30"));

        String page = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Porzione: 1 fetta (30 g)").doesNotContain("Pane casereccio");
    }

    @Test
    @Transactional
    void aMealCanBeLoggedFromTheDropdown() throws Exception {
        Food pasta = foods.save(new FoodDraft(null, "Pasta", FoodUnit.G, new Nutrients(new BigDecimal("350"), BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE,
                BigDecimal.ONE), FoodSource.MANUAL, null));
        var meal = meals.create("Pranzo tipo");
        meals.addItem(meal.getId(), pasta.getId(), new BigDecimal("80"));

        // una sola selezione per cibi e pasti: il pasto e' un'opzione della stessa select e non c'e' piu' un secondo modulo
        String home = mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertThat(home).contains("value=\"m" + meal.getId() + "\"", "Pasto: Pranzo tipo").doesNotContain("name=\"mealId\"");
        String fragment = mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", "m" + meal.getId()).param("quantity", ""))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(fragment).contains("Pasta", "280");

        // dopo l'uso il pasto diventa una scorciatoia a un tocco
        assertThat(mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString())
                .contains("hx-post=\"/intake/meal?mealId=" + meal.getId());
    }

    @Test
    @Transactional
    void aFoodLoggedAloneBecomesAShortcutWithItsLastQuantity() throws Exception {
        Food pasta = foods.save(new FoodDraft(null, "Pasta", FoodUnit.G, new Nutrients(new BigDecimal("350"), BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE,
                BigDecimal.ONE), FoodSource.MANUAL, null));
        mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", String.valueOf(pasta.getId())).param("quantity", "80")).andExpect(status().isOk());

        assertThat(mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString())
                .contains("Cibi frequenti", "Pasta · 80 g", "data-quantity=\"80\"");
    }

    /**
     * Il modulo «Registra» pensato per il telefono: si parte da «Scegli...» (disabilitata, non si registra niente per sbaglio), i cibi usati di recente
     * stanno in testa alla selezione e ogni voce porta l'unita' e la quantita' proposta; il momento e' a pillole, con lo stesso id per le scorciatoie dei pasti.
     */
    @Test
    @Transactional
    void theEntryFormProposesUnitAndLastQuantityWithRecentFoodsFirst() throws Exception {
        Food acqua = foods.save(new FoodDraft(null, "Acqua", FoodUnit.ML, new Nutrients(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO), FoodSource.MANUAL, null));
        Food pasta = foods.save(new FoodDraft(null, "Pasta", FoodUnit.G, new Nutrients(new BigDecimal("350"), BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE,
                BigDecimal.ONE), FoodSource.MANUAL, null));
        var fetta = foods.savePortion(null, pasta.getId(), "1 piatto", new BigDecimal("90"));
        mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", String.valueOf(pasta.getId())).param("quantity", "85")).andExpect(status().isOk());

        String page = mockMvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).containsPattern("<option value=\"\" disabled selected>Scegli un cibo, una porzione o un pasto</option>");
        // la pasta (registrata) viene prima dell'acqua, anche se per nome sarebbe dopo
        assertThat(page.indexOf("value=\"" + pasta.getId() + "\"")).isLessThan(page.indexOf("value=\"" + acqua.getId() + "\""));
        assertThat(page).containsPattern("value=\"" + pasta.getId() + "\" data-unit=\"g\" data-last=\"85\"")
                .contains("value=\"" + acqua.getId() + "\" data-unit=\"ml\">Acqua (ml)")
                .containsPattern("value=\"p" + fetta.getId() + "\" data-unit=\"porzioni\" data-last=\"1\"");
        assertThat(page).contains("x-data=\"chipSelect\"", "id=\"intake-when\"");
    }

    @Test
    @Transactional
    void loggingWithoutChoosingAFoodAsksForOne() throws Exception {
        String fragment = mockMvc.perform(post("/intake").header("HX-Request", "true").param("quantity", ""))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(fragment).contains("Scegli un cibo dell&#39;anagrafica");
    }

    @Test
    @Transactional
    void anInvalidQuantityShowsAnInlineError() throws Exception {
        String fragment = mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", "1").param("quantity", "abc"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(fragment).contains("maggiore di zero");
    }

    @Test
    @Transactional
    void aMealShortcutLogsOneRowPerFood() throws Exception {
        Food pasta = foods.save(new FoodDraft(null, "Pasta", FoodUnit.G, new Nutrients(new BigDecimal("350"), BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE,
                BigDecimal.ONE), FoodSource.MANUAL, null));
        Food olio = foods.save(new FoodDraft(null, "Olio", FoodUnit.ML, new Nutrients(new BigDecimal("900"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("100"), new BigDecimal("14")), FoodSource.MANUAL, null));
        Meal meal = meals.create("Pasto A");
        meals.addItem(meal.getId(), pasta.getId(), new BigDecimal("80"));
        meals.addItem(meal.getId(), olio.getId(), new BigDecimal("10"));

        assertThat(mockMvc.perform(get("/meals")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).contains("Pasto A", "2 cibi");
        assertThat(mockMvc.perform(get("/meals/" + meal.getId())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("aria-label=\"Percorso\"", "Pasta", "Olio");

        String fragment = mockMvc.perform(post("/intake/meal").header("HX-Request", "true").param("mealId", String.valueOf(meal.getId())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        // 80 g di pasta = 280 kcal, 10 ml di olio = 90 kcal: totale 370 in due righe che nominano il pasto
        assertThat(fragment).contains("Pasta", "Olio", "Pasto A", "370");
    }

    @Test
    @Transactional
    void aNamedPortionCanBeAddedToAMeal() throws Exception {
        Food pane = foods.save(new FoodDraft(null, "Pane", FoodUnit.G, new Nutrients(new BigDecimal("270"), BigDecimal.TEN, new BigDecimal("50"),
                BigDecimal.ONE, BigDecimal.ZERO), FoodSource.MANUAL, null));
        var fetta = foods.savePortion(null, pane.getId(), "1 fetta", new BigDecimal("30"));
        Meal meal = meals.create("Colazione");

        assertThat(mockMvc.perform(get("/meals/" + meal.getId())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("value=\"p" + fetta.getId() + "\"", "Pane — 1 fetta (30 g)");

        // 2 fette = 60 g, salvate nell'unita' di base: 162 kcal
        String fragment = mockMvc.perform(post("/meals/" + meal.getId() + "/items").header("HX-Request", "true").param("food", "p" + fetta.getId())
                .param("quantity", "2")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(fragment).contains("Pane", "60 g", "162 kcal");

        // senza numero e' una porzione sola; un numero non positivo e' rifiutato
        assertThat(mockMvc.perform(post("/meals/" + meal.getId() + "/items").header("HX-Request", "true").param("food", "p" + fetta.getId()))
                .andReturn().getResponse().getContentAsString()).contains("30 g");
        assertThat(mockMvc.perform(post("/meals/" + meal.getId() + "/items").header("HX-Request", "true").param("food", "p" + fetta.getId())
                .param("quantity", "0")).andReturn().getResponse().getContentAsString()).contains("maggiore di zero");
    }

    @Test
    @Transactional
    void theMealsListSearchesPagesAndCreatesFromADialog() throws Exception {
        for (int i = 1; i <= 13; i++) {
            meals.create("Pasto " + String.format("%02d", i));
        }
        meals.create("Zuppa di cecì");

        // pagina intera: filtro (campo di ricerca) e creazione (dialog col suo campo) sono distinti; 12 per pagina, quindi la paginazione c'e'
        String page = mockMvc.perform(get("/meals")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("id=\"meals-q\"", "id=\"meal-name\"", "id=\"meals-results\"", "Nuovo pasto", "Pasto 01", "aria-label=\"Paginazione\"", "nth-child(even)", "nessun cibo", "0 kcal", "aria-label=\"Modifica\"", "href=\"/meals/")
                .doesNotContain("Pasto 13", "Zuppa");
        assertThat(mockMvc.perform(get("/meals").param("page", "2")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Pasto 13", "Zuppa").doesNotContain("Pasto 01");

        // fragment htmx: solo i risultati; la ricerca ignora maiuscole e accenti, riparte dalla prima pagina e l'indirizzo la segue
        var result = mockMvc.perform(get("/meals").param("q", "CECI").header("HX-Request", "true").header("HX-Target", "meals-results"))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(result.getContentAsString()).contains("Zuppa di cecì").doesNotContain("Pasto 01", "<html", "id=\"meal-name\"");
        assertThat(result.getHeader("HX-Replace-Url")).endsWith("/meals?q=CECI");
        assertThat(mockMvc.perform(get("/meals").param("q", "nulla").header("HX-Request", "true").header("HX-Target", "meals-results"))
                .andReturn().getResponse().getContentAsString()).contains("Nessun pasto corrisponde");

        // eliminazione dalla riga: con conferma; ridisegna i risultati e, se la pagina 2 si svuota, ripiega sulla 1
        assertThat(page).contains("hx-delete=\"/meals/", "Eliminare questo pasto?");
        Long zuppa = meals.search("zuppa", 0, 12).content().get(0).meal().getId();
        Long pasto13 = meals.search("Pasto 13", 0, 12).content().get(0).meal().getId();
        var afterDelete = mockMvc.perform(delete("/meals/" + zuppa).param("page", "2").header("HX-Request", "true").header("HX-Target", "meals-results"))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(afterDelete.getContentAsString()).contains("Pasto 13").doesNotContain("Zuppa", "<html");
        mockMvc.perform(delete("/meals/" + pasto13).param("page", "2").header("HX-Request", "true").header("HX-Target", "meals-results")).andExpect(status().isOk());
        assertThat(meals.search("", 0, 50).content()).extracting(m -> m.meal().getName()).doesNotContain("Zuppa di cecì", "Pasto 13");

        // creazione: un nome doppio riapre la dialog col messaggio e il nome digitato; uno nuovo porta al dettaglio
        assertThat(mockMvc.perform(post("/meals").param("name", "pasto 01")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("data-open=\"true\"", "Esiste già un pasto con questo nome", "value=\"pasto 01\"");
        mockMvc.perform(post("/meals").param("name", "Brunch")).andExpect(status().is3xxRedirection());
    }

    @Test
    @Transactional
    void aMealCanBeRenamedFromADialogOnItsPage() throws Exception {
        Meal meal = meals.create("Colazione");
        meals.create("Cena");

        String page = mockMvc.perform(get("/meals/" + meal.getId())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("Rinomina", "id=\"meal-rename-name\"", "value=\"Colazione\"", "data-open=\"false\"", "/meals/" + meal.getId() + "/rename");

        // un nome gia' di un altro pasto, o vuoto, riapre la dialog col messaggio e il nome digitato; il pasto non cambia
        assertThat(mockMvc.perform(post("/meals/" + meal.getId() + "/rename").param("name", "cena")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString()).contains("data-open=\"true\"", "Esiste già un pasto con questo nome", "value=\"cena\"");
        assertThat(mockMvc.perform(post("/meals/" + meal.getId() + "/rename").param("name", "  ")).andReturn().getResponse().getContentAsString())
                .contains("data-open=\"true\"", "Il nome è obbligatorio");
        assertThat(meals.find(meal.getId()).orElseThrow().getName()).isEqualTo("Colazione");

        // un nome valido (anche solo cambiando le maiuscole del proprio) rinomina e torna alla pagina del pasto
        mockMvc.perform(post("/meals/" + meal.getId() + "/rename").param("name", " Colazione ricca ")).andExpect(status().is3xxRedirection());
        assertThat(meals.find(meal.getId()).orElseThrow().getName()).isEqualTo("Colazione ricca");
        mockMvc.perform(post("/meals/" + meal.getId() + "/rename").param("name", "COLAZIONE RICCA")).andExpect(status().is3xxRedirection());
        assertThat(meals.find(meal.getId()).orElseThrow().getName()).isEqualTo("COLAZIONE RICCA");

        // un pasto che non c'e' rimanda all'elenco
        mockMvc.perform(post("/meals/999999/rename").param("name", "X")).andExpect(status().is3xxRedirection());
    }

    @Test
    void theFoodsTabsRenderOnTheGalleryAndOnBothCrudPages() throws Exception {
        for (String path : List.of("/foods", "/crud/food-list", "/crud/food-portion-list")) {
            assertThat(mockMvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                    .contains("Galleria", "Cibi", "Porzioni", "/crud/food-list", "/crud/food-portion-list");
        }
    }

    @Test
    @Transactional
    void theFoodsPagesRenderWithTheUploadFormAndRejectANonImage() throws Exception {
        Food mela = foods.save(new FoodDraft(null, "Mela", FoodUnit.G, new Nutrients(new BigDecimal("52"), new BigDecimal("0.3"), new BigDecimal("14"),
                new BigDecimal("0.2"), BigDecimal.ZERO, new BigDecimal("2.4")), FoodSource.MANUAL, null));

        assertThat(mockMvc.perform(get("/foods/" + mela.getId())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("enctype=\"multipart/form-data\"", "/foods/" + mela.getId() + "/photo", "/foods/" + mela.getId() + "/values", "value=\"52", "value=\"2.4");
        assertThat(mockMvc.perform(get("/foods")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Mela", "/foods/" + mela.getId());
        assertThat(mockMvc.perform(get("/foods").param("q", "zzzz").param("sort", "kcalDesc")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString()).doesNotContain("/foods/" + mela.getId());
        // il filtro agisce mentre si scrive: la pagina intera ha il form htmx e nessun bottone, la richiesta htmx rende solo i risultati
        assertThat(mockMvc.perform(get("/foods")).andReturn().getResponse().getContentAsString())
                .contains("hx-get=\"/foods\"", "id=\"foods-results\"");
        var live = mockMvc.perform(get("/foods").header("HX-Request", "true").header("HX-Target", "foods-results").param("q", "mel")).andExpect(status().isOk()).andReturn().getResponse();
        assertThat(live.getContentAsString()).contains("id=\"foods-results\"", "/foods/" + mela.getId()).doesNotContain("<html", "foods-q");
        assertThat(live.getHeader("HX-Replace-Url")).isEqualTo("/foods?q=mel&sort=name");
        String refused = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/foods/" + mela.getId() + "/photo")
                        .file(new org.springframework.mock.web.MockMultipartFile("images", "nota.txt", "text/plain", "ciao".getBytes())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(refused).contains("Formato non supportato");
        assertThat(foods.find(mela.getId()).orElseThrow().getPhotoFilename()).isNull();
    }

    /** Una chiave aggiunta a un bundle e dimenticata nell'altro. */
    @Test
    void messageBundlesHaveMatchingKeys() throws IOException {
        assertThat(load("/messages.properties").keySet()).containsExactlyInAnyOrderElementsOf(load("/messages_en.properties").keySet());
    }

    /** Una chiave dell'app ridefinita da una libreria (o viceversa): il bundle che vince dipende dall'ordine, il testo cambia in silenzio. */
    @Test
    void appBundleKeysAreDisjointFromTheLibraryBundles() throws IOException {
        Properties app = load("/messages.properties");
        assertThat(app.keySet()).doesNotContainAnyElementsOf(load("/messages-core.properties").keySet());
        assertThat(app.keySet()).doesNotContainAnyElementsOf(load("/messages-ai.properties").keySet());
    }

    private static Properties load(String resource) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = PagesRenderingTests.class.getResourceAsStream(resource)) {
            properties.load(in);
        }
        return properties;
    }

    /** hexa-module-oauth2: a cancello spento (default) l'app e' aperta; la sezione nelle Impostazioni e la schermata di accesso si rendono. */
    @Test
    void theOauth2GateIsOffByDefaultAndItsPagesRender() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk());
        assertThat(mockMvc.perform(get("/settings").param("module", "oauth2")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("id=\"settings-oauth2\"", "Cancello di accesso", "Provider");
        assertThat(mockMvc.perform(get("/oauth2/login")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Nessun provider configurato");
    }

    /** hexa-module-theme: la sezione «Tema e colori» compare da sola e con la tavolozza di partenza le pagine non portano variabili di colore. */
    @Test
    void theThemeSettingsSectionRendersAndTheDefaultPaletteEmitsNothing() throws Exception {
        assertThat(mockMvc.perform(get("/settings").param("module", "theme")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Tavolozza");
        // il calendario del kit cita var(--hexa-space-scale) nelle sue classi: conta lo stile del tema, che con la tavolozza di partenza e' vuoto
        assertThat(mockMvc.perform(get("/")).andReturn().getResponse().getContentAsString()).contains("<style id=\"hexa-theme\"></style>");
    }

    /** L'elenco delle registrazioni del giorno e' paginato: senza pagina si apre l'ultima, i link portano alle altre e la pagina e' un fragment a se'. */
    @Test
    @Transactional
    void theDayEntriesArePaginated() throws Exception {
        Food pasta = foods.save(new FoodDraft(null, "Pasta paginata", FoodUnit.G, new Nutrients(new BigDecimal("350"), new BigDecimal("12"),
                new BigDecimal("72"), new BigDecimal("1.5"), new BigDecimal("0.3")), FoodSource.MANUAL, null));
        for (int i = 0; i < 12; i++) {
            mockMvc.perform(post("/intake").header("HX-Request", "true").param("food", String.valueOf(pasta.getId())).param("quantity", "10"))
                    .andExpect(status().isOk());
        }
        String last = mockMvc.perform(get("/today/day").param("tab", "riepilogo")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(last).containsOnlyOnce("aria-current=\"page\"");
        assertThat(last).contains("Mattina (", "Pranzo (", "Pomeriggio (", "Sera (").contains("role=\"tablist\"");
        assertThat(last.split("Pasta paginata", -1).length - 1).isEqualTo(2);
        // la paginazione sostituisce tutto il giorno: il suo aggiornamento automatico (hx-get) resta sulla pagina scelta
        String first = mockMvc.perform(get("/").param("tab", "riepilogo").param("page", "1").header("HX-Request", "true").header("HX-Target", "today-day-slot"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(first.split("Pasta paginata", -1).length - 1).isEqualTo(10);
        assertThat(first).contains("id=\"today-day\"", "hx-target=\"#today-day-slot\"").containsPattern("hx-get=\"/today/day\\?[^\"]*page=1");
    }

    /** I CRUD dei cibi si filtrano a chip e si ordinano dall'intestazione, le colonne numeriche per numero (9 viene prima di 100 solo in crescente). */
    @Test
    @Transactional
    void foodCrudsAreFilterableAndSortable() throws Exception {
        foods.save(new FoodDraft(null, "Zzz cento", FoodUnit.G, new Nutrients(new BigDecimal("100"), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ZERO), FoodSource.MANUAL, null));
        foods.save(new FoodDraft(null, "Aaa nove", FoodUnit.ML, new Nutrients(new BigDecimal("9"), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ZERO), FoodSource.MANUAL, null));

        String asc = mockMvc.perform(get("/crud/foods").header("HX-Request", "true").param("sort", "2").param("dir", "asc")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        assertThat(asc.indexOf("Aaa nove")).isPositive().isLessThan(asc.indexOf("Zzz cento"));
        String desc = mockMvc.perform(get("/crud/foods").header("HX-Request", "true").param("sort", "2").param("dir", "desc")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        assertThat(desc.indexOf("Zzz cento")).isPositive().isLessThan(desc.indexOf("Aaa nove"));
        String ml = mockMvc.perform(get("/crud/foods").header("HX-Request", "true").param("unit", "ML")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(ml).contains("Aaa nove").doesNotContain("Zzz cento");
        // ricerca tollerante: senza accenti, maiuscole e con un refuso (Zzz -> "zz cnto")
        String typo = mockMvc.perform(get("/crud/foods").header("HX-Request", "true").param("q", "aaa nove")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(typo).contains("Aaa nove").doesNotContain("Zzz cento");
        String fuzzy = mockMvc.perform(get("/crud/foods").header("HX-Request", "true").param("q", "AAA noev")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(fuzzy).contains("Aaa nove");
        mockMvc.perform(get("/crud/food-portions").header("HX-Request", "true").param("sort", "2")).andExpect(status().isOk());
    }
}
