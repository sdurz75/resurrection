package org.dual.resurrection.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Politica «tutti e soli i parametri generali» ({@code docs/guida/riferimento.md}): un parametro di deploy dell'app e' una variabile d'ambiente con
 * placeholder esplicito in {@code application.yml} E una riga del {@code .env.example}; il {@code .env.example} non elenca variabili che nessuno legge.
 * Le variabili {@code HX_*} sono delle librerie hexa: devono essere nella guida copiata in {@code docs/guida/riferimento.md}. Soglie e tempi non hanno
 * variabile. Non servono Docker ne' l'avvio dell'app.
 */
class ConfigPolicyTest {

    private static final String DOLLAR = Pattern.quote(String.valueOf((char) 36));
    /** Un placeholder di Spring (dollaro e graffa) con un nome da variabile d'ambiente (maiuscolo), con o senza default. */
    private static final Pattern PLACEHOLDER = Pattern.compile(DOLLAR + "\\{([A-Z][A-Z0-9_]*)[:}]");
    /** Una riga del .env.example, attiva o commentata: {@code NOME=} o {@code #NOME=}. */
    private static final Pattern ENV_LINE = Pattern.compile("(?m)^#?([A-Z][A-Z0-9_]*)=");

    @Test
    void everyHostVariableIsInEnvExample() throws IOException {
        Set<String> example = envExample();
        assertThat(hostOnly(placeholders())).as("variabili lette da application.yml e assenti dal .env.example").isSubsetOf(example);
    }

    @Test
    void envExampleListsOnlyVariablesSomeoneReads() throws IOException {
        Set<String> read = placeholders();
        assertThat(hostOnly(envExample())).as("variabili del .env.example che application.yml non legge").isSubsetOf(read);
    }

    @Test
    void libraryVariablesOfEnvExampleAreDocumented() throws IOException {
        String reference = Files.readString(Path.of("docs/guida/riferimento.md"));
        Set<String> unknown = new TreeSet<>();
        for (String name : envExample()) {
            if (name.startsWith("HX_") && !reference.contains(name)) {
                unknown.add(name);
            }
        }
        assertThat(unknown).as("variabili HX_* del .env.example assenti da docs/guida/riferimento.md").isEmpty();
    }

    /** Le variabili dell'host: senza il prefisso {@code HX_} delle librerie e senza {@code SERVER_*} (Spring Boot, gia' nel core). */
    private static Set<String> hostOnly(Set<String> names) {
        Set<String> host = new TreeSet<>();
        for (String name : names) {
            if (!name.startsWith("HX_") && !name.startsWith("SERVER_")) {
                host.add(name);
            }
        }
        return host;
    }

    /** I placeholder di {@code application.yml} e quelli scritti nel Java dell'host (es. un campo con {@code @Value}). */
    private static Set<String> placeholders() throws IOException {
        Set<String> found = new TreeSet<>(names(PLACEHOLDER, Files.readString(Path.of("src/main/resources/application.yml"))));
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                found.addAll(names(PLACEHOLDER, Files.readString(file)));
            }
        }
        return found;
    }

    private static Set<String> envExample() throws IOException {
        return names(ENV_LINE, Files.readString(Path.of(".env.example")));
    }

    private static Set<String> names(Pattern pattern, String text) {
        Set<String> found = new TreeSet<>();
        Matcher m = pattern.matcher(text);
        while (m.find()) {
            found.add(m.group(1));
        }
        return found;
    }
}
