package org.dual.resurrection.insight.adapter.in.web;

import org.dual.resurrection.intake.port.in.IUserZone;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.health.domain.EnergyBalance;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.domain.HealthWorkout;
import org.dual.resurrection.health.domain.TrainingLoad;
import org.dual.resurrection.health.port.in.IHealth;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Il carico di allenamento ({@code /training-load}, terza scheda di Andamento): la stima di oggi come TESTO (mai solo un colore: media giornaliera degli
 * ultimi 7 giorni contro quella degli ultimi 28 e il loro rapporto) e due grafici, per tutti gli allenamenti o per un solo tipo (chip): il carico per
 * giorno (per settimana oltre i 90 giorni) e la media a 7 e 28 giorni. Su entrambi, SEMPRE, la linea tratteggiata del consumo calorico medio del periodo
 * (attivo + a riposo, giorni che contano: {@code EnergyBalance}), qualunque sia il tipo scelto. Prima del primo allenamento importato non c'e' dato (non zero);
 * dopo, un giorno senza allenamenti vale zero. Dati sanitari: nessun valore finisce nei log o negli eventi.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class TrainingLoadController {

    static final List<Integer> WINDOWS = List.of(30, 90, 182);
    private static final int WEEKLY_FROM = 91;
    private static final int ACUTE = 7;
    private static final int CHRONIC = 28;
    private static final BigDecimal HIGH = new BigDecimal("1.3");
    private static final BigDecimal LOW = new BigDecimal("0.8");

    private final IHealth health;
    private final Messages messages;
    private final IUserZone userZone;
    private final WatchCorrectionView watchView;

    public TrainingLoadController(IHealth health, Messages messages, IUserZone userZone, WatchCorrectionView watchView) {
        this.watchView = watchView;
        this.health = health;
        this.messages = messages;
        this.userZone = userZone;
    }

    record Choice(String key, String label, boolean selected) {
    }

    /** Un grafico con titolo, riepilogo e descrizione per chi non vede il disegno. */
    record Card(String title, String summary, ChartSpec chart, String desc) {
    }

    @GetMapping("/training-load")
    public String page(@RequestParam(required = false) Integer days, @RequestParam(required = false) String type,
                       @RequestParam(required = false) String watch, Model model,
                       @RequestHeader(value = "HX-Target", required = false) String htmxTarget) {
        Locale locale = LocaleContextHolder.getLocale();
        int window = days != null && WINDOWS.contains(days) ? days : 90;
        LocalDate today = LocalDate.now(userZone.zone());
        LocalDate from = today.minusDays(window - 1L);

        List<HealthWorkout> all = health.workouts(LocalDate.EPOCH, today);
        // i tipi del periodo, dal piu' frequente; un tipo sconosciuto (o vuoto) e' «tutti»
        Map<String, Integer> counts = new HashMap<>();
        all.stream().filter(w -> !w.dateIn(userZone.zone()).isBefore(from)).forEach(w -> counts.merge(w.getName(), 1, Integer::sum));
        List<String> names = counts.keySet().stream().sorted(Comparator.<String>comparingInt(counts::get).reversed().thenComparing(String.CASE_INSENSITIVE_ORDER)).toList();
        String selected = type != null && counts.containsKey(type) ? type : "";
        List<HealthWorkout> chosen = all.stream().filter(w -> selected.isEmpty() || w.getName().equals(selected)).toList();

        // il carico di ogni giorno (solo gli allenamenti con sforzo), nullo prima del primo allenamento importato (qualunque tipo: l'asse non si sposta col filtro)
        LocalDate first = all.isEmpty() ? null : all.get(all.size() - 1).dateIn(userZone.zone());
        Map<LocalDate, BigDecimal> perDay = new HashMap<>();
        chosen.forEach(w -> perDay.merge(w.dateIn(userZone.zone()), w.load() == null ? BigDecimal.ZERO : w.load(), BigDecimal::add));
        Function<LocalDate, BigDecimal> daily = d -> first == null || d.isBefore(first) ? null : perDay.getOrDefault(d, BigDecimal.ZERO);

        // il consumo medio del periodo: non dipende dal tipo scelto, resta sempre sul grafico
        List<HealthDay> healthDays = health.days(from, today);
        WatchCorrectionView.Resolved watchCorrection = watchView.resolve(watch, from, today, locale);
        EnergyBalance energy = EnergyBalance.of(List.of(), healthDays, today, health.typical(), watchCorrection.correction());
        BigDecimal burned = energy.averageExpenditure();
        int burnedDays = energy.expenditureDays();

        int bucket = window >= WEEKLY_FROM ? 7 : 1;
        List<LoadChart.Point> bars = new ArrayList<>();
        List<LoadChart.Point> rolling = new ArrayList<>();
        DateTimeFormatter dm = DateTimeFormatter.ofPattern("d/M", locale);
        List<LocalDate> ends = new ArrayList<>();
        for (LocalDate end = today; !end.isBefore(from); end = end.minusDays(bucket)) {
            ends.add(0, end);
        }
        for (LocalDate end : ends) {
            LocalDate start = end.minusDays(bucket - 1L).isBefore(from) ? from : end.minusDays(bucket - 1L);
            BigDecimal load = mean(start, end, daily);
            String when = start.equals(end) ? end.format(dm) : start.format(dm) + "–" + end.format(dm);
            bars.add(new LoadChart.Point(end.format(dm), load, null, when + ": " + (load == null ? messages.get("body.noValue") : Numbers.grams(load, locale))));
            BigDecimal acute = rolling(end, ACUTE, daily);
            BigDecimal chronic = rolling(end, CHRONIC, daily);
            rolling.add(new LoadChart.Point(end.format(dm), acute, chronic, end.format(dm) + ": " + messages.get("load.series.acute") + " "
                    + (acute == null ? messages.get("body.noValue") : Numbers.grams(acute, locale)) + " · " + messages.get("load.series.chronic") + " "
                    + (chronic == null ? messages.get("body.noValue") : Numbers.grams(chronic, locale))));
        }
        bars = trim(bars, LoadChart.Point::value);
        rolling = trim(rolling, LoadChart.Point::value);

        String burnedLabel = messages.get("load.series.burned");
        long inWindow = chosen.stream().filter(w -> !w.dateIn(userZone.zone()).isBefore(from)).count();
        BigDecimal total = chosen.stream().filter(w -> !w.dateIn(userZone.zone()).isBefore(from)).map(HealthWorkout::load).filter(l -> l != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String barsTitle = messages.get(bucket > 1 ? "load.chart.week.title" : "load.chart.day.title");
        String barsSummary = inWindow == 0 ? "" : messages.get("load.summary", inWindow, Numbers.kcal(total, locale));
        String rollingTitle = messages.get("load.chart.rolling.title");
        model.addAttribute("charts", List.of(
                new Card(barsTitle, barsSummary, LoadChart.bars(bars, barsTitle, burned, burnedLabel, locale), barsTitle + (barsSummary.isEmpty() ? "" : ": " + barsSummary)),
                new Card(rollingTitle, "", LoadChart.rolling(rolling, messages.get("load.series.acute"), messages.get("load.series.chronic"), burned, burnedLabel, locale), rollingTitle)));

        List<Choice> windows = new ArrayList<>();
        for (Integer w : WINDOWS) {
            windows.add(new Choice(String.valueOf(w), messages.get("dashboard.window.days", w), w == window));
        }
        List<Choice> types = new ArrayList<>();
        types.add(new Choice("", messages.get("load.type.all"), selected.isEmpty()));
        names.forEach(n -> types.add(new Choice(n, n, n.equals(selected))));

        TrainingLoad load = health.trainingLoad();
        model.addAttribute("window", window);
        model.addAttribute("watch", watchCorrection.toggle());
        model.addAttribute("hasBurned", burned != null);
        model.addAttribute("type", selected);
        model.addAttribute("windows", windows);
        model.addAttribute("types", types);
        model.addAttribute("weekly", bucket > 1);
        model.addAttribute("hasWorkouts", inWindow > 0);
        model.addAttribute("burnedSummary", burned == null ? null : messages.get("load.burned.summary", Numbers.kcal(burned, locale), burnedDays));
        model.addAttribute("withoutEffort", chosen.stream().filter(w -> !w.dateIn(userZone.zone()).isBefore(from) && w.load() == null).count());
        model.addAttribute("loadText", loadText(load, locale));
        model.addAttribute("loadNote", load.withoutEffort() > 0 ? messages.get("health.load.withoutEffort", load.withoutEffort()) : null);
        return "load".equals(htmxTarget) ? "fragments/app/training-load :: panel" : "app/training-load";
    }

    /** I punti dal primo con un valore: i buchi iniziali (dati importati da poco) non dicono nulla. */
    private static List<LoadChart.Point> trim(List<LoadChart.Point> points, Function<LoadChart.Point, BigDecimal> value) {
        int first = 0;
        while (first < points.size() - 1 && value.apply(points.get(first)) == null) {
            first++;
        }
        return points.subList(first, points.size());
    }

    /** La media giornaliera degli ultimi {@code n} giorni fino a {@code end}; nulla se la finestra comincia prima dei dati. */
    private static BigDecimal rolling(LocalDate end, int n, Function<LocalDate, BigDecimal> daily) {
        BigDecimal sum = BigDecimal.ZERO;
        for (LocalDate d = end.minusDays(n - 1L); !d.isAfter(end); d = d.plusDays(1)) {
            BigDecimal v = daily.apply(d);
            if (v == null) {
                return null;
            }
            sum = sum.add(v);
        }
        return sum.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
    }

    /** La media dei giorni che hanno il dato; nulla se nessuno. */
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

    private String loadText(TrainingLoad load, Locale locale) {
        if (!load.enoughHistory() || load.ratio() == null) {
            return messages.get("health.load.notEnough", Numbers.grams(load.acuteDaily(), locale));
        }
        String key = load.ratio().compareTo(HIGH) > 0 ? "health.load.high" : load.ratio().compareTo(LOW) < 0 ? "health.load.low" : "health.load.steady";
        return messages.get(key, Numbers.grams(load.acuteDaily(), locale), Numbers.grams(load.chronicDaily(), locale), load.ratio().toPlainString());
    }
}
