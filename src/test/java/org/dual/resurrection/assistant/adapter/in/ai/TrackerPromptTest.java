package org.dual.resurrection.assistant.adapter.in.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/** Il system prompt della chat ha un tetto in hexa (10.000 caratteri): le sezioni dell'app, tutte accese insieme, devono starci con margine. */
class TrackerPromptTest {

    private static final int CAP = 10_000;

    @Test
    void allTheSectionsTogetherStayWellUnderTheCap() throws Exception {
        Properties prompts = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/prompts.properties")) {
            prompts.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        }
        int total = prompts.stringPropertyNames().stream().filter(k -> k.startsWith("deep-chat.section.")).mapToInt(k -> prompts.getProperty(k).length()).sum();

        // 2.000 caratteri di margine per le note del turno (data, obiettivi, totali) e le sezioni dei tool della libreria
        assertThat(total).isLessThan(CAP - 2_000);
    }

    @Test
    void theUnusedMemorySummaryGuideIsNotKept() throws Exception {
        Properties prompts = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/prompts.properties")) {
            prompts.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        }
        // nessun ChatBehavior con .summary(): la guida non serve a nulla (se si attiva il riepilogo si riscrive)
        assertThat(prompts.getProperty("memory.summaryGuide")).isNull();
    }
}
