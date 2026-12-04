package org.dual.resurrection.assistant.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.assistant.domain.Proposal;
import org.dual.resurrection.assistant.domain.ProposalConflictException;
import org.dual.resurrection.assistant.domain.ProposalItem;
import org.dual.resurrection.assistant.domain.ProposalKind;
import org.dual.resurrection.assistant.domain.ProposalLine;
import org.dual.resurrection.assistant.domain.ProposalNotFoundException;
import org.dual.resurrection.assistant.domain.ProposalPortion;
import org.dual.resurrection.assistant.domain.ProposalRejectedException;
import org.dual.resurrection.assistant.domain.ProposalStatus;
import org.dual.resurrection.assistant.domain.ProposalView;
import org.dual.resurrection.assistant.port.in.IProposals;
import org.dual.resurrection.assistant.port.out.IProposalStore;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodRejectedException;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.meal.port.in.IMeals;
import org.dual.resurrection.meal.domain.MealRejectedException;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.food.domain.FoodPortion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProposalService implements IProposals {

    private static final int MAX_LINES = 12;
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("5000");

    private final IProposalStore store;
    private final IFoods foods;
    private final IIntakeLog intake;
    private final IMeals meals;
    private final IDataScope scope;

    public ProposalService(IProposalStore store, IFoods foods, IIntakeLog intake, IMeals meals, IDataScope scope) {
        this.store = store;
        this.foods = foods;
        this.intake = intake;
        this.meals = meals;
        this.scope = scope;
    }

    @Override
    @Transactional
    public ProposalView propose(ProposalKind kind, String title, Instant eatenAt, List<ProposalLine> lines) {
        String trimmed = title == null ? "" : title.strip();
        if (kind == null || trimmed.isEmpty() || lines == null || lines.isEmpty() || lines.size() > MAX_LINES) {
            throw new ProposalRejectedException("proposal.error.invalid");
        }
        for (ProposalLine line : lines) {
            check(kind, line);
        }
        // Il momento si fissa ADESSO se la proposta registra qualcosa: confermata piu' tardi, finisce comunque nel giorno e nell'ora in cui e' nata.
        boolean logs = kind == ProposalKind.INTAKE || (kind == ProposalKind.FOOD && lines.stream().anyMatch(line -> line.quantity() != null));
        Instant at = eatenAt == null && logs ? Instant.now() : eatenAt;
        Proposal proposal = store.save(new Proposal(scope.ownerKey(), kind, cut(trimmed, 160), at));
        List<ProposalItem> items = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            ProposalLine line = lines.get(i);
            items.add(store.saveItem(new ProposalItem(proposal.getId(), i, new ProposalLine(cut(line.name().strip(), 160), line.foodId(), line.unit(),
                    line.quantity(), line.per100(), line.source(), line.sourceUrl(), cut(line.portion())))));
        }
        return view(proposal, items);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProposalView> pending() {
        return store.findPending().stream().map(p -> view(p, store.items(p.getId()))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProposalView> find(long id) {
        return store.findById(id).map(p -> view(p, store.items(p.getId())));
    }

    @Override
    @Transactional
    public void accept(long id) {
        Proposal proposal = store.findById(id).orElseThrow(ProposalNotFoundException::new);
        if (proposal.getStatus() != ProposalStatus.PENDING || !store.decide(id, ProposalStatus.ACCEPTED)) {
            alreadyDecided(id, ProposalStatus.ACCEPTED);
            return;
        }
        try {
            List<ProposalItem> items = store.items(id);
            if (proposal.getKind() == ProposalKind.MEAL) {
                applyMeal(proposal, items);
            } else {
                for (ProposalItem item : items) {
                    apply(proposal, item);
                }
            }
        } catch (MealRejectedException e) {
            throw new ProposalRejectedException(e.messageKey());
        } catch (FoodRejectedException e) {
            // La transazione si annulla: anche il passaggio ad ACCEPTED, la proposta resta da decidere.
            throw new ProposalRejectedException(e.messageKey());
        } catch (IntakeRejectedException e) {
            throw new ProposalRejectedException(e.messageKey());
        }
    }

    @Override
    @Transactional
    public void dismiss(long id) {
        Proposal proposal = store.findById(id).orElseThrow(ProposalNotFoundException::new);
        if (proposal.getStatus() != ProposalStatus.PENDING || !store.decide(id, ProposalStatus.DISMISSED)) {
            alreadyDecided(id, ProposalStatus.DISMISSED);
        }
    }

    /** Gia' decisa: la stessa decisione ripetuta non fa nulla; quella opposta e' un conflitto da dire a chi ha cliccato. */
    private void alreadyDecided(long id, ProposalStatus wanted) {
        ProposalStatus now = store.findById(id).map(Proposal::getStatus).orElseThrow(ProposalNotFoundException::new);
        if (now != wanted) {
            throw new ProposalConflictException(now == ProposalStatus.ACCEPTED ? "proposal.error.alreadyAccepted" : "proposal.error.alreadyDismissed");
        }
    }

    /** Un pasto: tutto o niente (la transazione e' quella di {@code accept}); un nome gia' usato o una voce rifiutata lo annulla per intero. */
    private void applyMeal(Proposal proposal, List<ProposalItem> items) {
        Meal meal = meals.create(proposal.getTitle());
        for (ProposalItem item : items) {
            meals.addItem(meal.getId(), item.getFoodId(), item.getQuantity());
        }
    }

    private void apply(Proposal proposal, ProposalItem item) {
        Optional<Food> existing = item.getFoodId() == null ? Optional.empty() : foods.find(item.getFoodId());
        if (proposal.getKind() == ProposalKind.PORTION) {
            Food food = existing.orElseThrow(() -> new FoodRejectedException("food.error.notFound"));
            ProposalPortion portion = item.portion();
            // Una porzione con lo stesso nome (senza maiuscole) si aggiorna, non si duplica: confermare due volte la stessa cosa non crea nulla in piu'.
            FoodPortion same = foods.portions(food.getId()).stream().filter(p -> p.getLabel().equalsIgnoreCase(portion.label())).findFirst().orElse(null);
            foods.savePortion(same == null ? null : same.getId(), food.getId(), same == null ? portion.label() : same.getLabel(), portion.amount());
            return;
        }
        if (proposal.getKind() == ProposalKind.FOOD) {
            ProposalPortion portion = item.portion();
            Food food = existing.orElseGet(() -> {
                Food created = foods.save(new FoodDraft(null, item.getName(), item.getUnit(), item.per100(), item.getSource(), item.getSourceUrl(), portion == null));
                if (portion != null) {
                    foods.savePortion(null, created.getId(), portion.label(), portion.amount());
                }
                return created;
            });
            if (item.getQuantity() != null) {
                intake.logFood(food.getId(), item.getQuantity(), proposal.getEatenAt(), IntakeSource.CHAT);
            }
            return;
        }
        if (existing.isPresent()) {
            intake.logFood(existing.get().getId(), item.getQuantity(), proposal.getTitle(), proposal.getEatenAt(), IntakeSource.CHAT);
        } else {
            intake.logCustom(item.getName(), item.getQuantity(), item.getUnit(), item.per100(), proposal.getTitle(), proposal.getEatenAt(), IntakeSource.CHAT);
        }
    }

    private static void check(ProposalKind kind, ProposalLine line) {
        boolean nameOk = line.name() != null && !line.name().isBlank();
        boolean quantityOk = line.quantity() == null ? kind == ProposalKind.FOOD || kind == ProposalKind.PORTION
                : line.quantity().signum() > 0 && line.quantity().compareTo(MAX_QUANTITY) <= 0;
        if (!nameOk || line.unit() == null || line.per100() == null || line.source() == null || !quantityOk) {
            throw new ProposalRejectedException("proposal.error.invalid");
        }
        ProposalPortion portion = line.portion();
        if (portion != null && (portion.label() == null || portion.label().isBlank() || portion.amount() == null || portion.amount().signum() <= 0
                || portion.amount().compareTo(MAX_QUANTITY) > 0)) {
            throw new ProposalRejectedException("proposal.error.invalid");
        }
        // Porzione e pasto riguardano cibi che ci sono gia': i valori sono quelli dell'anagrafica, non una lettura nuova da controllare.
        boolean existingFood = kind == ProposalKind.PORTION || kind == ProposalKind.MEAL;
        if (existingFood && (line.foodId() == null || (kind == ProposalKind.PORTION && portion == null))) {
            throw new ProposalRejectedException("proposal.error.invalid");
        }
        if (!existingFood && !line.per100().isPlausiblePer100()) {
            throw new ProposalRejectedException("proposal.error.implausible");
        }
    }

    private static ProposalView view(Proposal proposal, List<ProposalItem> items) {
        Nutrients total = null;
        for (ProposalItem item : items) {
            Nutrients n = item.forQuantity();
            if (n != null) {
                total = total == null ? n : total.plus(n);
            }
        }
        return new ProposalView(proposal, items, total);
    }

    private static ProposalPortion cut(ProposalPortion portion) {
        return portion == null || portion.label() == null ? portion : new ProposalPortion(cut(portion.label().strip(), 80), portion.amount());
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
