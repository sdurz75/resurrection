package org.dual.resurrection.intake.adapter.in.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.events.port.in.ISystemEvents;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import com.trenolab.hexa.core.web.PaginationSupport;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodPortion;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.intake.domain.DayParts;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IDayParts;
import org.dual.resurrection.intake.port.in.IIntakeDayFlags;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.dual.resurrection.meal.domain.MealSummary;
import org.dual.resurrection.meal.port.in.IMeals;
import org.dual.resurrection.shared.adapter.in.web.Decimals;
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

/**
 * La pagina «Oggi» ({@code /}), in due schede scelte dal server con {@code ?tab=}: {@code registra} (di partenza: proposte, inserimento rapido di un
 * cibo, pasti-scorciatoia) e {@code riepilogo} (totali del giorno ed elenco dei consumi). Stessa URL, due risposte distinte da {@code HX-Request}: con
 * htmx i POST rispondono col solo fragment del giorno, senza un redirect alla pagina intera. Il fragment del giorno e' completo (riepilogo) o, con
 * {@code tab=registra}, una riga di sintesi che da' riscontro a chi sta registrando.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class TodayController {

    private static final String DAY_FRAGMENT = "fragments/app/today :: day";
    /** Il contenitore del fragment del giorno nella pagina: bersaglio (innerHTML) delle schede delle parti del giorno. */
    static final String DAY_SLOT = "today-day-slot";
    /** Registrazioni per pagina nell'elenco del giorno. */
    static final int PAGE_SIZE = 10;
    /** Le parti del giorno, in ordine: suffissi delle chiavi {@code today.part.*}. Gli orari sono configurabili ({@code app.day-parts.*}, {@code IDayParts}). */
    static final List<String> PARTS = DayParts.KEYS;
    /** Nel select del cibo, {@code p<id>} e' una porzione con nome; un numero solo e' il cibo a peso. */
    static final String PORTION_PREFIX = "p";
    /** Prefisso del valore di un pasto nella selezione unica di cibi e pasti. */
    static final String MEAL_PREFIX = "m";
    /** Il momento scelto per «adesso» (valore del campo {@code when}). */
    static final String WHEN_NOW = "now";
    /** La parte del giorno proposta per un giorno passato (prima si registrava sempre a mezzogiorno). */
    static final String PAST_DEFAULT_PART = "lunch";
    private static final int RECENT_MEALS = 4;
    private static final int RECENT_FOODS = 6;
    /** Cibi nella selezione (i primi per nome) e ultime quantita' ricordate. */
    private static final int FOOD_LIMIT = 200;
    static final String TAB_LOG = "registra";
    static final String TAB_SUMMARY = "riepilogo";

    private final IIntakeLog intake;
    private final IFoods foods;
    private final IMeals meals;
    private final ISystemEvents systemEvents;
    private final Messages messages;
    private final IGoals goals;
    private final IDayParts dayParts;
    private final IUserZone userZone;
    private final IIntakeDayFlags dayFlags;

    public TodayController(IIntakeLog intake, IFoods foods, IMeals meals, ISystemEvents systemEvents, Messages messages, IGoals goals, IDayParts dayParts,
                           IUserZone userZone, IIntakeDayFlags dayFlags) {
        this.dayFlags = dayFlags;
        this.intake = intake;
        this.foods = foods;
        this.meals = meals;
        this.systemEvents = systemEvents;
        this.messages = messages;
        this.goals = goals;
        this.dayParts = dayParts;
        this.userZone = userZone;
    }

    @GetMapping("/")
    public String page(@RequestParam(required = false) String date, @RequestParam(required = false) String tab,
                       @RequestParam(required = false) Integer page, @RequestParam(required = false) String part, Model model,
                       @RequestHeader(value = "HX-Target", required = false) String htmxTarget, HttpServletRequest request,
                       HttpServletResponse response) {
        String active = TAB_SUMMARY.equals(tab) ? TAB_SUMMARY : TAB_LOG;
        LocalDate day = parseDate(date);
        fillDay(model, day, null, active, page, part);
        if (DAY_SLOT.equals(htmxTarget)) {
            // schede delle parti del giorno e paginazione: solo il fragment del giorno, senza ricaricare la pagina (e senza spostarla su mobile);
            // l'indirizzo si aggiorna (senza una voce in piu' nella cronologia) cosi' un ricaricamento riapre la stessa parte e la stessa pagina
            String url = request.getContextPath() + dayPath(day, active, (String) model.getAttribute("part")) + (page == null ? "" : "&page=" + model.getAttribute("currentPage"));
            response.setHeader("HX-Replace-Url", url);
            return DAY_FRAGMENT;
        }
        // l'ultima quantita' di ogni cibo registrato da solo, dal piu' recente: la proposta scegliendolo e, i primi, le scorciatoie
        List<org.dual.resurrection.intake.domain.Intake> lastEntries = intake.recentFoodEntries(FOOD_LIMIT);
        Map<Long, String> lastQuantity = new java.util.HashMap<>();
        for (org.dual.resurrection.intake.domain.Intake entry : lastEntries) {
            lastQuantity.putIfAbsent(entry.getFoodId(), entry.getQuantity().stripTrailingZeros().toPlainString());
        }
        List<Food> allFoods = foods.search("", FOOD_LIMIT);
        Map<String, FoodChoice> choices = new LinkedHashMap<>();
        Map<Long, Food> byId = new java.util.HashMap<>();
        for (Food food : allFoods) {
            byId.put(food.getId(), food);
            if (food.isLogByWeight()) {
                String value = String.valueOf(food.getId());
                choices.put(value, new FoodChoice(value, food.getName() + " (" + food.getUnit().symbol() + ")", food.getUnit().symbol(),
                        lastQuantity.getOrDefault(food.getId(), "")));
            }
        }
        String portionsUnit = messages.get("today.add.unit.portions");
        for (FoodPortion portion : foods.allPortions()) {
            Food food = byId.get(portion.getFoodId());
            if (food != null) {
                String value = PORTION_PREFIX + portion.getId();
                choices.put(value, new FoodChoice(value, messages.get("today.add.portionOption", portion.getLabel(),
                        portion.getAmount().stripTrailingZeros().toPlainString() + " " + food.getUnit().symbol()), portionsUnit, "1"));
            }
        }
        // una sola selezione per cibi, porzioni e pasti: i pasti hanno il prefisso MEAL_PREFIX
        Map<String, String> mealOptions = new LinkedHashMap<>();
        String timesUnit = messages.get("today.add.unit.times");
        for (MealSummary summary : meals.list()) {
            mealOptions.put(String.valueOf(summary.meal().getId()), summary.meal().getName());
            String value = MEAL_PREFIX + summary.meal().getId();
            choices.put(value, new FoodChoice(value, messages.get("today.add.mealOption", summary.meal().getName()), timesUnit, "1"));
        }
        model.addAttribute("whenOptions", whenOptions(day.equals(intake.today())));
        model.addAttribute("whenDefault", day.equals(intake.today()) ? WHEN_NOW : PAST_DEFAULT_PART);
        // le scorciatoie a un tocco: solo i pasti usati piu' di recente (e che esistono ancora)
        Map<Long, String> recentMeals = new LinkedHashMap<>();
        for (Long id : intake.recentMealIds(RECENT_MEALS)) {
            String name = mealOptions.get(String.valueOf(id));
            if (name != null) {
                recentMeals.put(id, name);
            }
        }
        model.addAttribute("recentMeals", recentMeals);
        // le scorciatoie dei cibi: compilano il modulo con l'ultima quantita' usata (il cibo deve essere nella selezione)
        List<Map<String, String>> recentFoods = new java.util.ArrayList<>();
        for (org.dual.resurrection.intake.domain.Intake entry : lastEntries) {
            if (recentFoods.size() == RECENT_FOODS) {
                break;
            }
            if (choices.containsKey(String.valueOf(entry.getFoodId()))) {
                String quantity = entry.getQuantity().stripTrailingZeros().toPlainString();
                recentFoods.add(Map.of("id", String.valueOf(entry.getFoodId()), "quantity", quantity,
                        "label", entry.getFoodName() + " · " + quantity + " " + entry.getUnit().symbol()));
            }
        }
        model.addAttribute("recentFoods", recentFoods);
        // nella selezione prima cio' che si usa di piu' (i pasti e i cibi delle scorciatoie), poi il resto nell'ordine di sempre
        List<FoodChoice> ordered = new java.util.ArrayList<>();
        recentMeals.keySet().forEach(id -> ordered.add(choices.remove(MEAL_PREFIX + id)));
        recentFoods.forEach(f -> ordered.add(choices.remove(f.get("id"))));
        ordered.removeIf(java.util.Objects::isNull);
        ordered.addAll(choices.values());
        model.addAttribute("foodChoices", ordered);
        model.addAttribute("attention", systemEvents.unseen().latest());
        return "app/index";
    }

    /** Il solo fragment del giorno: lo ricarica la pagina Oggi quando altrove cambia qualcosa (evento {@code tracker-changed}). */
    @GetMapping("/today/day")
    public String day(@RequestParam(required = false) String date, @RequestParam(required = false) String tab,
                      @RequestParam(required = false) Integer page, @RequestParam(required = false) String part, Model model) {
        fillDay(model, parseDate(date), null, tab, page, part);
        return DAY_FRAGMENT;
    }

    @PostMapping("/intake")
    public String addFood(@RequestParam(defaultValue = "") String food, @RequestParam(defaultValue = "") String quantity,
                          @RequestParam(required = false) String date, @RequestParam(required = false) String tab,
                          @RequestParam(required = false) String when, Model model, @RequestHeader(value = "HX-Request", required = false) String htmx) {
        LocalDate day = parseDate(date);
        String error = null;
        try {
            if (food.isBlank()) {
                // nessuna scelta (la voce iniziale «Scegli...» e' disabilitata e non viene inviata): prima del controllo sulla quantita'
                throw new IntakeRejectedException("intake.error.foodNotFound");
            }
            if (food.strip().startsWith(MEAL_PREFIX)) {
                BigDecimal times = quantity.isBlank() ? BigDecimal.ONE : Decimals.parse(quantity);
                intake.logMeal(parseId(food.strip().substring(1)), times, eatenAt(day, when), IntakeSource.UI);
            } else if (food.strip().startsWith(PORTION_PREFIX)) {
                logPortion(parseId(food.strip().substring(1)), quantity, eatenAt(day, when));
            } else {
                intake.logFood(parseId(food), Decimals.parse(quantity), eatenAt(day, when), IntakeSource.UI);
            }
        } catch (IntakeRejectedException e) {
            error = messages.get(e.messageKey());
        }
        return respond(day, error, tab, null, null, model, htmx);
    }

    /** Una porzione con nome: la quantita' e' il numero di porzioni (vuoto = 1); i grammi li calcola il codice. */
    private void logPortion(long portionId, String count, Instant eatenAt) {
        FoodPortion portion = foods.findPortion(portionId).orElseThrow(() -> new IntakeRejectedException("intake.error.foodNotFound"));
        BigDecimal times = count == null || count.isBlank() ? BigDecimal.ONE : Decimals.parse(count);
        if (times == null || times.signum() <= 0 || times.compareTo(new BigDecimal("1000")) > 0) {
            throw new IntakeRejectedException("intake.error.quantity");
        }
        intake.logFood(portion.getFoodId(), portion.getAmount().multiply(times).setScale(2, RoundingMode.HALF_UP), eatenAt, IntakeSource.UI);
    }

    @PostMapping("/intake/meal")
    public String addMeal(@RequestParam long mealId, @RequestParam(defaultValue = "") String multiplier, @RequestParam(required = false) String date,
                          @RequestParam(required = false) String tab, @RequestParam(required = false) String when, Model model,
                          @RequestHeader(value = "HX-Request", required = false) String htmx) {
        LocalDate day = parseDate(date);
        String error = null;
        try {
            intake.logMeal(mealId, multiplier.isBlank() ? BigDecimal.ONE : Decimals.parse(multiplier), eatenAt(day, when), IntakeSource.UI);
        } catch (IntakeRejectedException e) {
            error = messages.get(e.messageKey());
        }
        return respond(day, error, tab, null, null, model, htmx);
    }

    @PostMapping("/intake/{id}/delete")
    public String delete(@PathVariable long id, @RequestParam(required = false) String date, @RequestParam(required = false) String tab,
                         @RequestParam(required = false) Integer page, @RequestParam(required = false) String part, Model model,
                         @RequestHeader(value = "HX-Request", required = false) String htmx) {
        intake.delete(id);
        return respond(parseDate(date), null, tab, page, part, model, htmx);
    }

    /**
     * Segna il giorno incompleto (pasti non registrati) o toglie il segno: il valore e' esplicito (l'interruttore manda {@code incomplete=true} solo se
     * acceso), quindi ripetere la richiesta non cambia nulla. Il giorno resta nel diario; lo ignora solo la calibrazione dell'orologio.
     */
    @PostMapping("/days/{date}/incomplete")
    public String incomplete(@PathVariable String date, @RequestParam(defaultValue = "false") boolean incomplete, @RequestParam(required = false) String tab,
                             @RequestParam(required = false) String part, Model model, @RequestHeader(value = "HX-Request", required = false) String htmx) {
        LocalDate day = parseDate(date);
        dayFlags.setIncomplete(day, incomplete);
        return respond(day, null, tab, null, part, model, htmx);
    }

    private String respond(LocalDate day, String error, String tab, Integer page, String part, Model model, String htmx) {
        if (htmx == null) {
            String active = TAB_SUMMARY.equals(tab) ? TAB_SUMMARY : TAB_LOG;
            return "redirect:/?tab=" + active + (day.equals(intake.today()) ? "" : "&date=" + day);
        }
        fillDay(model, day, error, tab, page, part);
        return DAY_FRAGMENT;
    }

    /** L'indirizzo della pagina Oggi su un giorno, una scheda e una parte del giorno (la data solo se non e' oggi), senza context path. */
    private String dayPath(LocalDate day, String tab, String part) {
        return "/?tab=" + tab + (day.equals(intake.today()) ? "" : "&date=" + day) + "&part=" + part;
    }

    private void fillDay(Model model, LocalDate day, String error, String tab, Integer requestedPage, String requestedPart) {
        ZoneId zone = userZone.zone();
        DayParts bands = dayParts.current();
        model.addAttribute("zone", zone);
        model.addAttribute("tab", TAB_LOG.equals(tab) ? TAB_LOG : TAB_SUMMARY);
        Locale locale = LocaleContextHolder.getLocale();
        LocalDate today = intake.today();
        model.addAttribute("date", day);
        model.addAttribute("dateIso", day.toString());
        model.addAttribute("dateLabel", day.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale)));
        model.addAttribute("isToday", day.equals(today));
        model.addAttribute("todayIso", today.toString());
        model.addAttribute("prevIso", day.minusDays(1).toString());
        model.addAttribute("nextIso", day.plusDays(1).toString());
        model.addAttribute("hasNext", day.isBefore(today));
        var totals = intake.totals(day);
        model.addAttribute("totals", totals);
        model.addAttribute("incomplete", dayFlags.isIncomplete(day));
        GoalTargets targets = goals.current();
        model.addAttribute("goalTargets", targets);
        model.addAttribute("fiberGoal", targets.fiber());
        model.addAttribute("satFatTone", targets.satFatStanding(totals.total().satFat()).tone());
        model.addAttribute("fiberTone", targets.fiberStanding(totals.total().fiber()).tone());
        List<org.dual.resurrection.intake.domain.Intake> whole = intake.day(day);
        // le schede laterali: una per parte del giorno, col numero di registrazioni; senza scelta si apre quella dell'ultima registrazione
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String key : PARTS) {
            counts.put(key, 0);
        }
        List<EntryGroup> groups = EntryGroup.of(whole);
        for (EntryGroup group : groups) {
            counts.merge(bands.partOf(group.first().getEatenAt(), zone), 1, Integer::sum);
        }
        String part = requestedPart != null && counts.containsKey(requestedPart) ? requestedPart
                : whole.isEmpty() ? PARTS.get(0) : bands.partOf(whole.get(whole.size() - 1).getEatenAt(), zone);
        model.addAttribute("part", part);
        model.addAttribute("partTabs", counts);
        List<EntryGroup> all = groups.stream().filter(g -> bands.partOf(g.first().getEatenAt(), zone).equals(part)).toList();
        int totalPages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        // senza pagina si apre l'ultima (le registrazioni sono in ordine di orario: l'ultima registrata e' la piu' utile e una nuova ci finisce)
        int currentPage = requestedPage == null ? totalPages : Math.min(Math.max(requestedPage, 1), totalPages);
        model.addAttribute("rows", all.subList((currentPage - 1) * PAGE_SIZE, Math.min(all.size(), currentPage * PAGE_SIZE)));
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("totalElements", all.size());
        model.addAttribute("pageSize", PAGE_SIZE);
        model.addAttribute("hasPrevious", currentPage > 1);
        model.addAttribute("hasNext", currentPage < totalPages);
        model.addAttribute("pageNumbers", PaginationSupport.window(currentPage, totalPages));
        // la paginazione sostituisce tutto il giorno (#today-day-slot), cosi' anche il suo aggiornamento automatico resta sulla pagina scelta
        model.addAttribute("entriesPath", dayPath(day, TAB_LOG.equals(tab) ? TAB_LOG : TAB_SUMMARY, part));
        Map<Long, String> photos = new java.util.HashMap<>();
        for (Food food : foods.search("", 200)) {
            if (food.getPhotoFilename() != null) {
                photos.put(food.getId(), food.getPhotoFilename());
            }
        }
        model.addAttribute("photos", photos);
        model.addAttribute("error", error);
    }

    /** Le scelte del momento: oggi «adesso» e le parti del giorno, esclusa quella in corso (che e' gia' «adesso»); un giorno passato, tutte le parti. */
    private Map<String, String> whenOptions(boolean today) {
        String current = today ? dayParts.current().partOf(Instant.now(), userZone.zone()) : null;
        Map<String, String> options = new LinkedHashMap<>();
        if (today) {
            options.put(WHEN_NOW, messages.get("today.when.now"));
        }
        for (String key : PARTS) {
            if (!key.equals(current)) {
                options.put(key, messages.get("today.part." + key));
            }
        }
        return options;
    }

    /**
     * Quando si e' mangiato: oggi, {@code when} = una parte del giorno (anche futura, alla sua ora di registrazione, {@code DayParts#at}) o adesso
     * (assente/sconosciuto, nullo); un giorno passato, l'inizio della fascia della parte scelta ({@code DayParts#start}) o, senza una parte, mezzogiorno.
     */
    private Instant eatenAt(LocalDate day, String when) {
        DayParts parts = dayParts.current();
        Optional<LocalTime> time = when == null ? Optional.empty() : day.equals(intake.today()) ? parts.at(when.strip()) : parts.start(when.strip());
        return time.map(t -> day.atTime(t).atZone(userZone.zone()).toInstant()).orElseGet(() -> atNoonIfPast(day));
    }

    /** Un giorno passato si registra a mezzogiorno di quel giorno; oggi, adesso (nullo = adesso). */
    private Instant atNoonIfPast(LocalDate day) {
        return day.equals(intake.today()) ? null : day.atTime(12, 0).atZone(userZone.zone()).toInstant();
    }

    private LocalDate parseDate(String date) {
        LocalDate today = intake.today();
        if (date == null || date.isBlank()) {
            return today;
        }
        try {
            LocalDate parsed = LocalDate.parse(date);
            return parsed.isAfter(today) ? today : parsed;
        } catch (DateTimeParseException e) {
            return today;
        }
    }

    private static long parseId(String id) {
        try {
            return Long.parseLong(id.strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
