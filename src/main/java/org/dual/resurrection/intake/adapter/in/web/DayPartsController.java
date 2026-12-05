package org.dual.resurrection.intake.adapter.in.web;

import java.time.ZoneId;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Il fuso orario personale ({@code /day-parts}): di norma quello del browser, oppure uno scelto dalla persona. Vuoto = segue il browser.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class DayPartsController {

    private final Messages messages;
    private final IUserZone userZone;

    public DayPartsController(Messages messages, IUserZone userZone) {
        this.messages = messages;
        this.userZone = userZone;
    }

    @GetMapping("/day-parts")
    public String page(Model model) {
        fill(model, null);
        return "app/day-parts";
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
        fill(model, messages.get("dayParts.zone.invalid"));
        return "app/day-parts";
    }

    private void fill(Model model, String error) {
        // la scelta della persona (vuota = segue il browser), quello del browser e quello in uso; l'elenco sono i nomi di regione IANA
        model.addAttribute("zoneOptions", ZoneId.getAvailableZoneIds().stream().filter(id -> id.contains("/") || id.equals("UTC")).sorted().toList());
        model.addAttribute("configuredZone", userZone.configured().map(ZoneId::getId).orElse(""));
        model.addAttribute("browserZone", userZone.browser().map(ZoneId::getId).orElse(null));
        model.addAttribute("effectiveZone", userZone.zone().getId());
        model.addAttribute("error", error);
    }
}
