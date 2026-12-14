package org.dual.resurrection.insight.adapter.in.web;

import org.dual.resurrection.intake.port.in.IUserZone;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.health.domain.CalibrationParams;
import org.dual.resurrection.health.domain.EnergyBalance;
import org.dual.resurrection.health.domain.WatchCalibration;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.port.in.IHealth;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Il corpo nel tempo ({@code /body}): peso, giro vita e bilancio calorico con apporto (barre tenui) e consumo (tratteggio) sovrapposti sull'asse destro (il bilancio, a barre dallo zero, no), e a parte le
 * metriche cardio-respiratorie (una alla volta, scelta coi chip) con il peso a confronto. Finestre di 30, 90 o 182 giorni; oltre 90 giorni i punti sono
 * medie di settimana (altrimenti l'apporto giornaliero e' solo rumore). Dati sanitari: nessun valore finisce nei log, negli eventi o nella chat.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class BodyController {

    static final List<Integer> WINDOWS = List.of(30, 90, 182);
    private static final int WEEKLY_FROM = 91;
    /** Da questa finestra in su (e sotto la settimanale) il consumo giornaliero e' una media mobile centrata: a 30 giorni i punti sono pochi e restano grezzi. */
    private static final int SMOOTH_ABOVE = 30;
    /** Giorni per lato della media mobile del consumo (2 = media di 5 giorni): meno aggressiva della settimana intera dei 182 giorni. */
    private static final int SMOOTH_RADIUS = 2;
    /** Giorni per lato della tendenza del bilancio (3 = media di 7 giorni, una settimana intera: il bilancio di un giorno dipende dal giorno della settimana). */
    private static final int BALANCE_TREND_RADIUS = 3;

    private final IHealth health;
    private final IIntakeAnalysis analysis;
    private final Messages messages;
    private final IUserZone userZone;
    private final WatchCorrectionView watchView;

    public BodyController(IHealth health, IIntakeAnalysis analysis, Messages messages, IUserZone userZone, WatchCorrectionView watchView) {
        this.watchView = watchView;
        this.health = health;
        this.analysis = analysis;
        this.messages = messages;
        this.userZone = userZone;
    }

    /**
     * Che cosa sovrapporre a peso, giro vita e bilancio (che si vedono sempre), ognuno includibile/escludibile da solo: l'apporto (barre) e il consumo (linea
     * tratteggiata, stesso asse destro). Parametro {@code kcal}: elenco separato da virgole ({@code none} = niente; assente = apporto e consumo; voci
     * sconosciute, come il vecchio {@code balance}, ignorate).
     */
    record Kcal(boolean intake, boolean burned) {

        static Kcal parse(String value) {
            if (value == null || value.isBlank() || value.equalsIgnoreCase("true") || value.equalsIgnoreCase("flow")) {
                return new Kcal(true, true);
            }
            List<String> parts = List.of(value.toLowerCase(Locale.ROOT).split(","));
            return new Kcal(parts.contains("intake"), parts.contains("burned"));
        }

        String param() {
            List<String> on = new ArrayList<>();
            if (intake) {
                on.add("intake");
            }
            if (burned) {
                on.add("burned");
            }
            return on.isEmpty() ? "none" : String.join(",", on);
        }

        Kcal toggled(String which) {
            return new Kcal(intake != which.equals("intake"), burned != which.equals("burned"));
        }
    }

    record Choice(String key, String label, boolean selected) {
    }

    /**
     * La scheda «Calibrazione dell'orologio»: {@code headline} = il fattore attuale o perche' manca; {@code lines} = come e' stato stimato (finestra, giorni,
     * pesate, peso e giro vita, giorni lasciati fuori); {@code chart} = il fattore nel tempo (vuoto senza stime nel periodo).
     */
    record CalibrationCard(String headline, List<String> lines, ChartSpec chart, String desc, boolean hasChart) {
    }

    /** Un grafico con titolo, unita' dei due assi (il destro e' vuoto senza confronto), riepilogo e descrizione per chi non vede il disegno. */
    record Card(String title, String leftUnit, String rightLabel, String summary, ChartSpec chart, String desc) {
    }

    @GetMapping("/body")
    public String body(@RequestParam(required = false) Integer days, @RequestParam(required = false) String metric,
                       @RequestParam(required = false) String kcal, @RequestParam(required = false) String watch, Model model,
                       @RequestHeader(value = "HX-Target", required = false) String htmxTarget) {
        Locale locale = LocaleContextHolder.getLocale();
        int window = days != null && WINDOWS.contains(days) ? days : 90;
        LocalDate today = LocalDate.now(userZone.zone());
        LocalDate from = today.minusDays(window - 1L);
        Map<LocalDate, HealthDay> healthDays = new HashMap<>();
        health.days(from, today).forEach(d -> healthDays.put(d.getLocalDate(), d));
        Kcal view = Kcal.parse(kcal);
        Map<LocalDate, BigDecimal> intake = new HashMap<>();
        List<DayTotals> intakeDays = analysis.analyze(from, today).days();
        for (DayTotals d : intakeDays) {
            // oggi e' in corso: un apporto parziale sembrerebbe un giorno magro
            if (d.entries() > 0 && !d.date().equals(today)) {
                intake.put(d.date(), d.total().kcal());
            }
        }
        // consumo (attiva + a riposo) e bilancio solo dove sono onesti (giorni che contano, oggi escluso): vedi EnergyBalance
        WatchCorrectionView.Resolved watchCorrection = watchView.resolve(watch, from, today, locale);
        EnergyBalance energy = EnergyBalance.of(intakeDays, new ArrayList<>(healthDays.values()), today, health.typical(), watchCorrection.correction());
        BodyMetric cardio = BodyMetric.parseCardio(metric);
        int bucket = window >= WEEKLY_FROM ? 7 : 1;

        // lo stesso confronto (apporto, consumo) su peso, giro vita e bilancio
        Function<LocalDate, BigDecimal> eaten = view.intake() ? intake::get : d -> null;
        Function<LocalDate, BigDecimal> rawBurned = d -> d.equals(today) ? null : energy.expenditure().get(d);
        // il consumo ha la variabilita' degli allenamenti: nella finestra intermedia (giornaliera ma fitta) si disegna la media mobile, il giorno resta un buco se manca
        int radius = bucket == 1 && window > SMOOTH_ABOVE ? SMOOTH_RADIUS : 0;
        Function<LocalDate, BigDecimal> burnedDay = smoothed(rawBurned, radius);
        Function<LocalDate, BigDecimal> burned = view.burned() ? burnedDay : null;
        String burnedTip = radius == 0 ? messages.get("body.tip.burned") : messages.get("body.tip.burned.avg", 2 * radius + 1);
        OverlayChart.Overlay flow = view.intake() || view.burned() ? OverlayChart.Overlay.FLOW : OverlayChart.Overlay.NONE;
        String flowAxis = view.intake() ? "body.axis.kcal" : "body.axis.burned";
        List<Card> body = new ArrayList<>();
        for (BodyMetric m : List.of(BodyMetric.WEIGHT, BodyMetric.WAIST)) {
            body.add(card(m, from, today, bucket, healthDays, eaten, burned, burnedTip, flow, flowAxis, locale));
        }
        body.add(balanceCard(energy, from, today, bucket, intake::get, locale));
        Function<LocalDate, BigDecimal> weight = d -> healthDays.get(d) == null ? null : healthDays.get(d).getWeightKg();
        Card cardioCard = card(cardio, from, today, bucket, healthDays, weight, null, null, OverlayChart.Overlay.LINE, "body.axis.weight", locale);

        List<Choice> windows = new ArrayList<>();
        for (Integer w : WINDOWS) {
            windows.add(new Choice(String.valueOf(w), messages.get("dashboard.window.days", w), w == window));
        }
        List<Choice> cardios = new ArrayList<>();
        for (BodyMetric m : BodyMetric.values()) {
            if (m.cardio()) {
                cardios.add(new Choice(m.key(), messages.get(m.labelKey()), m == cardio));
            }
        }
        model.addAttribute("window", window);
        model.addAttribute("metric", cardio.key());
        model.addAttribute("windows", windows);
        model.addAttribute("cardios", cardios);
        model.addAttribute("cards", body);
        model.addAttribute("cardio", cardioCard);
        model.addAttribute("weekly", bucket > 1);
        model.addAttribute("hasKcal", !intake.isEmpty());
        model.addAttribute("kcalParam", view.param());
        model.addAttribute("watch", watchCorrection.toggle());
        model.addAttribute("calibration", calibrationCard(watchCorrection.calibration(), from, today, locale));
        model.addAttribute("showIntake", view.intake());
        model.addAttribute("hasBurned", !energy.expenditure().isEmpty());
        model.addAttribute("kcalModes", List.of(new Choice("intake", messages.get("body.kcal.mode.intake"), view.intake()),
                new Choice("burned", messages.get("body.kcal.mode.burned"), view.burned())));
        // l'indirizzo di ogni chip e' l'insieme attuale con quella voce invertita
        model.addAttribute("kcalLinks", Map.of("intake", view.toggled("intake").param(), "burned", view.toggled("burned").param()));
        model.addAttribute("hasData", healthDays.values().stream().anyMatch(d -> BodyMetric.WEIGHT.of(d) != null || BodyMetric.WAIST.of(d) != null
                || d.getRestingHr() != null || d.getHrvMs() != null || d.getVo2Max() != null || d.getRespRate() != null || d.getWalkingHr() != null));
        return "body".equals(htmxTarget) ? "fragments/app/body :: panel" : "app/body";
    }

    /** La calibrazione dell'orologio: la stima piu' recente spiegata e il fattore nel tempo nel periodo mostrato. */
    private CalibrationCard calibrationCard(WatchCalibration.Calibration c, LocalDate from, LocalDate today, Locale locale) {
        DateTimeFormatter dm = DateTimeFormatter.ofPattern("d/M", locale);
        DateTimeFormatter dmy = DateTimeFormatter.ofPattern("d MMM yyyy", locale);
        NumberFormat one = NumberFormat.getNumberInstance(locale);
        one.setMinimumFractionDigits(1);
        one.setMaximumFractionDigits(2);
        List<String> lines = new ArrayList<>();
        String headline;
        WatchCalibration.Estimate e = c.latestEstimate().orElse(null);
        if (e == null) {
            headline = messages.get("watch.gap." + c.latest().map(w -> w.gap().name()).orElse("NO_DATA"));
        } else {
            headline = messages.get("watch.card.factor", WatchCorrectionView.factor(e.factor(), locale), WatchCorrectionView.percent(e.factor()),
                    WatchCorrectionView.factor(e.low(), locale), WatchCorrectionView.factor(e.high(), locale));
            WatchCalibration.Window last = c.latest().orElseThrow();
            if (last.gap() != null) {
                // l'ultima finestra non ha una stima: il fattore applicato e' quello tenuto dall'ultima stima, e si dice che e' fermo
                lines.add(messages.get("watch.card.stale", e.end().format(dmy), messages.get("watch.gap." + last.gap().name())));
            }
            lines.add(messages.get("watch.card.window", e.windowFrom().format(dmy), e.end().format(dmy), e.pairedDays(), e.weighIns(), e.rejectedWeighIns()));
            lines.add(messages.get("watch.card.weight", (e.weightKgPerWeek() > 0 ? "+" : "") + one.format(e.weightKgPerWeek()),
                    Numbers.kcal(BigDecimal.valueOf(e.meanIntake()), locale), Numbers.kcal(BigDecimal.valueOf(e.meanWatch()), locale)));
            if (e.waistCmPerWeek() == null) {
                lines.add(messages.get("watch.card.waist.none"));
            } else {
                String waist = (e.waistCmPerWeek() > 0 ? "+" : "") + one.format(e.waistCmPerWeek());
                lines.add(messages.get(e.waistDisagrees() ? "watch.card.waist.disagrees" : "watch.card.waist.agrees", waist));
            }
            if (Math.abs(e.factor() - e.rawFactor()) >= 0.005) {
                lines.add(messages.get("watch.card.shrunk", WatchCorrectionView.factor(e.rawFactor(), locale)));
            }
            Map<WatchCalibration.DayUse, Integer> left = new java.util.EnumMap<>(WatchCalibration.DayUse.class);
            for (LocalDate d = e.windowFrom(); !d.isAfter(e.end()); d = d.plusDays(1)) {
                WatchCalibration.DayUse use = c.uses().get(d);
                if (use != null && use != WatchCalibration.DayUse.USED && use != WatchCalibration.DayUse.TODAY) {
                    left.merge(use, 1, Integer::sum);
                }
            }
            if (!left.isEmpty()) {
                List<String> parts = new ArrayList<>();
                left.forEach((use, n) -> parts.add(messages.get("watch.use." + use.name()) + " " + n));
                lines.add(messages.get("watch.card.left", String.join(" · ", parts)));
            }
        }
        List<CalibrationChart.Point> points = new ArrayList<>();
        Map<LocalDate, WatchCalibration.Estimate> byEnd = new HashMap<>();
        c.windows().stream().filter(w -> w.estimate() != null).forEach(w -> byEnd.put(w.end(), w.estimate()));
        for (LocalDate d = from; d.isBefore(today); d = d.plusDays(1)) {
            WatchCalibration.Estimate x = byEnd.get(d);
            points.add(x == null ? new CalibrationChart.Point(d.format(dm), null, null, null, messages.get("watch.chart.none"))
                    : new CalibrationChart.Point(d.format(dm), scale(x.factor()), scale(x.low()), scale(x.high()),
                            messages.get("watch.chart.tip", WatchCorrectionView.factor(x.factor(), locale), WatchCorrectionView.factor(x.low(), locale),
                                    WatchCorrectionView.factor(x.high(), locale))));
        }
        ChartSpec chart = CalibrationChart.of(points, messages.get("watch.chart.factor"), messages.get("watch.chart.band"), messages.get("watch.chart.reference"),
                locale);
        return new CalibrationCard(headline, lines, chart, headline + (lines.isEmpty() ? "" : " " + String.join(" ", lines)), chart.hasData("factor"));
    }

    private static BigDecimal scale(double v) {
        return BigDecimal.valueOf(v).setScale(3, RoundingMode.HALF_UP);
    }

    private Card card(BodyMetric metric, LocalDate from, LocalDate to, int bucket, Map<LocalDate, HealthDay> days, Function<LocalDate, BigDecimal> overlay,
                      Function<LocalDate, BigDecimal> extra, String extraTip, OverlayChart.Overlay kind, String axisKey, Locale locale) {
        Function<LocalDate, BigDecimal> main = d -> days.get(d) == null ? null : metric.of(days.get(d));
        boolean bars = kind != OverlayChart.Overlay.LINE;
        // senza sovrapposizione il vincolo del tooltip e dell'asse destro cade: la funzione overlay non viene usata
        Function<LocalDate, BigDecimal> ov = kind == OverlayChart.Overlay.NONE ? d -> null : overlay;
        List<OverlayChart.Point> points = points(from, to, bucket, main, ov, extra, extraTip, metric.unit(), kind, false, locale);
        String title = messages.get(metric.labelKey()) + " (" + metric.unit() + ")";
        ChartSpec chart = OverlayChart.of(points, kind, title, messages.get(axisKey), locale, metric.unit(), bars ? "kcal" : "kg", messages.get("body.axis.burned"));
        String rightLabel = chart.hasAxis("right") ? messages.get(axisKey) : "";
        String summary = summary(metric, from, to, main, locale);
        return new Card(title, metric.unit(), rightLabel, summary, chart, title + (summary.isEmpty() ? "" : ": " + summary));
    }

    /**
     * Il bilancio apporto - consumo (medio per bucket): barre divergenti dallo zero (surplus sopra, deficit sotto), con la tendenza a 7 giorni dove il punto e'
     * il giorno e la linea del bilancio medio. Apporto e consumo non si disegnano (stanno nel tooltip, sugli stessi giorni del bilancio, cosi' la differenza
     * torna) e non dipendono dai chip: quelli valgono per peso e giro vita.
     */
    private Card balanceCard(EnergyBalance energy, LocalDate from, LocalDate to, int bucket, Function<LocalDate, BigDecimal> intake, Locale locale) {
        Function<LocalDate, BigDecimal> balance = energy.balance()::get;
        Function<LocalDate, BigDecimal> eaten = d -> balance.apply(d) == null ? null : intake.apply(d);
        Function<LocalDate, BigDecimal> burned = d -> balance.apply(d) == null ? null : energy.expenditure().get(d);
        List<OverlayChart.Point> points = points(from, to, bucket, balance, eaten, burned, messages.get("body.tip.burned"), "kcal", OverlayChart.Overlay.FLOW, true, locale);
        BigDecimal average = energy.averageBalance();
        ChartSpec.Reference averageLine = average == null ? null : new ChartSpec.Reference(average, messages.get("body.balance.avg", signed(average, locale)));
        String title = messages.get("body.balance.title") + " (kcal)";
        int trendRadius = bucket == 1 ? BALANCE_TREND_RADIUS : 0;
        ChartSpec chart = OverlayChart.balance(points, trendRadius, messages.get("body.balance.surplus"), messages.get("body.balance.deficit"),
                messages.get("body.balance.trend", 2 * BALANCE_TREND_RADIUS + 1), averageLine, locale);
        String summary = "";
        if (average != null) {
            BigDecimal total = average.multiply(BigDecimal.valueOf(energy.balanceDays()));
            BigDecimal kg = total.divide(BigDecimal.valueOf(CalibrationParams.DEFAULTS.kcalPerKg()), 1, RoundingMode.HALF_UP);
            summary = messages.get("body.balance.summary", signed(average, locale), energy.balanceDays(), signed(total, locale), signedKg(kg, locale));
        }
        return new Card(title, "kcal", "", summary, chart, title + (summary.isEmpty() ? "" : ": " + summary));
    }

    private static String signed(BigDecimal kcal, Locale locale) {
        String n = Numbers.kcal(kcal, locale);
        return kcal.setScale(0, RoundingMode.HALF_UP).signum() > 0 ? "+" + n : n;
    }

    private static String signedKg(BigDecimal kg, Locale locale) {
        String n = Numbers.grams(kg, locale);
        return kg.signum() > 0 ? "+" + n : n;
    }

    /** I bucket dal piu' vecchio: l'ultimo finisce a {@code to}; il valore e' la media dei giorni che hanno il dato. */
    private List<OverlayChart.Point> points(LocalDate from, LocalDate to, int bucket, Function<LocalDate, BigDecimal> main,
                                            Function<LocalDate, BigDecimal> overlay, Function<LocalDate, BigDecimal> extra, String extraTip, String unit,
                                            OverlayChart.Overlay kind, boolean signed, Locale locale) {
        DateTimeFormatter dm = DateTimeFormatter.ofPattern("d/M", locale);
        List<OverlayChart.Point> out = new ArrayList<>();
        LocalDate end = to;
        while (!end.isBefore(from)) {
            LocalDate start = end.minusDays(bucket - 1L).isBefore(from) ? from : end.minusDays(bucket - 1L);
            BigDecimal m = mean(start, end, main);
            BigDecimal o = mean(start, end, overlay);
            BigDecimal x = extra == null ? null : mean(start, end, extra);
            String when = start.equals(end) ? start.format(dm) : start.format(dm) + "–" + end.format(dm);
            StringBuilder label = new StringBuilder(when).append(": ");
            label.append(m == null ? messages.get("body.noValue") : (signed && m.signum() > 0 ? "+" : "") + (signed ? Numbers.kcal(m, locale) : Numbers.grams(m, locale)) + " " + unit);
            if (o != null) {
                label.append(" · ").append(switch (kind) {
                    case LINE -> Numbers.grams(o, locale) + " kg";
                    default -> messages.get("body.tip.intake") + " " + Numbers.kcal(o, locale) + " kcal";
                });
            }
            if (x != null) {
                label.append(" · ").append(extraTip).append(' ').append(Numbers.kcal(x, locale)).append(" kcal");
            }
            out.add(0, new OverlayChart.Point(end.format(dm), m, o, label.toString(), x));
            end = start.minusDays(1);
        }
        // I periodi vuoti all'inizio non dicono nulla (dati importati da poco): il grafico parte dal primo bucket con un dato.
        int first = 0;
        while (first < out.size() - 1 && out.get(first).main() == null && out.get(first).overlay() == null && out.get(first).extra() == null) {
            first++;
        }
        return out.subList(first, out.size());
    }

    /** La media mobile centrata di {@code radius} giorni per lato; dove il giorno non ha il dato resta un buco (non si inventa), con {@code radius} 0 il dato grezzo. */
    static Function<LocalDate, BigDecimal> smoothed(Function<LocalDate, BigDecimal> raw, int radius) {
        return radius <= 0 ? raw : d -> raw.apply(d) == null ? null : mean(d.minusDays(radius), d.plusDays(radius), raw);
    }

    private static BigDecimal mean(LocalDate from, LocalDate to, Function<LocalDate, BigDecimal> value) {
        BigDecimal sum = BigDecimal.ZERO;
        int n = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            BigDecimal v = value.apply(d);
            if (v != null) {
                sum = sum.add(v);
                n++;
            }
        }
        return n == 0 ? null : sum.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
    }

    /** «da 82,4 a 81,6 kg (−0,8)»: primo e ultimo valore noto del periodo; vuoto senza dati. */
    private String summary(BodyMetric metric, LocalDate from, LocalDate to, Function<LocalDate, BigDecimal> main, Locale locale) {
        BigDecimal first = null;
        BigDecimal last = null;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            BigDecimal v = main.apply(d);
            if (v != null) {
                first = first == null ? v : first;
                last = v;
            }
        }
        if (first == null) {
            return "";
        }
        return messages.get("body.summary", Numbers.grams(first, locale), Numbers.grams(last, locale), metric.unit(), delta(last.subtract(first), locale));
    }

    static String delta(BigDecimal diff, Locale locale) {
        NumberFormat f = NumberFormat.getNumberInstance(locale);
        f.setMaximumFractionDigits(1);
        BigDecimal rounded = diff.setScale(1, RoundingMode.HALF_UP);
        String abs = f.format(rounded.abs());
        return rounded.signum() > 0 ? "+" + abs : rounded.signum() < 0 ? "−" + abs : abs;
    }
}
