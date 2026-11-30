package org.dual.resurrection.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/**
 * Ogni messaggio dei bundle (app e librerie hexa) deve essere un pattern {@link MessageFormat} valido. Un
 * {@code {n,choice,...}} malformato non fallisce all'avvio: esplode solo quando una pagina lo usa, a meta' del render
 * (pagina di errore annidata dentro il target htmx, con status 200). Senza contesto Spring: gira anche senza Docker.
 */
class MessagePatternsTest {

    private static final String[] BUNDLES = {
        "/messages.properties", "/messages_en.properties",
        "/messages-core.properties", "/messages-core_en.properties",
        "/messages-ai.properties", "/messages-ai_en.properties",
        "/messages-pwa.properties", "/messages-pwa_en.properties"
    };

    @Test
    void everyMessageIsAValidMessageFormatPattern() throws IOException {
        List<String> broken = new ArrayList<>();
        int checked = 0;
        for (String bundle : BUNDLES) {
            Properties properties = load(bundle);
            for (String key : properties.stringPropertyNames()) {
                checked++;
                String pattern = properties.getProperty(key);
                // Il ChoiceFormat di Java <= 21 legge il '#' di un {n,number,#} annidato come separatore di intervallo
                // (Java 24 lo tollera, quindi il solo MessageFormat non basta): dentro un choice si usa {n,number,integer}.
                if (pattern.contains("choice") && pattern.contains(",number,#")) {
                    broken.add(bundle + " " + key + ": '{n,number,#}' dentro un choice, usare {n,number,integer}");
                }
                try {
                    new MessageFormat(pattern);
                } catch (IllegalArgumentException e) {
                    broken.add(bundle + " " + key + ": " + e.getMessage());
                }
            }
        }
        assertThat(checked).as("bundle trovati e non vuoti").isPositive();
        assertThat(broken).as("pattern MessageFormat non validi").isEmpty();
    }

    private static Properties load(String resource) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = MessagePatternsTest.class.getResourceAsStream(resource)) {
            if (in != null) { // un modulo opzionale puo' non esserci nel classpath
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        }
        return properties;
    }
}
