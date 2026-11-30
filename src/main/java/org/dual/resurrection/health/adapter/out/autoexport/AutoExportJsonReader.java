package org.dual.resurrection.health.adapter.out.autoexport;

import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.dual.resurrection.health.domain.DayValues;
import org.dual.resurrection.health.domain.HealthExport;
import org.dual.resurrection.health.domain.HealthImportException;
import org.dual.resurrection.health.domain.SleepValues;
import org.dual.resurrection.health.domain.VitalValues;
import org.dual.resurrection.health.domain.WorkoutValues;
import org.dual.resurrection.health.port.out.IHealthExportReader;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Legge un export JSON di Health Auto Export ({@code {"data": {"metrics": [...], "workouts": [...]}}}) in STREAMING: delle metriche legge solo quelle che
 * servono, degli allenamenti solo i campi di riepilogo (i dettagli minuto per minuto, che sono quasi tutto il file, si saltano senza leggerli).
 * <ul>
 *   <li>le metriche cumulative (energia attiva e a riposo, passi, ore in piedi) si SOMMANO per giorno: un export orario ha molte righe per giorno;</li>
 *   <li>il peso e' l'ultima misura del giorno; il sonno l'ultima voce del giorno (il giorno del risveglio);</li>
 *   <li>le unita' si leggono dal file (kJ/kcal, kg/lb, km/mi/m); una metrica in un'unita' sconosciuta si salta e si dichiara;</li>
 *   <li>il giorno viene dalla data scritta nel file, con il suo offset ({@code 2026-10-28 00:00:00 +0100}): mai convertita nel fuso della JVM.</li>
 * </ul>
 * Nessun valore finisce nei log: in caso di errore il messaggio e' solo una chiave del bundle.
 */
@Component
class AutoExportJsonReader implements IHealthExportReader {

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss xx");
    private static final BigDecimal KJ_PER_KCAL = new BigDecimal("4.184");
    private static final BigDecimal KG_PER_LB = new BigDecimal("0.45359237");
    private static final BigDecimal KM_PER_MI = new BigDecimal("1.609344");
    private static final BigDecimal SIXTY = BigDecimal.valueOf(60);

    private final ObjectMapper mapper;

    AutoExportJsonReader(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /** Gli accumulatori per giorno, nell'ordine delle date. */
    private static final class Day {
        BigDecimal active;
        BigDecimal basal;
        BigDecimal steps;
        BigDecimal stand;
        BigDecimal weight;
        OffsetDateTime weightAt;
        BigDecimal waist;
        OffsetDateTime waistAt;
        BigDecimal vo2;
        OffsetDateTime vo2At;
        final Mean resting = new Mean();
        final Mean walking = new Mean();
        final Mean hrv = new Mean();
        final Mean resp = new Mean();
        SleepValues sleep;

        boolean hasVitals() {
            return waist != null || vo2 != null || resting.n > 0 || walking.n > 0 || hrv.n > 0 || resp.n > 0;
        }
    }

    /** La media dei campioni di un giorno. */
    private static final class Mean {
        BigDecimal sum = BigDecimal.ZERO;
        int n;

        void add(BigDecimal v) {
            sum = sum.add(v);
            n++;
        }

        BigDecimal value() {
            return n == 0 ? null : sum.divide(BigDecimal.valueOf(n), 1, RoundingMode.HALF_UP);
        }
    }

    @Override
    public HealthExport read(InputStream json) {
        Map<LocalDate, Day> days = new TreeMap<>();
        List<WorkoutValues> workouts = new ArrayList<>();
        Set<String> skipped = new TreeSet<>();
        boolean sawData = false;
        try (JsonParser p = mapper.createParser(json)) {
            if (p.nextToken() != JsonToken.START_OBJECT) {
                throw new HealthImportException("health.error.notAutoExport");
            }
            while (p.nextToken() == JsonToken.PROPERTY_NAME) {
                String field = p.currentName();
                p.nextToken();
                if (!"data".equals(field) || p.currentToken() != JsonToken.START_OBJECT) {
                    p.skipChildren();
                    continue;
                }
                sawData = true;
                while (p.nextToken() == JsonToken.PROPERTY_NAME) {
                    String section = p.currentName();
                    JsonToken start = p.nextToken();
                    if ("metrics".equals(section) && start == JsonToken.START_ARRAY) {
                        while (p.nextToken() == JsonToken.START_OBJECT) {
                            metric(tree(p), days, skipped);
                        }
                    } else if ("workouts".equals(section) && start == JsonToken.START_ARRAY) {
                        while (p.nextToken() == JsonToken.START_OBJECT) {
                            WorkoutValues w = workout(p);
                            if (w != null) {
                                workouts.add(w);
                            }
                        }
                    } else {
                        p.skipChildren();
                    }
                }
            }
        } catch (JacksonException e) {
            throw new HealthImportException("health.error.malformed");
        }
        if (!sawData) {
            throw new HealthImportException("health.error.notAutoExport");
        }
        List<DayValues> out = new ArrayList<>();
        days.forEach((date, d) -> out.add(new DayValues(date, kcal2(d.active), kcal2(d.basal), d.steps == null ? null : d.steps.setScale(0, RoundingMode.HALF_UP)
                .intValueExact(), d.weight == null ? null : d.weight.setScale(2, RoundingMode.HALF_UP), d.sleep,
                d.stand == null ? null : d.stand.setScale(0, RoundingMode.HALF_UP).intValueExact(),
                d.hasVitals() ? new VitalValues(d.waist == null ? null : d.waist.setScale(1, RoundingMode.HALF_UP), d.resting.value(), d.walking.value(),
                        d.hrv.value(), d.vo2 == null ? null : d.vo2.setScale(1, RoundingMode.HALF_UP), d.resp.value()) : null)));
        return new HealthExport(out, workouts, List.copyOf(skipped));
    }

    private static void metric(JsonNode m, Map<LocalDate, Day> days, Set<String> skipped) {
        String name = m.path("name").asString("");
        String units = m.path("units").asString("");
        JsonNode data = m.path("data");
        if (!data.isArray()) {
            return;
        }
        switch (name) {
            case "active_energy", "basal_energy_burned" -> {
                BigDecimal factor = energyFactor(units);
                if (factor == null) {
                    skipped.add(name + " (" + units + ")");
                    return;
                }
                for (JsonNode point : data) {
                    LocalDate date = localDate(point.path("date"));
                    BigDecimal qty = number(point.path("qty"));
                    if (date == null || qty == null) {
                        continue;
                    }
                    Day d = days.computeIfAbsent(date, k -> new Day());
                    BigDecimal kcal = qty.divide(factor, 6, RoundingMode.HALF_UP);
                    if (name.equals("active_energy")) {
                        d.active = d.active == null ? kcal : d.active.add(kcal);
                    } else {
                        d.basal = d.basal == null ? kcal : d.basal.add(kcal);
                    }
                }
            }
            case "step_count", "apple_stand_hour" -> {
                for (JsonNode point : data) {
                    LocalDate date = localDate(point.path("date"));
                    BigDecimal qty = number(point.path("qty"));
                    if (date != null && qty != null) {
                        Day d = days.computeIfAbsent(date, k -> new Day());
                        if (name.equals("step_count")) {
                            d.steps = d.steps == null ? qty : d.steps.add(qty);
                        } else {
                            d.stand = d.stand == null ? qty : d.stand.add(qty);
                        }
                    }
                }
            }
            case "weight_body_mass" -> {
                BigDecimal factor = switch (units) {
                    case "kg" -> BigDecimal.ONE;
                    case "lb", "lbs" -> KG_PER_LB;
                    default -> null;
                };
                if (factor == null) {
                    skipped.add(name + " (" + units + ")");
                    return;
                }
                for (JsonNode point : data) {
                    OffsetDateTime at = dateTime(point.path("date"));
                    BigDecimal qty = number(point.path("qty"));
                    if (at == null || qty == null) {
                        continue;
                    }
                    Day d = days.computeIfAbsent(at.toLocalDate(), k -> new Day());
                    if (d.weightAt == null || !at.isBefore(d.weightAt)) {
                        d.weight = qty.multiply(factor);
                        d.weightAt = at;
                    }
                }
            }
            case "sleep_analysis" -> {
                if (!units.isEmpty() && !units.equals("hr")) {
                    skipped.add(name + " (" + units + ")");
                    return;
                }
                for (JsonNode point : data) {
                    LocalDate date = localDate(point.path("date"));
                    BigDecimal total = number(point.path("totalSleep"));
                    if (date == null || total == null) {
                        continue;
                    }
                    OffsetDateTime start = dateTime(point.path("sleepStart"));
                    OffsetDateTime end = dateTime(point.path("sleepEnd"));
                    days.computeIfAbsent(date, k -> new Day()).sleep = new SleepValues(h(total), h(number(point.path("deep"))), h(number(point.path("rem"))),
                            h(number(point.path("core"))), h(number(point.path("awake"))), start == null ? null : start.toInstant(),
                            end == null ? null : end.toInstant());
                }
            }
            case "waist_circumference" -> {
                BigDecimal factor = switch (units) {
                    case "cm" -> BigDecimal.ONE;
                    case "in" -> new BigDecimal("2.54");
                    case "m" -> BigDecimal.valueOf(100);
                    default -> null;
                };
                if (factor == null) {
                    skipped.add(name + " (" + units + ")");
                    return;
                }
                for (JsonNode point : data) {
                    OffsetDateTime at = dateTime(point.path("date"));
                    BigDecimal qty = number(point.path("qty"));
                    if (at != null && qty != null) {
                        Day d = days.computeIfAbsent(at.toLocalDate(), k -> new Day());
                        if (d.waistAt == null || !at.isBefore(d.waistAt)) {
                            d.waist = qty.multiply(factor);
                            d.waistAt = at;
                        }
                    }
                }
            }
            case "vo2_max" -> {
                if (!units.startsWith("ml")) {
                    skipped.add(name + " (" + units + ")");
                    return;
                }
                for (JsonNode point : data) {
                    OffsetDateTime at = dateTime(point.path("date"));
                    BigDecimal qty = number(point.path("qty"));
                    if (at != null && qty != null) {
                        Day d = days.computeIfAbsent(at.toLocalDate(), k -> new Day());
                        if (d.vo2At == null || !at.isBefore(d.vo2At)) {
                            d.vo2 = qty;
                            d.vo2At = at;
                        }
                    }
                }
            }
            case "resting_heart_rate", "walking_heart_rate_average", "respiratory_rate", "heart_rate_variability" -> {
                if (!units.equals(name.equals("heart_rate_variability") ? "ms" : "count/min")) {
                    skipped.add(name + " (" + units + ")");
                    return;
                }
                for (JsonNode point : data) {
                    LocalDate date = localDate(point.path("date"));
                    BigDecimal qty = number(point.path("qty"));
                    if (date != null && qty != null) {
                        Day d = days.computeIfAbsent(date, k -> new Day());
                        switch (name) {
                            case "resting_heart_rate" -> d.resting.add(qty);
                            case "walking_heart_rate_average" -> d.walking.add(qty);
                            case "respiratory_rate" -> d.resp.add(qty);
                            default -> d.hrv.add(qty);
                        }
                    }
                }
            }
            default -> {
                // altre metriche: non servono (si ignorano senza dichiararle)
            }
        }
    }

    /** Un allenamento: legge i soli campi di riepilogo, salta il resto (le serie minuto per minuto). Senza id, nome, inizio, fine o durata = scartato. */
    private WorkoutValues workout(JsonParser p) {
        String id = null;
        String name = null;
        OffsetDateTime start = null;
        OffsetDateTime end = null;
        BigDecimal durationSec = null;
        BigDecimal active = null;
        BigDecimal total = null;
        BigDecimal distance = null;
        BigDecimal avgHr = null;
        BigDecimal maxHr = null;
        BigDecimal userEffort = null;
        BigDecimal estimatedEffort = null;
        while (p.nextToken() == JsonToken.PROPERTY_NAME) {
            String field = p.currentName();
            p.nextToken();
            switch (field) {
                case "id" -> id = text(p);
                case "name" -> name = text(p);
                case "start" -> start = dateTime(text(p));
                case "end" -> end = dateTime(text(p));
                case "duration" -> durationSec = number(tree(p));
                case "activeEnergyBurned" -> active = energy(tree(p));
                case "totalEnergy" -> total = energy(tree(p));
                case "distance" -> distance = distance(tree(p));
                case "avgHeartRate" -> avgHr = number(tree(p).path("qty"));
                case "maxHeartRate" -> maxHr = number(tree(p).path("qty"));
                case "effortScore" -> userEffort = number(tree(p).path("qty"));
                case "estimatedEffortScore" -> estimatedEffort = number(tree(p).path("qty"));
                default -> p.skipChildren();
            }
        }
        if (id == null || id.isBlank() || id.length() > 64 || name == null || start == null || end == null || durationSec == null || durationSec.signum() <= 0) {
            return null;
        }
        BigDecimal effort = valid(userEffort) != null ? valid(userEffort) : valid(estimatedEffort);
        return new WorkoutValues(id, name.length() > 120 ? name.substring(0, 120) : name, start, end, durationSec.divide(SIXTY, 2, RoundingMode.HALF_UP),
                kcal2(active), kcal2(total), distance == null ? null : distance.setScale(3, RoundingMode.HALF_UP), hr(avgHr), hr(maxHr), effort,
                valid(userEffort) != null);
    }

    /**
     * Il valore corrente come albero, lasciando il parser sul suo ultimo token. ({@code ObjectMapper#readTree(JsonParser)} in Jackson 3 controlla che dopo
     * il valore non ci sia altro, e nello streaming c'e' sempre.)
     */
    private static JsonNode tree(JsonParser p) {
        return p.readValueAsTree();
    }

    private static BigDecimal valid(BigDecimal effort) {
        return effort == null || effort.compareTo(BigDecimal.ONE) < 0 || effort.compareTo(BigDecimal.TEN) > 0 ? null : effort.setScale(1, RoundingMode.HALF_UP);
    }

    private static String text(JsonParser p) {
        return p.currentToken() == JsonToken.VALUE_STRING ? p.getString() : null;
    }

    /** Un'energia {qty, units} in kcal, o {@code null} se l'unita' e' sconosciuta. */
    private static BigDecimal energy(JsonNode node) {
        BigDecimal factor = energyFactor(node.path("units").asString(""));
        BigDecimal qty = number(node.path("qty"));
        return factor == null || qty == null ? null : qty.divide(factor, 6, RoundingMode.HALF_UP);
    }

    private static BigDecimal distance(JsonNode node) {
        BigDecimal qty = number(node.path("qty"));
        if (qty == null) {
            return null;
        }
        return switch (node.path("units").asString("")) {
            case "km" -> qty;
            case "mi" -> qty.multiply(KM_PER_MI);
            case "m" -> qty.divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
            default -> null;
        };
    }

    /** Quanti di quell'unita' fanno 1 kcal (kJ = 4,184); {@code null} = unita' sconosciuta. */
    private static BigDecimal energyFactor(String units) {
        return switch (units) {
            case "kcal", "Cal", "cal" -> BigDecimal.ONE;
            case "kJ", "kj" -> KJ_PER_KCAL;
            default -> null;
        };
    }

    private static BigDecimal number(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull() || !(node.isNumber() || node.isString())) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(node.asString("").strip());
            return value.signum() < 0 ? null : value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalDate localDate(JsonNode node) {
        OffsetDateTime at = dateTime(node);
        return at == null ? null : at.toLocalDate();
    }

    private static OffsetDateTime dateTime(JsonNode node) {
        return node == null || !node.isString() ? null : dateTime(node.asString(""));
    }

    static OffsetDateTime dateTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(text.strip(), DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static BigDecimal kcal2(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal h(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal hr(BigDecimal value) {
        return value == null ? null : value.setScale(1, RoundingMode.HALF_UP);
    }
}
