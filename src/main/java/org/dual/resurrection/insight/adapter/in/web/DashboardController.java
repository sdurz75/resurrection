package org.dual.resurrection.insight.adapter.in.web;

import org.dual.resurrection.intake.port.in.IUserZone;
import org.dual.resurrection.intake.port.in.IWeekStart;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.health.domain.EnergyBalance;
import org.dual.resurrection.health.port.in.IHealth;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.EnergySplit;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.WindowAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * L'andamento ({@code /trends}): una finestra di giorni (la settimana in corso, 7, 30, 90 o un periodo scelto), le medie per giorno registrato contro gli obiettivi, la serie di
 * giorni consecutivi, il grafico di UN nutriente per giorno (si sceglie coi chip), la tabella dei dati, la ripartizione dell'energia e i cibi che pesano di
 * piu'. Stessa URL, due risposte: con htmx e bersaglio {@code #dashboard} solo il pannello (i chip fanno push dell'URL, cosi' ricarica e «indietro» tengono
 * la scelta); i chip del nutriente tengono la finestra (settimana in corso o 7/30/90 giorni) come tale, non come date fisse. La settimana comincia dal primo
 * giorno scelto dalla persona ({@code IWeekStart}, da {@code /day-parts}).
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class DashboardController {

    /** La settimana in corso ({@link #WEEK}) e gli ultimi 7, 30, 90 giorni: il valore del parametro {@code days}. */
    static final String WEEK = "week";
    static final List<String> WINDOWS = List.of(WEEK, "7", "30", "90");
    private static final String DEFAULT_WINDOW = "7";
    static final List<String> GRAINS = List.of("day", "week", "month");
    private static final List<Metric> TREND_METRICS = List.of(Metric.KCAL, Metric.PROTEIN, Metric.SATFAT);

    private final IIntakeAnalysis analysis;
    private final IGoals goals;
    private final IHealth health;
    private final Messages messages;
    private final IUserZone userZone;
    private final IWeekStart weekStart;
    private final WatchCorrectionView watchView;

    public DashboardController(IIntakeAnalysis analysis, IGoals goals, IHealth health, Messages messages, IUserZone userZone, IWeekStart weekStart,
                               WatchCorrectionView watchView) {
        this.watchView = watchView;
        this.analysis = analysis;
        this.goals = goals;
        this.health = health;
        this.messages = messages;
        this.userZone = userZone;
        this.weekStart = weekStart;
    }

    record Tile(String label, String value, String hint, String tone) {
    }

    record SplitRow(String label, String pct, String width) {
    }

    record FoodRow(String name, String kcal, long times) {
    }

    record DayRow(LocalDate date, String label, boolean logged, String kcal, String protein, String carbs, String fat, String satFat, String fiber, String burned,
                  String balance) {
    }

    record Trend(String title, String latest, String previous, String delta, ChartSpec chart, String desc) {
    }

    record Period(LocalDate from, LocalDate to, String label) {
    }

    record Choice(String key, String label, boolean selected) {
    }

    @GetMapping("/trends")
    public String dashboard(@RequestParam(required = false) String days, @RequestParam(required = false) String from,
                            @RequestParam(required = false) String to, @RequestParam(required = false) String metric, @RequestParam(required = false) String grain,
                            @RequestParam(required = false) String watch, Model model,
                            @RequestHeader(value = "HX-Target", required = false) String htmxTarget) {
        Locale locale = LocaleContextHolder.getLocale();
        String error = null;
        String window = null;
        WindowAnalysis result;
        try {
            if (from != null && !from.isBlank() && to != null && !to.isBlank()) {
                result = analysis.analyze(LocalDate.parse(from.strip()), LocalDate.parse(to.strip()));
            } else {
                window = days != null && WINDOWS.contains(days.strip()) ? days.strip() : DEFAULT_WINDOW;
                result = window(window);
            }
        } catch (IntakeRejectedException | DateTimeParseException e) {
            error = messages.get("intake.error.window");
            window = DEFAULT_WINDOW;
            result = window(window);
        }
        GoalTargets targets = goals.current();
        WatchCorrectionView.Resolved watchCorrection = watchView.resolve(watch, result.from(), result.to(), locale);
        EnergyBalance energy = EnergyBalance.of(result.days(), health.days(result.from(), result.to()), LocalDate.now(userZone.zone()), health.typical(),
                watchCorrection.correction());
        Metric selected = Metric.parse(metric);
        if (selected.fromHealth() && !energy.hasData()) {
            selected = Metric.KCAL;
        }

        model.addAttribute("analysis", result);
        model.addAttribute("error", error);
        model.addAttribute("window", window);
        model.addAttribute("fromIso", result.from().toString());
        model.addAttribute("toIso", result.to().toString());
        model.addAttribute("rangeLabel", range(result, locale));
        model.addAttribute("metric", selected.key());
        model.addAttribute("windows", windows(window));
        model.addAttribute("metrics", metrics(selected, energy.hasData()));
        model.addAttribute("tiles", tiles(result, targets, analysis.currentStreak(), energy, watchCorrection.toggle().corrected(), locale));
        model.addAttribute("chart", chart(result, selected, targets, energy, locale));
        model.addAttribute("hasHealth", energy.hasData());
        model.addAttribute("watch", watchCorrection.toggle());
        model.addAttribute("chartTitle", messages.get("dashboard.chart.title", messages.get(selected.labelKey()), selected.unit()));
        model.addAttribute("chartDesc", chartDesc(result, selected, targets, energy, locale));
        model.addAttribute("rows", rows(result, energy, locale));
        model.addAttribute("split", split(result.split()));
        model.addAttribute("foods", result.topFoods().stream().map(f -> new FoodRow(f.name(), Numbers.kcal(f.kcal(), locale), f.times())).toList());
        model.addAttribute("hasGoals", !targets.isEmpty());
        String grainKey = grain != null && GRAINS.contains(grain) ? grain : "day";
        model.addAttribute("grain", grainKey);
        model.addAttribute("grains", grains(grainKey));
        model.addAttribute("trends", trends(grainKey, locale));
        // Il solo pannello quando lo chiedono i chip o il periodo (bersaglio #dashboard); il ripristino della cronologia di htmx (HX-History-Restore-Request,
        // senza bersaglio) e ogni altra richiesta hanno la pagina intera, altrimenti «indietro» mostrerebbe il pannello senza layout.
        return "dashboard".equals(htmxTarget) ? "fragments/app/dashboard :: panel" : "app/dashboard";
    }

    /** La settimana in corso, dal suo primo giorno a oggi, oppure gli ultimi N giorni. */
    private WindowAnalysis window(String window) {
        if (WEEK.equals(window)) {
            LocalDate today = LocalDate.now(userZone.zone());
            return analysis.analyze(IWeekStart.startOfWeek(today, weekStart.firstDay()), today);
        }
        return analysis.lastDays(Integer.parseInt(window));
    }

    private List<Choice> grains(String selected) {
        List<Choice> out = new ArrayList<>();
        for (String g : GRAINS) {
            out.add(new Choice(g, messages.get("dashboard.trend.grain." + g), g.equals(selected)));
        }
        return out;
    }

    /**
     * I periodi del grafico di progressione, dal piu' vecchio a quello in corso: 30 giorni, 12 settimane (da {@code firstDay}) o 12 mesi (dal primo del
     * mese).
     */
    static List<Period> periods(String grain, LocalDate today, DayOfWeek firstDay, Locale locale) {
        List<Period> out = new ArrayList<>();
        DateTimeFormatter dm = DateTimeFormatter.ofPattern("d/M", locale);
        switch (grain) {
            case "week" -> {
                LocalDate start = IWeekStart.startOfWeek(today, firstDay);
                for (int i = 11; i >= 0; i--) {
                    LocalDate from = start.minusWeeks(i);
                    out.add(new Period(from, from.plusDays(6).isAfter(today) ? today : from.plusDays(6), from.format(dm)));
                }
            }
            case "month" -> {
                LocalDate first = today.withDayOfMonth(1);
                DateTimeFormatter mon = DateTimeFormatter.ofPattern("MMM", locale);
                for (int i = 11; i >= 0; i--) {
                    LocalDate from = first.minusMonths(i);
                    LocalDate end = from.plusMonths(1).minusDays(1);
                    out.add(new Period(from, end.isAfter(today) ? today : end, from.format(mon)));
                }
            }
            default -> {
                for (int i = 29; i >= 0; i--) {
                    LocalDate d = today.minusDays(i);
                    out.add(new Period(d, d, d.format(dm)));
                }
            }
        }
        return out;
    }

    /** La media per giorno registrato di {@code metric} nel periodo, senza oggi (ancora in corso); {@code null} senza giorni registrati. */
    static BigDecimal periodValue(Metric metric, Period p, Map<LocalDate, DayTotals> days, LocalDate today) {
        BigDecimal sum = BigDecimal.ZERO;
        int n = 0;
        for (LocalDate d = p.from(); !d.isAfter(p.to()); d = d.plusDays(1)) {
            DayTotals t = days.get(d);
            if (t != null && t.entries() > 0 && !d.equals(today)) {
                BigDecimal v = metric.of(t.total());
                if (v != null) {
                    sum = sum.add(v);
                    n++;
                }
            }
        }
        return n == 0 ? null : sum.divide(BigDecimal.valueOf(n), 2, java.math.RoundingMode.HALF_UP);
    }

    /** Per ogni periodo la media dei valori dei periodi PRECEDENTI (quello stesso escluso); {@code null} finche' non ce n'e' nessuno. */
    static List<BigDecimal> previousAverages(List<BigDecimal> values) {
        List<BigDecimal> out = new ArrayList<>();
        BigDecimal sum = BigDecimal.ZERO;
        int n = 0;
        for (BigDecimal v : values) {
            out.add(n == 0 ? null : sum.divide(BigDecimal.valueOf(n), 2, java.math.RoundingMode.HALF_UP));
            if (v != null) {
                sum = sum.add(v);
                n++;
            }
        }
        return out;
    }

    private List<Trend> trends(String grain, Locale locale) {
        LocalDate today = LocalDate.now(userZone.zone());
        List<Period> periods = periods(grain, today, weekStart.firstDay(), locale);
        WindowAnalysis range = analysis.analyze(periods.get(0).from(), today);
        Map<LocalDate, DayTotals> days = new LinkedHashMap<>();
        range.days().forEach(d -> days.put(d.date(), d));
        List<Trend> out = new ArrayList<>();
        for (Metric m : TREND_METRICS) {
            List<BigDecimal> values = periods.stream().map(p -> periodValue(m, p, days, today)).toList();
            List<BigDecimal> averages = previousAverages(values);
            List<TrendChart.Point> points = new ArrayList<>();
            for (int i = 0; i < periods.size(); i++) {
                BigDecimal v = values.get(i);
                String label = periods.get(i).label() + ": " + (v == null ? messages.get("dashboard.chart.notLogged") : Numbers.of(m, v, locale) + " " + m.unit())
                        + (averages.get(i) == null ? "" : " · " + messages.get("dashboard.trend.previous", Numbers.of(m, averages.get(i), locale), m.unit()));
                points.add(new TrendChart.Point(periods.get(i).label(), v, averages.get(i), label));
            }
            BigDecimal latest = values.get(values.size() - 1);
            BigDecimal previous = averages.get(averages.size() - 1);
            String title = messages.get(m.labelKey()) + " (" + m.unit() + ")";
            String delta = latest != null && previous != null && previous.signum() > 0 ? Numbers.delta(latest, previous) : null;
            String desc = messages.get("dashboard.trend.desc", title, messages.get("dashboard.trend.grain." + grain),
                    latest == null ? "—" : Numbers.of(m, latest, locale), previous == null ? "—" : Numbers.of(m, previous, locale));
            out.add(new Trend(title, latest == null ? "—" : Numbers.of(m, latest, locale) + " " + m.unit(),
                    previous == null ? "—" : Numbers.of(m, previous, locale) + " " + m.unit(), delta, TrendChart.of(points, messages.get("dashboard.trend.latest"), messages.get("dashboard.trend.avg"), locale), desc));
        }
        return out;
    }

    private List<Choice> windows(String window) {
        List<Choice> out = new ArrayList<>();
        for (String w : WINDOWS) {
            String label = WEEK.equals(w) ? messages.get("dashboard.window.week") : messages.get("dashboard.window.days", Integer.parseInt(w));
            out.add(new Choice(w, label, w.equals(window)));
        }
        return out;
    }

    /** I chip dei nutrienti e, solo con dati di Salute nel periodo, consumate e bilancio. */
    private List<Choice> metrics(Metric selected, boolean withHealth) {
        List<Choice> out = new ArrayList<>();
        for (Metric m : Metric.values()) {
            if (!m.fromHealth() || withHealth) {
                out.add(new Choice(m.key(), messages.get(m.labelKey()), m == selected));
            }
        }
        return out;
    }

    private List<Tile> tiles(WindowAnalysis a, GoalTargets g, int streak, EnergyBalance energy, boolean corrected, Locale locale) {
        Nutrients avg = a.average();
        // «solo oggi» quando l'unico giorno registrato e' oggi, ancora in corso (allora la media e' oggi stesso)
        boolean onlyToday = a.todayPartial() && a.daysLogged() == 1 && a.days().get(a.days().size() - 1).entries() > 0;
        String averageHint = avg == null ? messages.get("dashboard.tile.noData")
                : onlyToday ? messages.get("dashboard.tile.todayOnly") : messages.get("dashboard.tile.average", a.averageDays());
        List<Tile> tiles = new ArrayList<>();
        tiles.add(tile("dashboard.metric.kcal", avg == null ? null : avg.kcal(), g.kcal(), null, Metric.KCAL, averageHint, locale, g));
        tiles.add(tile("dashboard.metric.protein", avg == null ? null : avg.protein(), g.protein(), null, Metric.PROTEIN, null, locale, g));
        tiles.add(tile("dashboard.metric.carbs", avg == null ? null : avg.carbs(), g.carbs(), g.carbsMax(), Metric.CARBS, null, locale, g));
        tiles.add(tile("dashboard.metric.fat", avg == null ? null : avg.fat(), g.fat(), null, Metric.FAT, null, locale, g));
        tiles.add(tile("dashboard.metric.satfat", avg == null ? null : avg.satFat(), g.satFatMax(), null, Metric.SATFAT, null, locale, g));
        tiles.add(tile("dashboard.metric.fiber", avg == null ? null : avg.fiber(), g.fiber(), null, Metric.FIBER, null, locale, g));
        tiles.add(new Tile(messages.get("dashboard.tile.logged"), messages.get("dashboard.tile.loggedValue", a.daysLogged(), a.days().size()),
                messages.get("dashboard.tile.streak", streak), "default"));
        if (energy.hasData()) {
            // Nessun tono: deficit e surplus sono un numero, non un giudizio.
            String excluded = energy.excludedDays() == 0 ? "" : " · " + messages.get("dashboard.tile.excluded", energy.excludedDays());
            tiles.add(new Tile(messages.get(corrected ? "watch.metric.burnedCorrected" : "dashboard.metric.burned"), Numbers.kcal(energy.averageExpenditure(), locale),
                    (energy.averageExpenditure() == null ? messages.get("dashboard.tile.noCountedDays")
                            : messages.get("dashboard.tile.burnedHint", energy.expenditureDays())) + excluded, "default"));
            tiles.add(new Tile(messages.get("dashboard.metric.balance"), signed(energy.averageBalance(), locale),
                    energy.averageBalance() == null ? messages.get("dashboard.tile.balanceNone")
                            : messages.get("dashboard.tile.balanceHint", energy.balanceDays()), "default"));
        }
        return tiles;
    }

    /**
     * Una media contro il suo obiettivo. Il colore NON e' mai l'unico segnale: l'indicazione scrive l'obiettivo e lo scarto. Kcal:
     * entro il 10% = in linea; carboidrati: obiettivo di riferimento, avviso solo oltre il tetto (75% delle kcal); proteine: almeno l'obiettivo; grassi e saturi: un tetto, oltre = avviso.
     */
    private Tile tile(String labelKey, BigDecimal value, BigDecimal goal, BigDecimal cap, Metric metric, String fallbackHint, Locale locale, GoalTargets targets) {
        String text = value == null ? "—" : Numbers.of(metric, value, locale) + (metric == Metric.KCAL ? "" : " g");
        if (value == null || goal == null) {
            return new Tile(messages.get(labelKey), text, fallbackHint, "default");
        }
        String tone;
        String hintKey;
        if (metric.isCap()) {
            boolean over = value.compareTo(goal) > 0;
            // grassi: avviso oltre il tetto; saturi: rosso oltre il tetto, giallo dal 90% al tetto, nero sotto
            tone = metric == Metric.SATFAT ? targets.satFatStanding(value).tone() : over ? "warning" : "success";
            hintKey = over ? "dashboard.tile.overCap" : "dashboard.tile.underCap";
        } else if (metric == Metric.PROTEIN) {
            boolean reached = value.compareTo(goal) >= 0;
            tone = reached ? "success" : "default";
            hintKey = "dashboard.tile.goal";
        } else if (metric == Metric.FIBER) {
            // le fibre non si sforano: giallo sotto il 90% dell'obiettivo, nero altrimenti
            tone = targets.fiberStanding(value).tone();
            hintKey = "dashboard.tile.goal";
        } else if (cap != null) {
            // carboidrati: l'obiettivo e' un riferimento, il segnale scatta solo oltre il tetto
            tone = value.compareTo(cap) > 0 ? "warning" : "success";
            hintKey = "dashboard.tile.goal";
        } else {
            BigDecimal ratio = value.divide(goal, 3, java.math.RoundingMode.HALF_UP);
            boolean inLine = ratio.compareTo(new BigDecimal("0.9")) >= 0 && ratio.compareTo(new BigDecimal("1.1")) <= 0;
            tone = inLine ? "success" : "warning";
            hintKey = "dashboard.tile.goal";
        }
        String hint = messages.get(hintKey, Numbers.of(metric, goal, locale), Numbers.delta(value, goal))
                + (cap == null ? "" : " · " + messages.get("dashboard.tile.capSuffix", Numbers.of(metric, cap, locale)));
        return new Tile(messages.get(labelKey), text, fallbackHint == null ? hint : fallbackHint + " · " + hint, tone);
    }

    /** Il valore di un giorno per la metrica scelta, o {@code null} se non disponibile (non registrato, senza dati di Salute, oggi per il bilancio). */
    private static BigDecimal value(Metric metric, DayTotals d, EnergyBalance energy) {
        return switch (metric) {
            case BURNED -> energy.expenditure().get(d.date());
            case BALANCE -> energy.balance().get(d.date());
            default -> d.entries() > 0 ? metric.of(d.total()) : null;
        };
    }

    private String shown(Metric metric, BigDecimal value, Locale locale) {
        return metric == Metric.BALANCE ? signed(value, locale) : Numbers.of(metric, value, locale);
    }

    private ChartSpec chart(WindowAnalysis a, Metric metric, GoalTargets g, EnergyBalance energy, Locale locale) {
        DateTimeFormatter day = DateTimeFormatter.ofPattern("EEE d MMM", locale);
        List<BarChart.Point> points = new ArrayList<>();
        for (DayTotals d : a.days()) {
            BigDecimal v = value(metric, d, energy);
            String missing = metric.fromHealth() ? "dashboard.chart.notAvailable" : "dashboard.chart.notLogged";
            String label = d.date().format(day) + ": " + (v != null ? shown(metric, v, locale) + " " + metric.unit() : messages.get(missing));
            points.add(new BarChart.Point(d.date(), v, label));
        }
        BigDecimal goal = metric.goal(g);
        String goalLabel = goal == null ? null
                : messages.get(metric.isCap() ? "dashboard.chart.cap" : "dashboard.chart.goal", Numbers.of(metric, goal, locale), metric.unit());
        BigDecimal avg = average(a, metric, energy);
        String avgLabel = avg == null ? null : messages.get("dashboard.chart.average", shown(metric, avg, locale), metric.unit());
        return BarChart.of(points, goal, goalLabel, avg, avgLabel, messages.get(metric.labelKey()), locale);
    }

    /** La media per giorno registrato di {@code metric} nella finestra; {@code null} senza dati. */
    private static BigDecimal average(WindowAnalysis a, Metric metric, EnergyBalance energy) {
        return switch (metric) {
            case BURNED -> energy.averageExpenditure();
            case BALANCE -> energy.averageBalance();
            default -> a.average() == null ? null : metric.of(a.average());
        };
    }

    private String chartDesc(WindowAnalysis a, Metric metric, GoalTargets g, EnergyBalance energy, Locale locale) {
        BigDecimal avg = average(a, metric, energy);
        String average = avg == null ? "—" : shown(metric, avg, locale);
        BigDecimal goal = metric.goal(g);
        return messages.get("dashboard.chart.desc", range(a, locale), a.daysLogged(), a.days().size(), average, metric.unit(),
                goal == null ? "—" : Numbers.of(metric, goal, locale));
    }

    private List<DayRow> rows(WindowAnalysis a, EnergyBalance energy, Locale locale) {
        DateTimeFormatter day = DateTimeFormatter.ofPattern("EEE d MMM", locale);
        List<DayRow> rows = new ArrayList<>();
        for (int i = a.days().size() - 1; i >= 0; i--) {
            DayTotals d = a.days().get(i);
            boolean logged = d.entries() > 0;
            Nutrients n = d.total();
            rows.add(new DayRow(d.date(), d.date().format(day), logged, logged ? Numbers.kcal(n.kcal(), locale) : "—",
                    logged ? Numbers.grams(n.protein(), locale) : "—", logged ? Numbers.grams(n.carbs(), locale) : "—",
                    logged ? Numbers.grams(n.fat(), locale) : "—", logged ? Numbers.grams(n.satFat(), locale) : "—", logged ? Numbers.grams(n.fiber(), locale) : "—",
                    Numbers.kcal(energy.expenditure().get(d.date()), locale), signed(energy.balance().get(d.date()), locale)));
        }
        return rows;
    }

    private List<SplitRow> split(EnergySplit split) {
        if (split.isEmpty()) {
            return List.of();
        }
        return List.of(row("dashboard.metric.protein", split.proteinPct()), row("dashboard.metric.carbs", split.carbsPct()),
                row("dashboard.metric.fat", split.fatPct()), row("dashboard.split.satfat", split.satFatPct()));
    }

    /** {@code width} e' una coordinata SVG (viewBox 0..100): sempre in {@code Locale.ROOT}. */
    private SplitRow row(String labelKey, BigDecimal pct) {
        return new SplitRow(messages.get(labelKey), pct.toPlainString() + "%", String.format(Locale.ROOT, "%.1f", pct.min(BigDecimal.valueOf(100)).doubleValue()));
    }

    /** Un bilancio col segno sempre scritto («+250», «−300»): il segno e' l'informazione. */
    static String signed(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        String abs = Numbers.kcal(value.abs(), locale);
        return value.signum() > 0 ? "+" + abs : value.signum() < 0 ? "−" + abs : abs;
    }

    static String range(WindowAnalysis a, Locale locale) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM yyyy", locale);
        return a.from().format(f) + " – " + a.to().format(f);
    }
}
