package org.dual.resurrection.assistant.adapter.in.ai;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import com.trenolab.hexa.ai.chat.domain.ChatAction;
import com.trenolab.hexa.ai.chat.domain.ChatPart;
import com.trenolab.hexa.ai.chat.domain.ChatTurnContext;
import com.trenolab.hexa.ai.chat.domain.ChatTurnResult;
import com.trenolab.hexa.ai.chat.domain.FileRef;
import com.trenolab.hexa.ai.chat.port.in.IChatAttachments;
import com.trenolab.hexa.ai.chat.port.in.IChatToolkit;
import com.trenolab.hexa.core.events.port.in.ISystemEvents;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.assistant.domain.PortionNeededException;
import org.dual.resurrection.assistant.domain.ProposalItem;
import org.dual.resurrection.assistant.domain.ProposalPortion;
import org.dual.resurrection.assistant.domain.ProposalKind;
import org.dual.resurrection.assistant.domain.ProposalLine;
import org.dual.resurrection.assistant.domain.ProposalRejectedException;
import org.dual.resurrection.assistant.domain.ProposalView;
import org.dual.resurrection.assistant.domain.VisionUnreadableException;
import org.dual.resurrection.assistant.port.in.IPhotoReader;
import org.dual.resurrection.assistant.port.in.IProposals;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodEventSource;
import org.dual.resurrection.food.domain.FoodPortion;
import org.dual.resurrection.food.domain.FoodRejectedException;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.health.domain.EnergyBalance;
import org.dual.resurrection.health.domain.CorrectionMode;
import org.dual.resurrection.health.domain.ExpenditureCorrection;
import org.dual.resurrection.health.domain.WatchCalibration;
import org.dual.resurrection.health.domain.WeightEnergyLink;
import org.dual.resurrection.health.port.in.IWatchCalibration;
import org.dual.resurrection.health.port.in.IHealth;
import org.dual.resurrection.health.port.in.IWeightEnergy;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.FoodShare;
import org.dual.resurrection.intake.domain.WindowAnalysis;
import org.dual.resurrection.intake.port.in.IDayParts;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.dual.resurrection.meal.domain.MealRejectedException;
import org.dual.resurrection.meal.domain.MealSummary;
import org.dual.resurrection.meal.port.in.IMeals;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Gli strumenti del tracker nella chat. Leggono e scrivono con le STESSE porte della pagina (una sola base dati). Principio: agevolare l'inserimento.
 * <ul>
 *   <li>registrare un cibo o un pasto GIA' in anagrafica con una quantita' detta dalla persona e' diretto (con «Annulla» sotto la risposta);</li>
 *   <li>tutto cio' che porta valori nuovi (web, etichetta, stima da foto) e' una PROPOSTA che la persona accetta con un bottone;</li>
 *   <li>l'aritmetica (porzioni, scala per quantita', totali, porzione -> 100 g) la fa il codice: il modello passa id, quantita' e i valori come letti.</li>
 * </ul>
 * Nei turni non richiesti e nelle rigenerazioni con indicazioni non si scrive e non si spende. I ritorni sono in inglese; le parti (schede, bottoni) nella lingua
 * della persona. Lo stato del turno sta nel {@code ToolContext} (il bean e' un singleton e lo streaming esegue i tool su un altro thread).
 */
@Component
@Order(20)
public class TrackerChatToolkit implements IChatToolkit {

    static final String PROPOSALS = "tracker.proposals";
    static final String LOGGED = "tracker.logged";
    static final String LOG_KEYS = "tracker.logKeys";
    static final String VISION_CALLS = "tracker.visionCalls";
    static final int MAX_VISION_CALLS = 3;

    private static final String NO_RETRY = " Do not retry; tell the user.";

    private final IFoods foods;
    private final IIntakeAnalysis analysis;
    private final IGoals goals;
    private final IHealth health;
    private final IMeals meals;
    private final IIntakeLog intake;
    private final IProposals proposals;
    private final IPhotoReader photos;
    private final ISystemEvents systemEvents;
    private final Messages messages;
    /** Pigro: IChatAttachments dipende da ChatService, che dipende dai toolkit; iniettarlo direttamente e' un ciclo di bean. */
    private final ObjectProvider<IChatAttachments> attachments;
    private final IDayParts dayParts;
    private final IUserZone userZone;
    private final IWatchCalibration calibration;
    private final IWeightEnergy weightEnergy;

    public TrackerChatToolkit(IFoods foods, IMeals meals, IIntakeLog intake, IIntakeAnalysis analysis, IGoals goals, IHealth health, IProposals proposals,
                              IPhotoReader photos, ISystemEvents systemEvents, Messages messages, ObjectProvider<IChatAttachments> attachments, IDayParts dayParts,
                              IUserZone userZone, IWatchCalibration calibration, IWeightEnergy weightEnergy) {
        this.calibration = calibration;
        this.weightEnergy = weightEnergy;
        this.health = health;
        this.foods = foods;
        this.analysis = analysis;
        this.goals = goals;
        this.meals = meals;
        this.intake = intake;
        this.proposals = proposals;
        this.photos = photos;
        this.systemEvents = systemEvents;
        this.messages = messages;
        this.attachments = attachments;
        this.dayParts = dayParts;
        this.userZone = userZone;
    }

    /** Una registrazione fatta in questo turno, per il bottone «Annulla». */
    record Logged(long intakeId, String name) {
    }

    @Override
    public String id() {
        return "tracker";
    }

    @Override
    public String promptSection() {
        return "deep-chat.section.tracker";
    }

    @Override
    public void beginTurn(Map<String, Object> toolContext) {
        toolContext.put(PROPOSALS, new CopyOnWriteArrayList<Long>());
        toolContext.put(LOGGED, new CopyOnWriteArrayList<Logged>());
        toolContext.put(LOG_KEYS, ConcurrentHashMap.newKeySet());
        toolContext.put(VISION_CALLS, new AtomicInteger());
    }

    /** Sotto la risposta: una scheda per ogni proposta con «Conferma»/«Scarta», e «Annulla» per ogni registrazione diretta. */
    @Override
    public void endTurn(Map<String, Object> toolContext, ChatTurnResult result) {
        if (toolContext.get(PROPOSALS) instanceof List<?> ids) {
            for (Object id : ids.stream().distinct().toList()) {
                proposals.find((Long) id).ifPresent(view -> {
                    result.part(TrackerProposalPartType.TYPE, card(view));
                    result.part(ChatPart.actions(List.of(
                            new ChatAction(messages.get("chat.proposal.accept"), "post", "/proposals/" + id + "/accept", null,
                                    messages.get("chat.proposal.accepted"), messages.get("chat.proposal.failed")),
                            new ChatAction(messages.get("chat.proposal.dismiss"), "post", "/proposals/" + id + "/dismiss", null,
                                    messages.get("chat.proposal.dismissed"), messages.get("chat.proposal.failed")))));
                });
            }
        }
        if (toolContext.get(LOGGED) instanceof List<?> logged && !logged.isEmpty()) {
            List<ChatAction> undo = new ArrayList<>();
            for (Object entry : logged) {
                Logged l = (Logged) entry;
                undo.add(new ChatAction(messages.get("chat.logged.undo", l.name()), "post", "/intake/" + l.intakeId() + "/delete",
                        messages.get("chat.logged.undoConfirm"), messages.get("chat.logged.undone"), messages.get("chat.proposal.failed")));
            }
            result.part(ChatPart.actions(undo));
        }
    }

    // ---------------------------------------------------------------- lettura

    @Tool(description = "Search the user's own food list by name (empty query = all, at most 30). Returns for each food its id, unit (g or ml), the values "
            + "per 100 g/ml and its named portions with ids. Always call this before logging a food, to get the id. Read-only and free.")
    public String findFoods(@ToolParam(description = "Part of the food name, e.g. 'yogurt'; empty for all", required = false) String query) {
        try {
            List<Food> found = foods.search(query == null ? "" : query, 30);
            if (found.isEmpty()) {
                return "No food in the user's list matches \"" + query + "\". You can propose a new food (proposeFood) with values from a label or the web.";
            }
            StringBuilder out = new StringBuilder();
            for (Food food : found) {
                out.append("- #").append(food.getId()).append(' ').append(food.getName()).append(" (").append(food.getUnit().symbol()).append("): per 100 ")
                        .append(food.getUnit().symbol()).append(' ').append(describe(food.per100()));
                List<FoodPortion> portions = foods.portions(food.getId());
                if (!portions.isEmpty()) {
                    out.append("; portions: ");
                    for (FoodPortion p : portions) {
                        out.append("[portion #").append(p.getId()).append(' ').append(p.getLabel()).append(" = ").append(plain(p.getAmount()))
                                .append(' ').append(food.getUnit().symbol()).append("] ");
                    }
                }
                out.append('\n');
            }
            return out.toString().strip();
        } catch (RuntimeException e) {
            return failure("findFoods", e);
        }
    }

    @Tool(description = "List the user's saved meals (shortcuts such as 'usual breakfast') with id, number of foods and calories. Read-only and free.")
    public String listMeals() {
        try {
            List<MealSummary> all = meals.list();
            if (all.isEmpty()) {
                return "The user has no saved meals.";
            }
            StringBuilder out = new StringBuilder();
            for (MealSummary m : all) {
                out.append("- meal #").append(m.meal().getId()).append(' ').append(m.meal().getName()).append(": ").append(m.items()).append(" foods, ")
                        .append(round(m.total().kcal())).append(" kcal\n");
            }
            return out.toString().strip();
        } catch (RuntimeException e) {
            return failure("listMeals", e);
        }
    }

    @Tool(description = "The totals (kcal, protein, carbs, fat, saturated fat) and the entries of a day (each with its entry id #n), plus the daily goals and what is left. Read-only and free.")
    public String daySummary(@ToolParam(description = "'today', 'yesterday' or YYYY-MM-DD; empty = today", required = false) String day) {
        try {
            LocalDate date = TurnMoment.readDay(day, intake.today());
            return summary(date) + "\n" + DayFacts.goalsAndRemaining(goals.current(), intake.totals(date));
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (RuntimeException e) {
            return failure("daySummary", e);
        }
    }

    @Tool(description = "Analyse a period of the user's diary: averages per logged day (today excluded while in progress), totals, logged days, "
            + "current streak, estimated energy split, the foods with most calories, the user's daily goals and, if imported from Apple Health, energy "
            + "burned and the calorie balance. Read-only and free. Use it for questions "
            + "like 'how am I doing this week'. Report the numbers as given; do not recompute them.")
    public String analyzePeriod(@ToolParam(description = "First day: 'today', 'yesterday' or YYYY-MM-DD; empty = 6 days before the last day", required = false)
                                String from,
                                @ToolParam(description = "Last day: 'today', 'yesterday' or YYYY-MM-DD; empty = today", required = false) String to) {
        try {
            LocalDate today = intake.today();
            LocalDate end = TurnMoment.readDay(to, today);
            LocalDate start = from == null || from.isBlank() ? end.minusDays(6) : TurnMoment.readDay(from, today);
            WindowAnalysis a = analysis.analyze(start, end);
            GoalTargets g = goals.current();
            StringBuilder out = new StringBuilder("Period " + a.from() + " to " + a.to() + ": " + a.daysLogged() + " of " + a.days().size()
                    + " days logged; current streak " + analysis.currentStreak() + " days.\n");
            if (a.average() == null) {
                out.append("No logged days to average in this period.");
                if (a.todayPartial()) {
                    // Oggi e' in corso e non entra nelle medie: il quadro di oggi lo da' daySummary, con obiettivi e quanto resta.
                    out.append(" Today is still in progress and is not averaged: use daySummary for today (it includes the goals and what is left).");
                }
                out.append('\n').append(g.isEmpty() ? "The user has no goals set (they can set them on the Goals page)." : "Daily goals: " + goalText(g));
                return out.toString();
            }
            out.append("Average per logged day (").append(a.averageDays()).append(" days").append(averageNote(a)).append("): ")
                    .append(describe(a.average())).append('\n');
            if (!a.split().isEmpty()) {
                out.append("Estimated energy split: protein ").append(a.split().proteinPct()).append("%, carbs ").append(a.split().carbsPct())
                        .append("%, fat ").append(a.split().fatPct()).append("% (saturated ").append(a.split().satFatPct()).append("%).\n");
            }
            // Dai dati di Salute solo energia consumata e bilancio, corretti come li vede la persona nelle pagine (IWatchCalibration#preferred); la
            // calibrazione stessa (fattore, tendenza del peso, giorni esclusi) la da' solo watchCalibration, quando la persona la chiede.
            ExpenditureCorrection correction = calibration.correction(a.from(), a.to(), calibration.preferred());
            EnergyBalance energy = EnergyBalance.of(a.days(), health.days(a.from(), a.to()), today, health.typical(), correction);
            if (energy.hasData()) {
                out.append(correction == ExpenditureCorrection.RAW ? "Energy burned (Apple Health, active + resting): "
                                : "Energy burned (Apple Health, active + resting, corrected for the watch's bias estimated from the weight trend): ").append(energy.averageExpenditure() == null ? "n/a"
                        : round(energy.averageExpenditure()) + " kcal per day over " + energy.expenditureDays() + " days").append(". Balance eaten - burned: ")
                        .append(energy.averageBalance() == null ? "n/a (no day with both)" : round(energy.averageBalance()) + " kcal per day over "
                                + energy.balanceDays() + " days with both (negative = deficit)").append(".\n");
            }
            out.append(g.isEmpty() ? "The user has no goals set (they can set them on the Goals page)." : "Daily goals: " + goalText(g)).append('\n');
            if (!a.topFoods().isEmpty()) {
                out.append("Foods with most calories:");
                for (FoodShare f : a.topFoods().subList(0, Math.min(5, a.topFoods().size()))) {
                    out.append("\n- ").append(f.name()).append(": ").append(round(f.kcal())).append(" kcal, ").append(f.times()).append(" times");
                }
            }
            return out.toString().strip();
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (IntakeRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("analyzePeriod", e);
        }
    }

    /** Se oggi e' nel periodo: o e' escluso dalla media (e' in corso) o ne e' l'unico giorno (media parziale): il modello lo deve dire giusto. */
    private static String averageNote(WindowAnalysis a) {
        if (!a.todayPartial()) {
            return "";
        }
        if (a.averageDays() < a.daysLogged()) {
            return ", today excluded because it is still in progress";
        }
        return a.days().get(a.days().size() - 1).entries() > 0 ? ", today only: partial, the day is still in progress" : "";
    }

    static String goalText(GoalTargets g) {
        List<String> parts = new ArrayList<>();
        if (g.kcal() != null) {
            parts.add(round(g.kcal()) + " kcal");
        }
        if (g.protein() != null) {
            parts.add("protein " + plain(g.protein()) + " g");
        }
        if (g.carbs() != null) {
            parts.add("carbs " + plain(g.carbs()) + " g");
        }
        if (g.fat() != null) {
            parts.add("fat at most " + plain(g.fat()) + " g");
        }
        if (g.fiber() != null) {
            parts.add("fibre " + plain(g.fiber()) + " g");
        }
        if (g.satFatMax() != null) {
            parts.add("saturated fat at most " + plain(g.satFatMax()) + " g");
        }
        return String.join(", ", parts) + ".";
    }

    // ---------------------------------------------------------------- scrittura diretta (cibi e pasti gia' noti)

    @Tool(description = "The correction of the burned energy measured by the user's Apple Watch, estimated from their weight trend, diary and watch data "
            + "(see the manual, section 'Correzione del watch'): the current factor (corrected burn = watch burn x factor) with its 95% band, the period "
            + "and the data it comes from (days used, weigh-ins, weight and waist trend per week) and the days left out and why; or why there is no "
            + "estimate. Read-only and free. Use it for questions about the watch correction; report the numbers as given, do not recompute them.")
    public String watchCalibration() {
        try {
            LocalDate today = intake.today();
            WatchCalibration.Calibration c = calibration.calibrate(today, today);
            StringBuilder out = new StringBuilder("The pages currently show the burned energy ")
                    .append(calibration.preferred() == CorrectionMode.CORRECTED ? "corrected (when an estimate exists)" : "as recorded by the watch (raw)")
                    .append("; the user changes this with the 'Consumo' choice on the pages.\n");
            WatchCalibration.Estimate e = c.latestEstimate().orElse(null);
            WatchCalibration.Window last = c.latest().orElse(null);
            if (e == null) {
                return out.append("No estimate: ").append(gapText(last == null ? null : last.gap()))
                        .append(" Without an estimate the burned energy is never corrected.").toString();
            }
            out.append(String.format(Locale.ROOT, "Factor %.2f (%+.0f%% against the watch), 95%% band %.2f to %.2f", e.factor(), (e.factor() - 1) * 100,
                    e.low(), e.high()));
            if (Math.abs(e.factor() - e.rawFactor()) >= 0.005) {
                out.append(String.format(Locale.ROOT, "; the raw estimate %.2f was pulled towards 1 because the data are uncertain", e.rawFactor()));
            }
            out.append(String.format(Locale.ROOT, ".%nEstimated on %s to %s: %d days used, %d weigh-ins (%d dropped as wrong readings); weight trend %+.2f kg "
                            + "per week; on the days used average intake %d kcal and watch burn %d kcal.%n", e.windowFrom(), e.end(), e.pairedDays(), e.weighIns(),
                    e.rejectedWeighIns(), e.weightKgPerWeek(), Math.round(e.meanIntake()), Math.round(e.meanWatch())));
            if (e.waistCmPerWeek() == null) {
                out.append("Waist: too few measurements to compare (optional).\n");
            } else {
                out.append(String.format(Locale.ROOT, "Waist trend %+.1f cm per week: ", e.waistCmPerWeek())).append(e.waistDisagrees()
                        ? "opposite to the weight, so part of the weight change is probably water or glycogen and the estimate is more cautious.\n"
                        : "consistent with the weight.\n");
            }
            if (last != null && last.gap() != null) {
                out.append("This estimate is not being updated: the latest period has none (").append(gapText(last.gap()))
                        .append("). It stays in use until there is a new one.\n");
            }
            Map<WatchCalibration.DayUse, Integer> left = new java.util.EnumMap<>(WatchCalibration.DayUse.class);
            for (LocalDate d = e.windowFrom(); !d.isAfter(e.end()); d = d.plusDays(1)) {
                WatchCalibration.DayUse use = c.uses().get(d);
                if (use != null && use != WatchCalibration.DayUse.USED && use != WatchCalibration.DayUse.TODAY) {
                    left.merge(use, 1, Integer::sum);
                }
            }
            if (!left.isEmpty()) {
                out.append("Days left out of that period:");
                left.forEach((use, n) -> out.append(' ').append(useText(use)).append(' ').append(n).append(';'));
                out.setLength(out.length() - 1);
                out.append(".\n");
            }
            return out.append("The factor corrects the combined error of watch and diary: a diary that always misses something lowers it too.").toString();
        } catch (RuntimeException e) {
            return failure("watchCalibration", e);
        }
    }

    /** Periodo predefinito di {@code weightVsCalories}: 12 settimane, il minimo per una correlazione settimanale con qualche coppia. */
    private static final int WEIGHT_LINK_DEFAULT_DAYS = 84;

    @Tool(description = "How the user's body weight follows the calories they eat over a period of weeks: the weight trend (kg per week, robust to water and "
            + "wrong weigh-ins), the average intake, what the trend says the energy balance really was against the diary minus the raw Apple Watch burn "
            + "(the gap is the combined error of diary and watch), and a weekly correlation between intake and weight change, with the weight change per "
            + "+100 kcal a day. Needs weeks of weigh-ins (Apple Health) and diary; otherwise it says what is missing. Read-only and free. Use it for "
            + "'does my weight follow what I eat', 'why am I not losing', 'is my deficit working'. Today is never included. Report the numbers as given, "
            + "do not recompute them; a correlation is never proof of cause, say so when it matters.")
    public String weightVsCalories(@ToolParam(description = "First day: 'today', 'yesterday' or YYYY-MM-DD; empty = 83 days before the last day (12 weeks)",
                                           required = false) String from,
                                   @ToolParam(description = "Last day: 'today', 'yesterday' or YYYY-MM-DD; empty = today (today itself is left out)",
                                           required = false) String to) {
        try {
            LocalDate today = intake.today();
            LocalDate end = TurnMoment.readDay(to, today);
            LocalDate start = from == null || from.isBlank() ? end.minusDays(WEIGHT_LINK_DEFAULT_DAYS - 1L) : TurnMoment.readDay(from, today);
            WeightEnergyLink.Result r = weightEnergy.link(start, end);
            if (r.trendGap() == WeightEnergyLink.Gap.NO_COMPLETE_DAYS) {
                return "No complete day in this period (today is still in progress and is never included).";
            }
            StringBuilder out = new StringBuilder("Period " + r.from() + " to " + r.to() + ": " + r.loggedDays() + " days logged in the diary"
                    + (r.meanIntake() == null ? " (too few for an average; at least " + WeightEnergyLink.MIN_LOGGED_DAYS + " needed)"
                    : ", average intake " + Math.round(r.meanIntake()) + " kcal per logged day") + ".\n");
            WeightEnergyLink.Trend t = r.trend();
            if (t == null) {
                out.append("Weight trend: not available, ").append(linkGapText(r.trendGap())).append('\n');
            } else {
                out.append(String.format(Locale.ROOT, "Weight trend: %+.2f kg per week (95%% band %+.2f to %+.2f) from %d weigh-ins over %d days (%d dropped as "
                                + "wrong readings).%n", t.kgPerWeek(), t.kgPerWeek() - 1.96 * t.standardError(), t.kgPerWeek() + 1.96 * t.standardError(),
                        t.weighIns(), t.spanDays(), t.rejected()));
            }
            WeightEnergyLink.Balance b = r.balance();
            if (b != null) {
                out.append(String.format(Locale.ROOT, "Energy balance, %d days with diary and watch: the trend implies %+d kcal per day (+/- %d), the diary minus "
                                + "the raw watch burn (average %d kcal) says %+d kcal per day; the gap of %+d kcal per day is the combined error of diary and "
                                + "watch (see watchCalibration for the correction).%n", b.days(), Math.round(b.impliedByWeight()),
                        Math.round(b.impliedUncertainty()), Math.round(b.meanBurn()), Math.round(b.recorded()), Math.round(b.gap())));
            } else if (t != null) {
                out.append("Energy balance: not compared, too few days with both the diary and the watch burn.\n");
            }
            WeightEnergyLink.Correlation c = r.correlation();
            if (c == null) {
                out.append("Weekly correlation: not available, ").append(linkGapText(r.correlationGap())).append('\n');
            } else {
                out.append(String.format(Locale.ROOT, "Weekly correlation between average intake and weight change: Spearman %+.2f over %d pairs of "
                        + "consecutive weeks (%s).", c.spearman(), c.pairs(), correlationText(c)));
                if (c.kgPerWeekPer100Kcal() != null) {
                    out.append(String.format(Locale.ROOT, " Weight change %+.2f kg per week for each +100 kcal a day of intake; if energy were the only thing "
                            + "moving the weight, about %+.2f.", c.kgPerWeekPer100Kcal(), 100 * 7 / r.kcalPerKg()));
                }
                out.append('\n');
            }
            return out.append("Caveats: over a few weeks water, glycogen and food missing from the diary move the weight as much as calories do. "
                    + "Days the user marked incomplete are left out.").toString();
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (IntakeRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("weightVsCalories", e);
        }
    }

    private static String linkGapText(WeightEnergyLink.Gap gap) {
        return switch (gap) {
            case NO_COMPLETE_DAYS -> "no complete day in the period.";
            case FEW_WEIGH_INS -> "too few good weigh-ins (at least " + WeightEnergyLink.MIN_WEIGH_INS + " are needed).";
            case SHORT_WEIGHT_SPAN -> "the weigh-ins cover less than " + WeightEnergyLink.MIN_SPAN_DAYS + " days.";
            case FEW_LOGGED_DAYS -> "too few days logged in the diary (at least " + WeightEnergyLink.MIN_LOGGED_DAYS + " are needed).";
            case FEW_WEEKS -> "fewer than " + WeightEnergyLink.MIN_PAIRS + " pairs of consecutive weeks have both enough diary days ("
                    + WeightEnergyLink.MIN_WEEK_LOGGED_DAYS + "+) and weigh-ins (" + WeightEnergyLink.MIN_WEEK_WEIGH_INS + "+); a longer period may help.";
        };
    }

    private static String correlationText(WeightEnergyLink.Correlation c) {
        double r = Math.abs(c.spearman());
        String strength = r < 0.3 ? "weak or none" : r < 0.6 ? "moderate" : "strong";
        return strength + (c.pairs() < 10 ? ", tentative: few weeks" : "");
    }

    private static String gapText(WatchCalibration.Gap gap) {
        if (gap == null) {
            return "it needs weeks of weigh-ins, diary and watch data together.";
        }
        return switch (gap) {
            case NO_WEIGHT_TREND -> "too few weigh-ins to see where the weight is going.";
            case FEW_WEIGH_INS -> "too few weigh-ins in the last weeks (two or three a week are needed).";
            case SHORT_WEIGHT_SPAN -> "the weigh-ins cover too few weeks.";
            case FEW_PAIRED_DAYS -> "too few days with a complete diary and the watch worn.";
            case IMPLAUSIBLE -> "the result is not plausible (a very incomplete diary or a scale jump?).";
        };
    }

    private static String useText(WatchCalibration.DayUse use) {
        return switch (use) {
            case USED -> "used";
            case TODAY -> "today";
            case NO_ENERGY -> "no watch burn";
            case WATCH_PARTIAL -> "watch barely worn";
            case WATCH_EXCLUDED -> "excluded by the user";
            case ENERGY_OUTLIER -> "unusual burn";
            case NO_INTAKE -> "empty diary";
            case INTAKE_LOW -> "diary looks incomplete";
            case INTAKE_FLAGGED -> "marked incomplete by the user";
        };
    }

    @Tool(description = "Log that the user ate a food that is ALREADY in their list (use findFoods first for the id). Give either the quantity in the food's unit "
            + "(g or ml) or a portion id with a count, e.g. portion #4 x 2; the app does the maths. Only when the user said what and how much they ate. "
            + "Do not call twice for the same thing.")
    public String logFood(@ToolParam(description = "The food id (#n from findFoods)") Long foodId,
                          @ToolParam(description = "Quantity in g or ml; omit when using a portion", required = false) Double quantity,
                          @ToolParam(description = "A portion id (portion #n from findFoods)", required = false) Long portionId,
                          @ToolParam(description = "How many portions; default 1", required = false) Double portionCount,
                          @ToolParam(description = "'today', 'yesterday' or YYYY-MM-DD; empty = today", required = false) String day,
                          @ToolParam(description = "When: now, morning, lunch, afternoon or evening (no exact time needed; today also a later part), or HH:mm; empty = now (or noon on another day)", required = false) String time,
                          ToolContext toolContext) {
        Map<String, Object> context = context(toolContext);
        if (restricted(context)) {
            return "Logging is not available in this turn. Do not retry; suggest the user logs it from the Today page.";
        }
        try {
            if (foodId == null) {
                return "A food id is required: call findFoods first.";
            }
            BigDecimal amount = amount(foodId, quantity, portionId, portionCount);
            Instant at = TurnMoment.resolve(day, time, intake.today(), userZone.zone(), Instant.now(), dayParts.current());
            if (!firstTime(context, "food:" + foodId + ":" + amount.toPlainString() + ":" + day + ":" + time)) {
                return "Already logged in this turn: do not log it again.";
            }
            Intake entry = intake.logFood(foodId, amount, at, IntakeSource.CHAT);
            remember(context, entry);
            return "Logged " + plain(entry.getQuantity()) + " " + entry.getUnit().symbol() + " of " + entry.getFoodName() + " on " + entry.dateIn(userZone.zone()) + ": "
                    + describe(entry.nutrients()) + ". The user can undo it with the button under your reply.\n" + summary(entry.dateIn(userZone.zone()));
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (IntakeRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("logFood", e);
        }
    }

    @Tool(description = "Log a saved meal (listMeals for the id): one entry per food of the meal, optionally scaled (0.5 = half). Only when the user said they ate it.")
    public String logMeal(@ToolParam(description = "The meal id (meal #n from listMeals)") Long mealId,
                          @ToolParam(description = "Scale, default 1", required = false) Double multiplier,
                          @ToolParam(description = "'today', 'yesterday' or YYYY-MM-DD; empty = today", required = false) String day,
                          @ToolParam(description = "When: now, morning, lunch, afternoon or evening (no exact time needed; today also a later part), or HH:mm; empty = now (or noon on another day)", required = false) String time,
                          ToolContext toolContext) {
        Map<String, Object> context = context(toolContext);
        if (restricted(context)) {
            return "Logging is not available in this turn. Do not retry; suggest the user logs it from the Today page.";
        }
        try {
            if (mealId == null) {
                return "A meal id is required: call listMeals first.";
            }
            BigDecimal scale = multiplier == null ? BigDecimal.ONE : BigDecimal.valueOf(multiplier);
            Instant at = TurnMoment.resolve(day, time, intake.today(), userZone.zone(), Instant.now(), dayParts.current());
            if (!firstTime(context, "meal:" + mealId + ":" + scale.toPlainString() + ":" + day + ":" + time)) {
                return "Already logged in this turn: do not log it again.";
            }
            List<Intake> entries = intake.logMeal(mealId, scale, at, IntakeSource.CHAT);
            entries.forEach(entry -> remember(context, entry));
            return "Logged meal \"" + entries.get(0).getMealName() + "\" (" + entries.size() + " entries). The user can undo each entry with the buttons under your reply.\n"
                    + summary(entries.get(0).dateIn(userZone.zone()));
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (IntakeRejectedException e) {
            return refused(e.messageKey());
        } catch (MealRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("logMeal", e);
        }
    }

    // ---------------------------------------------------------------- correzioni (scrittura diretta, ripetibile) e cose da ricordare (proposte da confermare)

    @Tool(description = "The foods and saved meals the user logged most recently (latest first) with the last quantity used. Use it for 'the usual', "
            + "'the same as yesterday' or when findFoods is ambiguous. Read-only and free.")
    public String recentFoods() {
        try {
            StringBuilder out = new StringBuilder();
            for (Intake entry : intake.recentFoodEntries(10)) {
                out.append("- ").append(entry.getFoodId() == null ? "" : "food #" + entry.getFoodId() + " ").append(entry.getFoodName()).append(": last ")
                        .append(plain(entry.getQuantity())).append(' ').append(entry.getUnit().symbol()).append(" on ").append(entry.dateIn(userZone.zone())).append('\n');
            }
            for (Long mealId : intake.recentMealIds(5)) {
                meals.find(mealId).ifPresent(m -> out.append("- meal #").append(m.getId()).append(' ').append(m.getName()).append('\n'));
            }
            return out.isEmpty() ? "Nothing has been logged yet." : out.toString().strip();
        } catch (RuntimeException e) {
            return failure("recentFoods", e);
        }
    }

    @Tool(description = "Delete a logged entry by its id (#n from daySummary). Only when the user asks to remove or undo something already logged. If the entry was "
            + "logged as part of a saved meal, the whole meal is removed. Deleting an entry that does not exist is harmless.")
    public String deleteEntry(@ToolParam(description = "The entry id (#n from daySummary)") Long entryId, ToolContext toolContext) {
        if (restricted(context(toolContext))) {
            return "Changing the diary is not available in this turn. Do not retry; suggest the user does it from the Today page.";
        }
        try {
            if (entryId == null) {
                return "An entry id is required: call daySummary first.";
            }
            Optional<Intake> entry = intake.find(entryId);
            if (entry.isEmpty()) {
                return "There is no entry #" + entryId + " (already deleted, or never existed). Do not retry.";
            }
            LocalDate date = entry.get().dateIn(userZone.zone());
            String name = entry.get().getMealName() == null ? entry.get().getFoodName() : "meal \"" + entry.get().getMealName() + "\"";
            intake.delete(entryId);
            return "Deleted " + name + ".\n" + summary(date);
        } catch (RuntimeException e) {
            return failure("deleteEntry", e);
        }
    }

    @Tool(description = "Correct the quantity of a logged entry (id #n from daySummary): give the new TOTAL quantity in the food's unit (g or ml), or a portion id "
            + "with a count. The app recalculates the values. Only when the user corrects what they said they ate.")
    public String changeEntryQuantity(@ToolParam(description = "The entry id (#n from daySummary)") Long entryId,
                                      @ToolParam(description = "The new quantity in g or ml; omit when using a portion", required = false) Double quantity,
                                      @ToolParam(description = "A portion id (portion #n from findFoods) of the entry's food", required = false) Long portionId,
                                      @ToolParam(description = "How many portions; default 1", required = false) Double portionCount,
                                      ToolContext toolContext) {
        if (restricted(context(toolContext))) {
            return "Changing the diary is not available in this turn. Do not retry; suggest the user does it from the Today page.";
        }
        try {
            if (entryId == null) {
                return "An entry id is required: call daySummary first.";
            }
            Intake entry = intake.find(entryId).orElse(null);
            if (entry == null) {
                return "There is no entry #" + entryId + ". Do not retry; call daySummary for the current ids.";
            }
            if (portionId != null && entry.getFoodId() == null) {
                return "This entry is not linked to a food of the list, so it has no portions: give the quantity in " + entry.getUnit().symbol() + ". Do not retry with a portion.";
            }
            BigDecimal amount = portionId != null ? amount(entry.getFoodId(), null, portionId, portionCount) : amount(0, quantity, null, null);
            Intake changed = intake.changeQuantity(entryId, amount);
            return "Entry #" + entryId + " is now " + plain(changed.getQuantity()) + " " + changed.getUnit().symbol() + " of " + changed.getFoodName() + ": "
                    + describe(changed.nutrients()) + ".\n" + summary(changed.dateIn(userZone.zone()));
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (IntakeRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("changeEntryQuantity", e);
        }
    }

    @Tool(description = "Propose a named portion for a food that is already in the user's list (findFoods for the id), e.g. '1 slice' = 30 g, so it can be logged "
            + "by portion from now on. Nothing is saved until the user presses Confirm under your reply. Only when the user states the size or agrees to one you "
            + "suggested; never guess. If the food already has a portion with that name, confirming updates its size.")
    public String proposePortion(@ToolParam(description = "The food id (#n from findFoods)") Long foodId,
                                 @ToolParam(description = "The portion's name, e.g. '1 slice'") String label,
                                 @ToolParam(description = "The portion's size in the food's unit (g or ml)") Double amount,
                                 ToolContext toolContext) {
        Map<String, Object> context = context(toolContext);
        try {
            if (foodId == null || label == null || label.isBlank() || amount == null) {
                return "A food id, a portion name and its size are required. Ask the user for what is missing.";
            }
            Food food = foods.find(foodId).orElse(null);
            if (food == null) {
                return "There is no food #" + foodId + " in the user's list: call findFoods first. Do not retry.";
            }
            BigDecimal size = dec(amount);
            if (foods.portions(foodId).stream().anyMatch(p -> p.getLabel().equalsIgnoreCase(label.strip()) && p.getAmount().compareTo(size) == 0)) {
                return "The food already has the portion \"" + label.strip() + "\" = " + plain(size) + " " + food.getUnit().symbol() + ". Nothing to propose.";
            }
            ProposalView view = proposals.propose(ProposalKind.PORTION, food.getName() + ": " + label.strip(), null, List.of(new ProposalLine(food.getName(), food.getId(),
                    food.getUnit(), null, food.per100(), food.getSource(), null, new ProposalPortion(label.strip(), size))));
            track(context, view);
            return "Proposed the portion \"" + label.strip() + "\" = " + plain(size) + " " + food.getUnit().symbol() + " for " + food.getName()
                    + ". It is NOT saved yet: the user must press Confirm under your reply.";
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (ProposalRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("proposePortion", e);
        }
    }

    @Tool(description = "Propose to save a usual meal (a shortcut such as 'usual breakfast') from entries the user already logged: pass a name and the entry ids "
            + "(#n from daySummary) of the foods that make the meal; their quantities become the meal's. Nothing is saved until the user presses Confirm under "
            + "your reply. Only when the user asks to save or remember a meal. Entries that are not linked to a food of the list (photo estimates) cannot be used.")
    public String proposeMeal(@ToolParam(description = "The meal name, e.g. 'usual breakfast'") String name,
                              @ToolParam(description = "The entry ids (#n from daySummary), at most 12") List<Long> entryIds,
                              ToolContext toolContext) {
        Map<String, Object> context = context(toolContext);
        try {
            if (name == null || name.isBlank() || entryIds == null || entryIds.isEmpty() || entryIds.size() > 12) {
                return "A meal name and 1 to 12 entry ids (from daySummary) are required. Ask the user for what is missing.";
            }
            if (meals.list().stream().anyMatch(m -> m.meal().getName().equalsIgnoreCase(name.strip()))) {
                return "A saved meal named \"" + name.strip() + "\" already exists. Do not retry; ask the user for another name.";
            }
            List<ProposalLine> lines = new ArrayList<>();
            for (Long id : entryIds.stream().filter(java.util.Objects::nonNull).distinct().toList()) {
                Intake entry = intake.find(id).orElse(null);
                Food food = entry == null || entry.getFoodId() == null ? null : foods.find(entry.getFoodId()).orElse(null);
                if (food == null) {
                    return "Entry #" + id + " does not exist or is not linked to a food of the user's list, so it cannot be part of a saved meal. Do not retry; tell the user.";
                }
                lines.add(new ProposalLine(food.getName(), food.getId(), food.getUnit(), entry.getQuantity(), food.per100(), food.getSource(), null));
            }
            ProposalView view = proposals.propose(ProposalKind.MEAL, name.strip(), null, lines);
            track(context, view);
            return "Proposed the meal \"" + view.proposal().getTitle() + "\" with " + lines.size() + " foods, " + describe(view.total())
                    + ". It is NOT saved yet: the user must press Confirm under your reply. Afterwards it can be logged with logMeal.";
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (ProposalRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("proposeMeal", e);
        }
    }

    // ---------------------------------------------------------------- proposte (valori nuovi: si confermano con un bottone)

    @Tool(description = "Propose a NEW food for the user's list with its values per 100 g (or 100 ml for liquids), e.g. found on the web (give the page as "
            + "sourceUrl) or typed by the user. Nothing is saved until the user presses Confirm under your reply. Without logQuantity the food only joins the list: do NOT log it when "
            + "the user just asks to add or create it. Pass logQuantity only when the user says they ATE it. Copy the values exactly as found; never compute them yourself. If the user says the food is to be logged "
            + "only by portion, never by weight, set portionOnly AND give portionLabel and portionAmount; if you do not know them, ask the user first.")
    public String proposeFood(@ToolParam(description = "Food name, e.g. 'Greek yogurt 2% (Brand)'") String name,
                              @ToolParam(description = "'g' for solids, 'ml' for liquids") String unit,
                              @ToolParam(description = "kcal per 100 g/ml") Double kcal,
                              @ToolParam(description = "protein g per 100 g/ml") Double protein,
                              @ToolParam(description = "carbohydrates g per 100 g/ml") Double carbs,
                              @ToolParam(description = "fat g per 100 g/ml") Double fat,
                              @ToolParam(description = "saturated fat g per 100 g/ml") Double saturatedFat,
                              @ToolParam(description = "dietary fibre g per 100 g/ml, only if the source gives it; never guess", required = false) Double fiber,
                              @ToolParam(description = "The web page the values come from", required = false) String sourceUrl,
                              @ToolParam(description = "Also log this quantity (g/ml) on confirmation, ONLY if the user said they ate it; omit when they just add the food", required = false) Double logQuantity,
                              @ToolParam(description = "'today', 'yesterday' or YYYY-MM-DD; empty = today", required = false) String day,
                              @ToolParam(description = "When: now, morning, lunch, afternoon or evening (no exact time needed; today also a later part), or HH:mm; empty = now", required = false) String time,
                              @ToolParam(description = "true = portion-only food: not offered among the by-weight choices; needs portionLabel and portionAmount", required = false) Boolean portionOnly,
                              @ToolParam(description = "The portion's name when portionOnly, e.g. '1 bar' or '1 slice'", required = false) String portionLabel,
                              @ToolParam(description = "The portion's size in g (or ml) when portionOnly", required = false) Double portionAmount,
                              ToolContext toolContext) {
        Map<String, Object> context = context(toolContext);
        try {
            if (kcal == null || protein == null || carbs == null || fat == null || saturatedFat == null) {
                return "All five values per 100 are required (kcal, protein, carbs, fat, saturatedFat). Ask the user or search for them.";
            }
            ProposalPortion portion = portion(portionOnly, portionLabel, portionAmount);
            if (portion != null && portion.amount() == null) {
                throw new PortionNeededException("A portion-only food needs the size of its portion in " + ("ml".equalsIgnoreCase(unit) ? "ml" : "g")
                        + ". Ask the user, then call again with portionAmount.");
            }
            Instant at = TurnMoment.resolve(day, time, intake.today(), userZone.zone(), Instant.now(), dayParts.current());
            String url = sourceUrl == null || sourceUrl.isBlank() || !sourceUrl.strip().matches("(?i)https?://\\S{1,480}") ? null : sourceUrl.strip();
            Nutrients per100 = new Nutrients(dec(kcal), dec(protein), dec(carbs), dec(fat), dec(saturatedFat), fiber == null ? null : dec(fiber));
            ProposalView view = proposals.propose(ProposalKind.FOOD, name, logAt(at, logQuantity),
                    List.of(new ProposalLine(name, null, "ml".equalsIgnoreCase(unit) ? FoodUnit.ML : FoodUnit.G, logQuantity == null ? null : dec(logQuantity),
                            per100, url != null ? FoodSource.WEB : FoodSource.AI, url, portion)));
            track(context, view);
            return "Proposed \"" + view.proposal().getTitle() + "\". It is NOT saved yet: the user must press Confirm under your reply.";
        } catch (PortionNeededException e) {
            return e.getMessage();
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (ProposalRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("proposeFood", e);
        }
    }

    /** La porzione di un cibo «solo porzione», o {@code null}; senza nome (o senza quantita' dove serve) va chiesta alla persona. */
    private static ProposalPortion portion(Boolean portionOnly, String label, Double amount) {
        if (!Boolean.TRUE.equals(portionOnly)) {
            return null;
        }
        if (label == null || label.isBlank()) {
            throw new PortionNeededException("A portion-only food needs the name of its portion (e.g. '1 bar'). Ask the user, then call again with portionLabel.");
        }
        return new ProposalPortion(label.strip(), amount == null ? null : dec(amount));
    }

    @Tool(description = "Read the nutrition label in a photo the user attached in this conversation (the latest by default) and propose it as a new food (confirmed by the user with a "
            + "button). Use it when the photo shows a nutrition facts table. The app reads and converts the values; you only pass the product name if the user "
            + "said it. Paid: call once per photo.")
    public String readNutritionLabel(@ToolParam(description = "Product name if the user said it", required = false) String productName,
                                     @ToolParam(description = "Also log this quantity (g/ml) on confirmation, ONLY if the user said they ate it; omit when they just add the food", required = false) Double logQuantity,
                                     @ToolParam(description = "true = portion-only food: not offered among the by-weight choices; needs portionLabel", required = false) Boolean portionOnly,
                                     @ToolParam(description = "The portion's name when portionOnly, e.g. '1 bar'; ask the user if unknown", required = false) String portionLabel,
                                     @ToolParam(description = "The portion's size in g/ml when portionOnly; omit to use the portion printed on the label", required = false) Double portionAmount,
                                     @ToolParam(description = "Which attached image, 1 = first; default the last", required = false) Integer imageNumber,
                                     @ToolParam(description = "'today', 'yesterday' or YYYY-MM-DD; empty = today", required = false) String day,
                                     @ToolParam(description = "When: now, morning, lunch, afternoon or evening (no exact time needed; today also a later part), or HH:mm; empty = now", required = false) String time,
                                     ToolContext toolContext) {
        Map<String, Object> context = context(toolContext);
        try {
            String denied = visionDenied(context);
            if (denied != null) {
                return denied;
            }
            ProposalPortion portion = portion(portionOnly, portionLabel, portionAmount);
            Optional<String> image = image(context, imageNumber);
            if (image.isEmpty()) {
                return "No image was attached in this conversation. Ask the user to attach the photo of the label to their message.";
            }
            Instant at = TurnMoment.resolve(day, time, intake.today(), userZone.zone(), Instant.now(), dayParts.current());
            ProposalView view = photos.readLabel(image.get(), productName, logQuantity == null ? null : dec(logQuantity), logAt(at, logQuantity), portion);
            track(context, view);
            ProposalItem item = view.items().get(0);
            return "Read the label of \"" + item.getName() + "\": per 100 " + item.getUnit().symbol() + " " + describe(item.per100())
                    + ". Proposed as a new food, NOT saved yet: the user must check the values and press Confirm under your reply.";
        } catch (PortionNeededException e) {
            return e.getMessage();
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (VisionUnreadableException e) {
            return e.getMessage() + " Ask the user for a sharper photo of the label or to type the values. Do not retry with the same photo.";
        } catch (ProposalRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("readNutritionLabel", e);
        }
    }

    @Tool(description = "Estimate the calories and macronutrients of a meal from a photo the user attached in this conversation (the latest by default) (a plate, a dish). The estimate "
            + "is proposed for logging and saved only when the user presses Confirm. Say clearly it is an estimate. Paid: call once per photo.")
    public String estimateMealFromPhoto(@ToolParam(description = "What the user said about the meal, e.g. 'pasta al pomodoro, porzione grande'", required = false)
                                        String description,
                                        @ToolParam(description = "Which attached image, 1 = first; default the last", required = false) Integer imageNumber,
                                        @ToolParam(description = "'today', 'yesterday' or YYYY-MM-DD; empty = today", required = false) String day,
                                        @ToolParam(description = "When: now, morning, lunch, afternoon or evening (no exact time needed; today also a later part), or HH:mm; empty = now", required = false) String time,
                                        ToolContext toolContext) {
        Map<String, Object> context = context(toolContext);
        try {
            String denied = visionDenied(context);
            if (denied != null) {
                return denied;
            }
            Optional<String> image = image(context, imageNumber);
            if (image.isEmpty()) {
                return "No image was attached in this conversation. Ask the user to attach the photo of the meal to their message.";
            }
            Instant at = TurnMoment.resolve(day, time, intake.today(), userZone.zone(), Instant.now(), dayParts.current());
            ProposalView view = photos.estimatePlate(image.get(), description, at);
            track(context, view);
            StringBuilder out = new StringBuilder("Estimated \"" + view.proposal().getTitle() + "\":\n");
            for (ProposalItem item : view.items()) {
                out.append("- ").append(item.getName()).append(" ~").append(plain(item.getQuantity())).append(' ').append(item.getUnit().symbol()).append(": ")
                        .append(describe(item.forQuantity())).append('\n');
            }
            out.append("Total ").append(describe(view.total())).append(". It is an ESTIMATE and is NOT logged yet: the user must press Confirm under your reply.");
            return out.toString();
        } catch (IllegalArgumentException e) {
            return e.getMessage() + NO_RETRY;
        } catch (VisionUnreadableException e) {
            return e.getMessage() + " Ask the user to describe the meal in words instead. Do not retry with the same photo.";
        } catch (ProposalRejectedException e) {
            return refused(e.messageKey());
        } catch (RuntimeException e) {
            return failure("estimateMealFromPhoto", e);
        }
    }

    // ---------------------------------------------------------------- supporto

    private BigDecimal amount(long foodId, Double quantity, Long portionId, Double portionCount) {
        if (portionId != null) {
            FoodPortion portion = foods.findPortion(portionId).filter(p -> p.getFoodId() == foodId)
                    .orElseThrow(() -> new IllegalArgumentException("Portion #" + portionId + " does not belong to food #" + foodId + "."));
            BigDecimal count = portionCount == null ? BigDecimal.ONE : BigDecimal.valueOf(portionCount);
            if (count.signum() <= 0) {
                throw new IllegalArgumentException("The portion count must be greater than zero.");
            }
            return portion.getAmount().multiply(count).setScale(2, RoundingMode.HALF_UP);
        }
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("Give a quantity greater than zero or a portion id.");
        }
        return dec(quantity);
    }

    private String summary(LocalDate date) {
        DayTotals totals = intake.totals(date);
        StringBuilder out = new StringBuilder("Day " + date + " total (" + totals.entries() + " entries): " + describe(totals.total()));
        for (Intake entry : intake.day(date)) {
            out.append("\n- #").append(entry.getId()).append(' ').append(entry.getFoodName()).append(' ').append(plain(entry.getQuantity())).append(' ').append(entry.getUnit().symbol())
                    .append(": ").append(round(entry.nutrients().kcal())).append(" kcal");
        }
        return out.toString();
    }

    /** Con una quantita' da registrare il momento conta; senza, la proposta crea solo un cibo e il momento non serve. */
    private static Instant logAt(Instant at, Double logQuantity) {
        return logQuantity == null ? null : (at == null ? Instant.now() : at);
    }

    private static boolean restricted(Map<String, Object> context) {
        return Boolean.TRUE.equals(context.get(ChatTurnContext.UNPROMPTED)) || Boolean.TRUE.equals(context.get(ChatTurnContext.REGENERATED_WITH_HINTS));
    }

    private static String visionDenied(Map<String, Object> context) {
        if (Boolean.TRUE.equals(context.get(ChatTurnContext.UNPROMPTED))) {
            return "Not available in unprompted turns, do not try again.";
        }
        if (context.get(VISION_CALLS) instanceof AtomicInteger calls && calls.incrementAndGet() > MAX_VISION_CALLS) {
            return "Photo reading limit reached for this message (" + MAX_VISION_CALLS + "). Do not retry; ask the user to send the next photo in a new message.";
        }
        return null;
    }

    /**
     * Il nome nello storage dell'immagine ({@code /images/<nome>}): quelle allegate al messaggio corrente e, se non ce ne sono, le ultime della conversazione
     * ({@link IChatAttachments}: la foto mandata in un turno precedente, per i chiarimenti). {@code imageNumber} conta dalla prima della lista; senza, l'ultima.
     * Vuoto se non ce n'e'.
     */
    Optional<String> image(Map<String, Object> context, Integer imageNumber) {
        List<?> files = context.get(ChatTurnContext.ATTACHMENTS) instanceof List<?> current ? current : List.of();
        if (files.isEmpty() && context.get(ChatTurnContext.CONVERSATION_ID) instanceof Long conversationId) {
            try {
                files = attachments.getObject().recent(conversationId, null, IChatAttachments.MAX);
            } catch (RuntimeException e) {
                // conversazione non visibile o senza permesso: per il tool e' come se non ci fossero immagini
                return Optional.empty();
            }
        }
        if (files.isEmpty()) {
            return Optional.empty();
        }
        int index = imageNumber == null ? files.size() - 1 : imageNumber - 1;
        if (index < 0 || index >= files.size() || !(files.get(index) instanceof FileRef ref) || ref.src() == null || !ref.src().startsWith("/images/")) {
            return Optional.empty();
        }
        String filename = ref.src().substring("/images/".length());
        return filename.isEmpty() || filename.contains("/") || filename.contains("..") ? Optional.empty() : Optional.of(filename);
    }

    @SuppressWarnings("unchecked")
    private static boolean firstTime(Map<String, Object> context, String key) {
        return !(context.get(LOG_KEYS) instanceof Set<?> keys) || ((Set<Object>) keys).add(key);
    }

    @SuppressWarnings("unchecked")
    private static void remember(Map<String, Object> context, Intake entry) {
        if (context.get(LOGGED) instanceof List<?> logged) {
            ((List<Object>) logged).add(new Logged(entry.getId(), entry.getFoodName()));
        }
    }

    @SuppressWarnings("unchecked")
    private static void track(Map<String, Object> context, ProposalView view) {
        if (context.get(PROPOSALS) instanceof List<?> ids) {
            ((List<Object>) ids).add(view.proposal().getId());
        }
    }

    private Map<String, Object> card(ProposalView view) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (ProposalItem item : view.items()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", item.getName());
            row.put("unit", item.getUnit().symbol());
            row.put("quantity", item.getQuantity() == null ? null : plain(item.getQuantity()));
            Nutrients shown = item.getQuantity() == null ? item.per100() : item.forQuantity();
            row.put("kcal", round(shown.kcal()));
            row.put("protein", plain(shown.protein()));
            row.put("carbs", plain(shown.carbs()));
            row.put("fat", plain(shown.fat()));
            row.put("satFat", plain(shown.satFat()));
            row.put("per100", item.getQuantity() == null);
            if (item.portion() != null) {
                row.put("portion", item.portion().label() + " = " + plain(item.portion().amount()) + " " + item.getUnit().symbol());
            }
            row.put("source", item.getSource().name());
            row.put("sourceUrl", item.getSourceUrl());
            items.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", view.proposal().getId());
        data.put("kind", view.proposal().getKind().name());
        data.put("title", view.proposal().getTitle());
        data.put("items", items);
        // ChatPart copia i dati con Map.copyOf: al primo livello nessun valore nullo (una chiave assente si legge come null nel fragment).
        if (view.total() != null) {
            data.put("totalKcal", round(view.total().kcal()));
        }
        return data;
    }

    private String refused(String messageKey) {
        return "Refused by the app: " + messages.get(messageKey) + NO_RETRY;
    }

    /** Un guasto vero: si registra (mai il contenuto della conversazione) e il modello lo dice senza riprovare. */
    private String failure(String operation, RuntimeException e) {
        systemEvents.record(FoodEventSource.TRACKER, "chat." + operation, e, null);
        return "The operation failed because of an internal error." + NO_RETRY;
    }

    private static Map<String, Object> context(ToolContext toolContext) {
        return toolContext == null || toolContext.getContext() == null ? Map.of() : toolContext.getContext();
    }

    static String describe(Nutrients n) {
        return round(n.kcal()) + " kcal, protein " + plain(n.protein()) + " g, carbs " + plain(n.carbs()) + " g, fat " + plain(n.fat()) + " g (saturated "
                + plain(n.satFat()) + " g)" + (n.fiber() == null ? "" : ", fibre " + plain(n.fiber()) + " g");
    }

    private static String round(BigDecimal value) {
        return value.setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    static String plain(BigDecimal value) {
        return value == null ? "" : value.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static BigDecimal dec(Double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
