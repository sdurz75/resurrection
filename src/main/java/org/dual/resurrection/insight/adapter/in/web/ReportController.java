package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.health.domain.EnergyBalance;
import org.dual.resurrection.health.port.in.IHealth;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.WindowAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Il report di un periodo ({@code /reports}): una pagina da stampare (dal menu del browser, che la salva anche in PDF) e l'export CSV delle registrazioni
 * ({@code /reports/export.csv}). Il CSV segue la lingua: in italiano separatore {@code ;} e virgola decimale (come li apre Excel in italiano), in inglese
 * {@code ,} e punto; UTF-8 con BOM per gli accenti; una cella che comincia con {@code = + - @} (o tab, a capo) e' preceduta da un apostrofo, perche' un
 * foglio di calcolo non la esegua come formula (i nomi dei cibi possono venire dal web o dal modello).
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class ReportController {

    private final IIntakeAnalysis analysis;
    private final IGoals goals;
    private final IHealth health;
    private final Messages messages;
    private final IUserZone userZone;
    private final WatchCorrectionView watchView;

    public ReportController(IIntakeAnalysis analysis, IGoals goals, IHealth health, Messages messages, IUserZone userZone, WatchCorrectionView watchView) {
        this.watchView = watchView;
        this.analysis = analysis;
        this.goals = goals;
        this.health = health;
        this.messages = messages;
        this.userZone = userZone;
    }

    @GetMapping("/reports")
    public String report(@RequestParam(required = false) String from, @RequestParam(required = false) String to,
                         @RequestParam(required = false) String watch, Model model) {
        Locale locale = LocaleContextHolder.getLocale();
        WindowAnalysis result;
        String error = null;
        try {
            result = from == null || to == null || from.isBlank() || to.isBlank() ? analysis.lastDays(30)
                    : analysis.analyze(LocalDate.parse(from.strip()), LocalDate.parse(to.strip()));
        } catch (IntakeRejectedException | DateTimeParseException e) {
            error = messages.get("intake.error.window");
            result = analysis.lastDays(30);
        }
        var targets = goals.current();
        WatchCorrectionView.Resolved watchCorrection = watchView.resolve(watch, result.from(), result.to(), locale);
        EnergyBalance energy = EnergyBalance.of(result.days(), health.days(result.from(), result.to()), LocalDate.now(userZone.zone()), health.typical(),
                watchCorrection.correction());
        model.addAttribute("analysis", result);
        model.addAttribute("watch", watchCorrection.toggle());
        model.addAttribute("error", error);
        model.addAttribute("fromIso", result.from().toString());
        model.addAttribute("toIso", result.to().toString());
        model.addAttribute("rangeLabel", DashboardController.range(result, locale));
        Nutrients avg = result.average();
        model.addAttribute("summary", List.of(
                line(Metric.KCAL, avg, targets.kcal(), locale), line(Metric.PROTEIN, avg, targets.protein(), locale),
                line(Metric.CARBS, avg, targets.carbs(), locale), line(Metric.FAT, avg, targets.fat(), locale),
                line(Metric.SATFAT, avg, targets.satFatMax(), locale), line(Metric.FIBER, avg, targets.fiber(), locale)));
        model.addAttribute("energyLines", energy.hasData() ? List.of(
                new SummaryLine(messages.get(watchCorrection.toggle().corrected() ? "watch.metric.burnedCorrected" : "dashboard.metric.burned"), Numbers.kcal(energy.averageExpenditure(), locale) + " kcal",
                        messages.get("dashboard.tile.burnedHint", energy.expenditureDays())),
                new SummaryLine(messages.get("dashboard.metric.balance"), DashboardController.signed(energy.averageBalance(), locale) + " kcal",
                        messages.get("dashboard.tile.balanceHint", energy.balanceDays()))) : List.of());
        model.addAttribute("averageNote", avg == null ? messages.get("dashboard.tile.noData") : messages.get("dashboard.tile.average", result.averageDays()));
        model.addAttribute("split", result.split());
        DateTimeFormatter day = DateTimeFormatter.ofPattern("EEE d MMM", locale);
        model.addAttribute("rows", result.days().reversed().stream().map(d -> new DashboardController.DayRow(d.date(), d.date().format(day), d.entries() > 0,
                d.entries() > 0 ? Numbers.kcal(d.total().kcal(), locale) : "—", d.entries() > 0 ? Numbers.grams(d.total().protein(), locale) : "—",
                d.entries() > 0 ? Numbers.grams(d.total().carbs(), locale) : "—", d.entries() > 0 ? Numbers.grams(d.total().fat(), locale) : "—",
                d.entries() > 0 ? Numbers.grams(d.total().satFat(), locale) : "—", d.entries() > 0 ? Numbers.grams(d.total().fiber(), locale) : "—", Numbers.kcal(energy.expenditure().get(d.date()), locale),
                DashboardController.signed(energy.balance().get(d.date()), locale))).toList());
        model.addAttribute("hasHealth", energy.hasData());
        model.addAttribute("foods", result.topFoods().stream().map(f -> new DashboardController.FoodRow(f.name(), Numbers.kcal(f.kcal(), locale), f.times())).toList());
        return "app/report";
    }

    record SummaryLine(String label, String average, String goal) {
    }

    private SummaryLine line(Metric metric, Nutrients avg, BigDecimal goal, Locale locale) {
        String unit = metric == Metric.KCAL ? " kcal" : " g";
        return new SummaryLine(messages.get(metric.labelKey()), avg == null || metric.of(avg) == null ? "—" : Numbers.of(metric, metric.of(avg), locale) + unit,
                goal == null ? "—" : Numbers.of(metric, goal, locale) + unit + (avg == null || metric.of(avg) == null ? "" : " (" + Numbers.delta(metric.of(avg), goal) + ")"));
    }

    @GetMapping("/reports/export.csv")
    public ResponseEntity<byte[]> export(@RequestParam String from, @RequestParam String to) {
        List<Intake> entries;
        LocalDate start;
        LocalDate end;
        try {
            start = LocalDate.parse(from.strip());
            end = LocalDate.parse(to.strip());
            entries = analysis.entries(start, end);
        } catch (IntakeRejectedException | DateTimeParseException e) {
            return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN).body(messages.get("intake.error.window").getBytes(StandardCharsets.UTF_8));
        }
        String csv = csv(entries, LocaleContextHolder.getLocale());
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("resurrection-" + start + "-" + end + ".csv").build().toString())
                .body(("﻿" + csv).getBytes(StandardCharsets.UTF_8));
    }

    private String csv(List<Intake> entries, Locale locale) {
        boolean italian = "it".equals(locale.getLanguage());
        String sep = italian ? ";" : ",";
        StringBuilder out = new StringBuilder();
        out.append(String.join(sep, messages.get("report.csv.date"), messages.get("report.csv.time"), messages.get("report.csv.food"),
                messages.get("report.csv.meal"), messages.get("report.csv.quantity"), messages.get("report.csv.unit"), "kcal",
                messages.get("dashboard.metric.protein"), messages.get("dashboard.metric.carbs"), messages.get("dashboard.metric.fat"),
                messages.get("dashboard.metric.satfat"), messages.get("dashboard.metric.fiber"), messages.get("report.csv.source"))).append("\r\n");
        DateTimeFormatter time = DateTimeFormatter.ofPattern("HH:mm");
        ZoneId zone = userZone.zone();
        for (Intake e : entries) {
            Nutrients n = e.nutrients();
            out.append(String.join(sep, e.dateIn(zone).toString(), e.getEatenAt().atZone(zone).format(time), cell(e.getFoodName(), sep),
                    cell(e.getMealName() == null ? "" : e.getMealName(), sep), num(e.getQuantity(), italian), e.getUnit().symbol(), num(n.kcal(), italian),
                    num(n.protein(), italian), num(n.carbs(), italian), num(n.fat(), italian), num(n.satFat(), italian), n.fiber() == null ? "" : num(n.fiber(), italian), e.getSource().name())).append("\r\n");
        }
        return out.toString();
    }

    /** Un testo libero: tra virgolette se serve, e mai interpretabile come formula. */
    static String cell(String text, String sep) {
        String value = text;
        if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        if (value.contains(sep) || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            value = "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static String num(BigDecimal value, boolean italian) {
        String plain = value.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        return italian ? plain.replace('.', ',') : plain;
    }
}
