package org.dual.resurrection.intake.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalTime;
import org.dual.resurrection.intake.domain.DayParts;
import org.dual.resurrection.intake.port.in.IDayParts;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.dual.resurrection.intake.port.in.IWeekStart;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Le fasce orarie personali su un database vero: pagina, salvataggio, orari incoerenti rifiutati, ripristino. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DayPartsPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IDayParts dayParts;

    @Autowired
    private IUserZone userZone;

    @Autowired
    private IWeekStart weekStart;

    @AfterEach
    void forgetTheZone() {
        userZone.useBrowser();
    }

    private static MockHttpServletRequestBuilder form(String lunchFrom, String lunchAt) {
        return post("/day-parts").param("morningFrom", "05:00").param("morningAt", "08:00").param("lunchFrom", lunchFrom).param("lunchAt", lunchAt)
                .param("afternoonFrom", "16:00").param("afternoonAt", "17:00").param("eveningFrom", "20:00").param("eveningAt", "21:00");
    }

    @Test
    void thePageShowsTheDefaultsAndNoRestoreButton() throws Exception {
        String body = mockMvc.perform(get("/day-parts")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("Fasce orarie", "name=\"morningFrom\"", "value=\"06:00\"", "name=\"eveningAt\"", "value=\"20:00\"").doesNotContain("Ripristina predefinite");
        assertThat(dayParts.isCustomized()).isFalse();
    }

    @Test
    void savedTimesBecomeTheCurrentOnesAndTheDefaultsStayUntouched() throws Exception {
        mockMvc.perform(form("12:00", "13:30")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/day-parts?saved"));

        assertThat(dayParts.isCustomized()).isTrue();
        assertThat(dayParts.current().start(DayParts.LUNCH)).contains(LocalTime.of(12, 0));
        assertThat(dayParts.current().at(DayParts.LUNCH)).contains(LocalTime.of(13, 30));
        assertThat(dayParts.current().partOf(LocalTime.of(11, 30))).isEqualTo("morning");
        assertThat(dayParts.defaults()).isEqualTo(DayParts.standard());
        String body = mockMvc.perform(get("/day-parts")).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("value=\"12:00\"", "value=\"13:30\"", "Ripristina predefinite");
    }

    @Test
    void incoherentOrUnreadableTimesAreRefusedAndNothingIsSaved() throws Exception {
        // l'ora di registrazione (16:00) fuori dalla fascia del pranzo
        assertThat(mockMvc.perform(form("12:00", "16:00")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).contains("Orari non validi");
        assertThat(mockMvc.perform(form("tardi", "13:00")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).contains("Orari non validi");
        assertThat(dayParts.isCustomized()).isFalse();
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
    void theFirstDayOfTheWeekIsMondayUntilChosen() throws Exception {
        assertThat(weekStart.firstDay()).isEqualTo(java.time.DayOfWeek.MONDAY);
        assertThat(mockMvc.perform(get("/day-parts")).andReturn().getResponse().getContentAsString())
                .contains("id=\"dp-week\"", "Primo giorno della settimana", "<option value=\"MONDAY\" selected=\"selected\">Lunedì</option>");

        mockMvc.perform(post("/day-parts/week").param("firstDay", "SUNDAY")).andExpect(redirectedUrl("/day-parts?saved"));
        assertThat(weekStart.firstDay()).isEqualTo(java.time.DayOfWeek.SUNDAY);
        assertThat(mockMvc.perform(post("/day-parts/week").param("firstDay", "lunedi")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Giorno della settimana non valido");
        assertThat(weekStart.firstDay()).isEqualTo(java.time.DayOfWeek.SUNDAY);
    }

    @Test
    void anUnknownZoneIsRefused() throws Exception {
        assertThat(mockMvc.perform(post("/day-parts/zone").param("zone", "+05:00")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Fuso orario non valido");
        assertThat(userZone.configured()).isEmpty();
    }

    @Test
    void restoringBringsBackTheDefaults() throws Exception {
        mockMvc.perform(form("12:00", "13:00"));
        mockMvc.perform(post("/day-parts/reset")).andExpect(redirectedUrl("/day-parts?saved"));

        assertThat(dayParts.isCustomized()).isFalse();
        assertThat(dayParts.current()).isEqualTo(DayParts.standard());
    }
}
