package org.dual.resurrection.intake.adapter.in.web;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.intake.domain.DayParts;
import org.dual.resurrection.intake.port.in.IDayParts;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Le fasce orarie personali ({@code /day-parts}): per ogni parte del giorno dove inizia e a che ora si registra una parte scelta a mano. Gli orari sono nel
 * fuso del browser. «Ripristina» toglie le fasce personali e tornano quelle di configurazione ({@code app.day-parts.*}).
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class DayPartsController {

    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");

    private final IDayParts dayParts;
    private final Messages messages;
    private final IUserZone userZone;

    public DayPartsController(IDayParts dayParts, Messages messages, IUserZone userZone) {
        this.dayParts = dayParts;
        this.messages = messages;
        this.userZone = userZone;
    }

    @GetMapping("/day-parts")
    public String page(Model model) {
        fill(model, rows(dayParts.current()), null);
        return "app/day-parts";
    }

    @PostMapping("/day-parts")
    public String save(@RequestParam Map<String, String> form, Model model) {
        List<Row> rows = new ArrayList<>();
        for (String key : DayParts.KEYS) {
            rows.add(new Row(key, form.getOrDefault(key + "From", "").strip(), form.getOrDefault(key + "At", "").strip()));
        }
        try {
            List<DayParts.Part> parts = new ArrayList<>();
            for (Row row : rows) {
                parts.add(new DayParts.Part(row.key(), LocalTime.parse(row.from()), LocalTime.parse(row.at())));
            }
            dayParts.save(new DayParts(parts));
            return "redirect:/day-parts?saved";
        } catch (DateTimeParseException | IllegalArgumentException e) {
            // orari illeggibili o incoerenti (non crescenti, o un'ora di registrazione fuori dalla sua fascia): un messaggio, la persona corregge
            fill(model, rows, messages.get("dayParts.error.invalid"));
            return "app/day-parts";
        }
    }

    /** Il fuso scelto; vuoto = segue il browser. */
    @PostMapping("/day-parts/zone")
    public String saveZone(@RequestParam(defaultValue = "") String zone, Model model) {
        if (zone.isBlank()) {
            userZone.useBrowser();
            return "redirect:/day-parts?saved";
        }
        if (userZone.configure(zone.strip())) {
            return "redirect:/day-parts?saved";
        }
        fill(model, rows(dayParts.current()), messages.get("dayParts.zone.invalid"));
        return "app/day-parts";
    }

    @PostMapping("/day-parts/reset")
    public String reset() {
        dayParts.reset();
        return "redirect:/day-parts?saved";
    }

    private void fill(Model model, List<Row> rows, String error) {
        model.addAttribute("rows", rows);
        model.addAttribute("customized", dayParts.isCustomized());
        // il fuso: la scelta della persona (vuota = segue il browser), quello del browser e quello in uso; l'elenco sono i nomi di regione IANA
        model.addAttribute("zoneOptions", ZoneId.getAvailableZoneIds().stream().filter(id -> id.contains("/") || id.equals("UTC")).sorted().toList());
        model.addAttribute("configuredZone", userZone.configured().map(ZoneId::getId).orElse(""));
        model.addAttribute("browserZone", userZone.browser().map(ZoneId::getId).orElse(null));
        model.addAttribute("effectiveZone", userZone.zone().getId());
        model.addAttribute("error", error);
    }

    private static List<Row> rows(DayParts parts) {
        List<Row> rows = new ArrayList<>();
        for (DayParts.Part part : parts.parts()) {
            rows.add(new Row(part.key(), part.from().format(HOUR), part.at().format(HOUR)));
        }
        return rows;
    }

    /** Una parte del giorno nel modulo: la chiave (suffisso di {@code today.part.*}) e i due orari {@code HH:mm}. */
    record Row(String key, String from, String at) {
    }
}
