package org.dual.resurrection.health.adapter.in.web;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import com.trenolab.hexa.core.web.PaginationSupport;
import org.dual.resurrection.health.domain.DayQuality;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.domain.HealthImportException;
import org.dual.resurrection.health.domain.HealthWorkout;
import org.dual.resurrection.health.domain.ImportSummary;
import org.dual.resurrection.health.domain.TrainingLoad;
import org.dual.resurrection.health.port.in.IHealth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

/**
 * La salute ({@code /health}): l'import da Apple Health (Health Auto Export, JSON) e cio' che ne viene: energia consumata, passi, peso, sonno, allenamenti e
 * carico stimato; giorni e allenamenti stanno in due schede, ciascuna paginata (30 righe per pagina). Il file si legge in streaming e non si conserva; nessun valore finisce nei log o negli eventi.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class HealthController {

    private static final String LISTING_FRAGMENT = "fragments/app/health-listing :: listing";

    /** Giorni (con dati) per pagina. */
    static final int PAGE_SIZE = 30;
    static final String TAB_DAYS = "giorni";
    static final String TAB_WORKOUTS = "allenamenti";

    private final IHealth health;
    private final Messages messages;

    public HealthController(IHealth health, Messages messages) {
        this.health = health;
        this.messages = messages;
    }

    /** {@code status} e' il testo dello stato; {@code counts} se conta adesso; {@code manual} se c'e' una scelta esplicita da poter annullare. */
    record DayRow(LocalDate date, String label, String active, String basal, String total, String steps, String weight, String sleep, String status,
                  boolean counts, boolean manual, boolean hasEnergy) {
    }

    record WorkoutRow(String date, String name, String minutes, String kcal, String effort, String load) {
    }

    @GetMapping("/health")
    public String page(@RequestParam(required = false) String tab, @RequestParam(defaultValue = "1") int page, @RequestHeader(value = "HX-Request", required = false) String htmx,
                       Model model, HttpServletRequest request, HttpServletResponse response) {
        fill(model, null, null, tab, page);
        if (htmx == null) {
            return "app/health";
        }
        // schede e paginazione: l'indirizzo segue la scelta (una voce nella cronologia, come i filtri di dashboard e corpo)
        response.setHeader("HX-Push-Url", request.getContextPath() + listingPath(model));
        return LISTING_FRAGMENT;
    }

    @PostMapping("/health/import")
    public String importFile(@RequestParam(required = false) MultipartFile file, Model model) {
        String error = null;
        String result = null;
        if (file == null || file.isEmpty()) {
            error = messages.get("health.error.noFile");
        } else {
            try (InputStream in = file.getInputStream()) {
                ImportSummary s = health.importAutoExport(in);
                result = summary(s);
            } catch (HealthImportException e) {
                error = messages.get(e.messageKey());
            } catch (IOException e) {
                error = messages.get("health.error.malformed");
            }
        }
        fill(model, result, error, null, 1);
        return "app/health";
    }

    /** Includi, escludi o torna all'automatico per un giorno (il valore e' uno di tre: niente toggle). */
    @PostMapping("/health/days/{date}/exclusion")
    public String exclusion(@PathVariable String date, @RequestParam String value, @RequestParam(required = false) String tab, @RequestParam(defaultValue = "1") int page,
                            @RequestHeader(value = "HX-Request", required = false) String htmx, Model model) {
        Boolean excluded = switch (value) {
            case "include" -> Boolean.FALSE;
            case "exclude" -> Boolean.TRUE;
            default -> null;
        };
        try {
            health.setExclusion(LocalDate.parse(date), excluded);
        } catch (java.time.format.DateTimeParseException e) {
            // un giorno non valido non esiste: nulla da cambiare
        }
        if (htmx == null) {
            return "redirect:/health?tab=" + (TAB_WORKOUTS.equals(tab) ? TAB_WORKOUTS : TAB_DAYS) + (page > 1 ? "&page=" + page : "");
        }
        fill(model, null, null, tab, page);
        // con htmx si ridisegna solo l'elenco: la pagina non si ricarica e su mobile resta sulla riga toccata
        return LISTING_FRAGMENT;
    }

    /** L'indirizzo della scheda e della pagina mostrate (senza context path). */
    private static String listingPath(Model model) {
        int current = (Integer) model.getAttribute("currentPage");
        return "/health?tab=" + model.getAttribute("tab") + (current > 1 ? "&page=" + current : "");
    }

    private String summary(ImportSummary s) {
        if (s.days() == 0 && s.workouts() == 0) {
            return messages.get("health.import.empty");
        }
        DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM yyyy", LocaleContextHolder.getLocale());
        String text = messages.get("health.import.done", s.days(), s.workouts(), s.from().format(f), s.to().format(f));
        return s.skippedMetrics().isEmpty() ? text : text + " " + messages.get("health.import.skipped", String.join(", ", s.skippedMetrics()));
    }

    private void fill(Model model, String result, String error, String requestedTab, int requestedPage) {
        Locale locale = LocaleContextHolder.getLocale();
        LocalDate today = LocalDate.now();
        DateTimeFormatter day = DateTimeFormatter.ofPattern("EEE d MMM", locale);
        String tab = TAB_WORKOUTS.equals(requestedTab) ? TAB_WORKOUTS : TAB_DAYS;
        List<DayRow> rows = new ArrayList<>();
        List<WorkoutRow> workouts = new ArrayList<>();
        int total;
        int totalPages;
        int currentPage;
        if (TAB_DAYS.equals(tab)) {
            // i giorni con dati, dal piu' recente; la pagina e' una fetta di questo elenco
            List<HealthDay> all = new ArrayList<>(health.days(LocalDate.EPOCH, today));
            java.util.Collections.reverse(all);
            total = all.size();
            totalPages = pages(total);
            currentPage = clamp(requestedPage, totalPages);
            DayQuality.Typical typical = health.typical();
            for (HealthDay d : slice(all, currentPage)) {
                DayQuality.Status status = DayQuality.status(d, typical);
                rows.add(new DayRow(d.getLocalDate(), d.getLocalDate().format(day), kcal(d.getActiveKcal(), locale), kcal(d.getBasalKcal(), locale),
                        kcal(d.expenditureKcal(), locale), d.getSteps() == null ? "—" : NumberFormat.getIntegerInstance(locale).format(d.getSteps()),
                        one(d.getWeightKg(), locale), d.getSleepTotalH() == null ? "—" : hours(d.getSleepTotalH()),
                        messages.get("health.status." + status.name()), DayQuality.counts(d, typical), d.getExcluded() != null, d.expenditureKcal() != null));
            }
            model.addAttribute("typicalBasal", typical.basal() == null ? messages.get("health.quality.noReference", DayQuality.MIN_HISTORY)
                    : messages.get("health.quality.reference", kcal(typical.active(), locale), kcal(typical.basal(), locale)));
        } else {
            List<HealthWorkout> all = health.workouts(LocalDate.EPOCH, today);
            total = all.size();
            totalPages = pages(total);
            currentPage = clamp(requestedPage, totalPages);
            for (HealthWorkout w : slice(all, currentPage)) {
                workouts.add(new WorkoutRow(w.getLocalDate().format(day), w.getName(), w.getDurationMin().setScale(0, RoundingMode.HALF_UP).toPlainString(),
                        kcal(w.getActiveKcal(), locale), w.getEffort() == null ? "—" : w.getEffort().stripTrailingZeros().toPlainString()
                                + (w.isEffortByUser() ? "" : " *"), w.load() == null ? "—" : w.load().toPlainString()));
            }
        }
        TrainingLoad load = health.trainingLoad();
        model.addAttribute("tab", tab);
        model.addAttribute("basePath", "/health?tab=" + tab);
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("hasPrevious", currentPage > 1);
        model.addAttribute("hasNext", currentPage < totalPages);
        model.addAttribute("pageNumbers", PaginationSupport.window(currentPage, totalPages));
        model.addAttribute("totalElements", total);
        model.addAttribute("pageSize", PAGE_SIZE);
        model.addAttribute("rows", rows);
        model.addAttribute("workouts", workouts);
        model.addAttribute("loadText", loadText(load, locale));
        model.addAttribute("loadNote", load.withoutEffort() > 0 ? messages.get("health.load.withoutEffort", load.withoutEffort()) : null);
        model.addAttribute("result", result);
        model.addAttribute("error", error);
    }

    private static int pages(int total) {
        return Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private static int clamp(int page, int totalPages) {
        return Math.min(Math.max(1, page), totalPages);
    }

    private static <T> List<T> slice(List<T> all, int page) {
        return all.subList(Math.min((page - 1) * PAGE_SIZE, all.size()), Math.min(page * PAGE_SIZE, all.size()));
    }

    /** Il carico come TESTO (mai solo un colore): media giornaliera 7 contro 28 giorni e il loro rapporto, o «dati insufficienti». */
    private String loadText(TrainingLoad load, Locale locale) {
        if (!load.enoughHistory() || load.ratio() == null) {
            return messages.get("health.load.notEnough", one(load.acuteDaily(), locale));
        }
        String key = load.ratio().compareTo(new BigDecimal("1.3")) > 0 ? "health.load.high"
                : load.ratio().compareTo(new BigDecimal("0.8")) < 0 ? "health.load.low" : "health.load.steady";
        return messages.get(key, one(load.acuteDaily(), locale), one(load.chronicDaily(), locale), load.ratio().toPlainString());
    }

    private static String kcal(BigDecimal value, Locale locale) {
        return value == null ? "—" : NumberFormat.getIntegerInstance(locale).format(value.setScale(0, RoundingMode.HALF_UP));
    }

    private static String one(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        NumberFormat f = NumberFormat.getNumberInstance(locale);
        f.setMaximumFractionDigits(1);
        return f.format(value);
    }

    /** Ore come «7 h 12 min». */
    private static String hours(BigDecimal h) {
        int minutes = h.multiply(BigDecimal.valueOf(60)).setScale(0, RoundingMode.HALF_UP).intValue();
        return (minutes / 60) + " h " + String.format("%02d", minutes % 60) + " min";
    }
}
