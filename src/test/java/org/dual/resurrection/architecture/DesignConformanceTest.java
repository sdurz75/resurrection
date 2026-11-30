package org.dual.resurrection.architecture;

import java.util.stream.Stream;
import com.trenolab.hexa.support.HexaTemplateRules;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Il brief di design di hexa ({@code docs/design/mobile/compiti-host.md}) in regole strutturali sui template dell'host ({@code HexaTemplateRules} di
 * hexa-test-support): colori solo del tema, componenti del kit, accessibilita' dei pulsanti a sola icona, briciole su ogni pagina tranne la Home. Una violazione
 * si corregge nel template, non allentando la regola. Non servono Docker ne' l'avvio dell'app.
 */
class DesignConformanceTest {

    @TestFactory
    Stream<DynamicTest> briefRules() {
        return HexaTemplateRules.dynamicTests();
    }
}
