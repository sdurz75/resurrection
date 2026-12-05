package org.dual.resurrection.intake.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.dual.resurrection.intake.port.in.IUserZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Il fuso orario personale su un database vero: pagina, scelta, ritorno al browser, nome non valido rifiutato. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DayPartsPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IUserZone userZone;

    @AfterEach
    void forgetTheZone() {
        userZone.useBrowser();
    }

    @Test
    void thePageOffersTheZoneAndTheChoiceIsSavedOrRemoved() throws Exception {
        String body = mockMvc.perform(get("/day-parts")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("id=\"dp-zone\"", "Europe/Rome", "Automatico");

        mockMvc.perform(post("/day-parts/zone").param("zone", "Asia/Tokyo")).andExpect(redirectedUrl("/day-parts?saved"));
        assertThat(userZone.configured()).contains(java.time.ZoneId.of("Asia/Tokyo"));
        assertThat(mockMvc.perform(get("/day-parts")).andReturn().getResponse().getContentAsString()).contains("In uso: Asia/Tokyo");

        mockMvc.perform(post("/day-parts/zone").param("zone", "")).andExpect(redirectedUrl("/day-parts?saved"));
        assertThat(userZone.configured()).isEmpty();
    }

    @Test
    void anUnknownZoneIsRefused() throws Exception {
        assertThat(mockMvc.perform(post("/day-parts/zone").param("zone", "+05:00")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Fuso orario non valido");
        assertThat(userZone.configured()).isEmpty();
    }
}
