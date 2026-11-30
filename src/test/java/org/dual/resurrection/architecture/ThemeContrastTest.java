package org.dual.resurrection.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.trenolab.hexa.support.HexaTemplateRules;
import org.junit.jupiter.api.Test;

/**
 * Contrasto del tema (WCAG AA, 4.5:1 per il testo): le coppie testo/sfondo dei token di {@code tailwind.config.js}, in chiaro e in scuro. Un token ritoccato (o uno nuovo
 * dell'host) che porta una coppia sotto soglia fa fallire il test, invece di scoprirlo a occhio su un telefono al sole.
 */
class ThemeContrastTest {

    private static final double AA = 4.5;

    private static Map<String, String[]> tokens() throws IOException {
        Map<String, String[]> tokens = new HashMap<>();
        HexaTemplateRules.colourTokens(Files.readString(Path.of("src/main/tailwind/tailwind.config.js")))
                .forEach((name, pair) -> tokens.put(name, new String[] {pair.get(0), pair.get(1)}));
        return tokens;
    }

    private static double luminance(String hex) {
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = Integer.parseInt(hex.substring(1 + 2 * i, 3 + 2 * i), 16) / 255.0;
            c[i] = v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    private static double ratio(String a, String b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    @Test
    void textTokensKeepAtLeastAAContrastOnTheirBackgrounds() throws IOException {
        Map<String, String[]> tokens = tokens();
        List<String[]> pairs = List.of(
                new String[] {"ink", "canvas"}, new String[] {"ink", "surface"}, new String[] {"ink", "raised"},
                new String[] {"ink-muted", "canvas"}, new String[] {"ink-muted", "surface"}, new String[] {"ink-muted", "raised"},
                new String[] {"brand", "canvas"}, new String[] {"brand", "surface"}, new String[] {"brand-contrast", "brand"},
                new String[] {"danger", "canvas"}, new String[] {"danger", "surface"},
                new String[] {"warning", "canvas"}, new String[] {"warning", "surface"});
        for (String[] pair : pairs) {
            for (int mode = 0; mode < 2; mode++) {
                String foreground = tokens.get(pair[0])[mode];
                String background = tokens.get(pair[1])[mode];
                assertThat(ratio(foreground, background)).as(pair[0] + " su " + pair[1] + (mode == 0 ? " (chiaro)" : " (scuro)")).isGreaterThanOrEqualTo(AA);
            }
        }
    }
}
