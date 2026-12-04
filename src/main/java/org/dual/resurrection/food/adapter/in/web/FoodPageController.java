package org.dual.resurrection.food.adapter.in.web;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import com.trenolab.hexa.core.kernel.remote.RemoteServiceException;
import com.trenolab.hexa.core.storage.domain.StorageException;
import com.trenolab.hexa.core.storage.domain.UploadedFile;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodRejectedException;
import org.dual.resurrection.food.port.in.IFoods;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriUtils;

/**
 * I cibi con la loro foto: l'elenco a schede ({@code /foods}, con ricerca per nome e ordinamento) e la scheda di un cibo ({@code /foods/{id}}) dove si carica, sostituisce o toglie la foto e si modificano i valori per 100 (il salvataggio sta in {@code FoodRecalcController}, che
 * puo' proseguire col ricalcolo dei consumi). Nome, unita' e porzioni restano nelle schede CRUD ({@code /crud/food-list}, {@code /crud/food-portion-list}): un file non entra in un CRUD generico. Il file passa da {@code IFoods} (cioe' da
 * {@code IImageStorageService}) e si serve da {@code /images/**}.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class FoodPageController {

    private static final String RESULTS = "foods-results";

    private final IFoods foods;
    private final Messages messages;

    public FoodPageController(IFoods foods, Messages messages) {
        this.foods = foods;
        this.messages = messages;
    }

    @GetMapping("/foods")
    public String list(@RequestParam(name = "q", defaultValue = "") String q, @RequestParam(name = "sort", defaultValue = "name") String sort, Model model,
                       @RequestHeader(value = "HX-Target", required = false) String htmxTarget, HttpServletRequest request, HttpServletResponse response) {
        List<Food> found = new ArrayList<>(foods.search(q.strip(), 200));
        Comparator<Food> order = switch (sort) {
            case "kcalDesc" -> Comparator.comparing((Food f) -> f.per100().kcal()).reversed();
            case "kcalAsc" -> Comparator.comparing((Food f) -> f.per100().kcal());
            case "proteinDesc" -> Comparator.comparing((Food f) -> f.per100().protein()).reversed();
            case "name" -> Comparator.comparing(Food::getName, String.CASE_INSENSITIVE_ORDER);
            default -> null;
        };
        if (order != null) {
            found.sort(order);
        }
        Map<String, String> sorts = new LinkedHashMap<>();
        for (String key : List.of("name", "kcalDesc", "kcalAsc", "proteinDesc")) {
            sorts.put(key, messages.get("foods.sort." + key));
        }
        model.addAttribute("foods", found);
        model.addAttribute("q", q);
        model.addAttribute("sort", sort);
        model.addAttribute("sorts", sorts);
        if (RESULTS.equals(htmxTarget)) {
            // filtro mentre si scrive: solo i risultati, e l'indirizzo segue la ricerca (senza una voce in piu' nella cronologia)
            response.setHeader("HX-Replace-Url", request.getContextPath() + "/foods?q=" + UriUtils.encodeQueryParam(q, StandardCharsets.UTF_8) + "&sort=" + UriUtils.encodeQueryParam(sort, StandardCharsets.UTF_8));
            return "app/foods :: results";
        }
        return "app/foods";
    }

    @GetMapping("/foods/{id}")
    public String detail(@PathVariable long id, @RequestParam(required = false) String saved, Model model) {
        model.addAttribute("saved", saved != null);
        return fill(model, id, null) ? "app/food" : "redirect:/foods";
    }

    /** La dropzone manda i file col nome «images»: il cibo ha una sola foto, la prima non vuota. */
    @PostMapping("/foods/{id}/photo")
    public String upload(@PathVariable long id, @RequestParam(name = "images", required = false) List<MultipartFile> images, Model model) {
        MultipartFile file = images == null ? null : images.stream().filter(f -> f != null && !f.isEmpty()).findFirst().orElse(null);
        String error = null;
        try {
            foods.setPhoto(id, file == null ? null : new UploadedFile(file.getOriginalFilename(), file.getSize(), file::getInputStream));
        } catch (FoodRejectedException e) {
            error = messages.get(e.messageKey());
        } catch (StorageException e) {
            // Un rifiuto ATTESO (tipo o dimensione) e' solo un messaggio; un guasto vero (disco, WebDAV) risale al resolver del core.
            if (e.kind() != RemoteServiceException.Kind.REJECTED) {
                throw e;
            }
            error = e.getMessage();
        }
        if (error == null) {
            return "redirect:/foods/" + id;
        }
        return fill(model, id, error) ? "app/food" : "redirect:/foods";
    }

    @PostMapping("/foods/{id}/photo/delete")
    public String remove(@PathVariable long id) {
        try {
            foods.removePhoto(id);
        } catch (FoodRejectedException e) {
            return "redirect:/foods";
        }
        return "redirect:/foods/" + id;
    }

    private boolean fill(Model model, long id, String error) {
        Food food = foods.find(id).orElse(null);
        if (food == null) {
            return false;
        }
        model.addAttribute("food", food);
        model.addAttribute("error", error);
        return true;
    }
}
