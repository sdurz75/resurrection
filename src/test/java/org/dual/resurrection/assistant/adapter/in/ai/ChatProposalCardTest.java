package org.dual.resurrection.assistant.adapter.in.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import com.trenolab.hexa.ai.chat.domain.ChatPart;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

/**
 * La scheda di una proposta si rende solo dentro un turno di chat vero (una chiamata a pagamento): qui la si rende col motore dei template e i dati che il
 * toolkit mette nella parte, cosi' un errore del template non arriva per primo alla persona. E la chat offre davvero la graffetta per le foto.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ChatProposalCardTest {

    @Autowired
    private ITemplateEngine templates;

    @Autowired
    private MockMvc mockMvc;

    private String render(Map<String, Object> data) {
        Context context = new Context(Locale.ITALIAN, Map.of("part", new ChatPart(TrackerProposalPartType.TYPE, data)));
        return templates.process("fragments/app/chat-proposal", Set.of("card"), context);
    }

    private static Map<String, Object> item(String name, String quantity, boolean per100, String sourceUrl) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", name);
        item.put("unit", "g");
        item.put("quantity", quantity);
        item.put("kcal", "73");
        item.put("protein", "10");
        item.put("carbs", "3.5");
        item.put("fat", "2");
        item.put("satFat", "1.3");
        item.put("per100", per100);
        item.put("source", sourceUrl == null ? "AI" : "WEB");
        item.put("sourceUrl", sourceUrl);
        return item;
    }

    @Test
    void aNewFoodCardShowsTheValuesPer100AndTheSource() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", 1L);
        data.put("kind", "FOOD");
        data.put("title", "Yogurt greco 2%");
        data.put("items", List.of(item("Yogurt greco 2%", null, true, "https://example.org/yogurt")));

        assertThat(render(data)).contains("Nuovo cibo da confermare", "Yogurt greco 2%", "per 100 g: 73 kcal", "href=\"https://example.org/yogurt\"",
                "Fonte dei valori").doesNotContain("Totale");
    }

    @Test
    void aPortionCardShowsThePortionBeingProposed() {
        Map<String, Object> row = item("Pane integrale", null, true, null);
        row.put("portion", "1 fetta = 30 g");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", 3L);
        data.put("kind", "PORTION");
        data.put("title", "Pane integrale: 1 fetta");
        data.put("items", List.of(row));

        assertThat(render(data)).contains("Nuova porzione da confermare", "Porzione: 1 fetta = 30 g");
    }

    @Test
    void aMealCardShowsItsFoodsAndTheTotal() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", 4L);
        data.put("kind", "MEAL");
        data.put("title", "Colazione");
        data.put("items", List.of(item("Pane integrale", "60", false, null), item("Yogurt", "125", false, null)));
        data.put("totalKcal", "220");

        assertThat(render(data)).contains("Nuovo pasto da confermare", "Pane integrale · 60 g", "Totale: 220 kcal");
    }

    @Test
    void anEstimateCardShowsQuantitiesAndTheTotal() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", 2L);
        data.put("kind", "INTAKE");
        data.put("title", "Pasta al pomodoro");
        data.put("items", List.of(item("pasta cotta", "200", false, null), item("olio", "10", false, null)));
        data.put("totalKcal", "404");

        assertThat(render(data)).contains("Stima da confermare", "pasta cotta · 200 g", "olio · 10 g", "Totale: 404 kcal").doesNotContain("Fonte dei valori");
    }

    @Test
    @Transactional
    void theChatOffersPhotoAttachments() throws Exception {
        String location = mockMvc.perform(get("/deep-chat")).andReturn().getResponse().getRedirectedUrl();
        assertThat(location).as("/deep-chat apre una conversazione").isNotNull();

        String page = mockMvc.perform(get(location)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(page).contains("Allega un&#39;immagine");
    }
}
