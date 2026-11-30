package org.dual.resurrection.authz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.assistant.domain.ProposalKind;
import org.dual.resurrection.assistant.domain.ProposalLine;
import org.dual.resurrection.assistant.domain.ProposalNotFoundException;
import org.dual.resurrection.assistant.port.in.IProposals;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.meal.port.in.IMeals;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * Con la multiutenza accesa ogni persona vede solo i propri cibi, pasti, consumi e proposte: la riga di un altro e' come inesistente. La regola la da' il core
 * ({@code IDataScope}); qui la si simula per due persone e si provano le query vere degli store.
 */
@SpringBootTest
@Transactional
class OwnerIsolationTest {

    @MockitoBean
    private IDataScope scope;

    @Autowired
    private IFoods foods;

    @Autowired
    private IMeals meals;

    @Autowired
    private IIntakeLog intake;

    @Autowired
    private IProposals proposals;

    private void actAs(String owner) {
        when(scope.ownerKey()).thenReturn(owner);
        when(scope.restrictedTo()).thenReturn(Optional.of(owner));
    }

    @Test
    void aPersonSeesOnlyTheirOwnData() {
        actAs("alice");
        Nutrients per100 = new Nutrients(new BigDecimal("350"), BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ONE);
        Food pasta = foods.save(new FoodDraft(null, "Pasta", FoodUnit.G, per100, FoodSource.MANUAL, null));
        Meal meal = meals.create("Pranzo");
        meals.addItem(meal.getId(), pasta.getId(), new BigDecimal("80"));
        Intake eaten = intake.logFood(pasta.getId(), new BigDecimal("80"), null, IntakeSource.UI);
        long proposalId = proposals.propose(ProposalKind.FOOD, "Riso", null,
                List.of(new ProposalLine("Riso", null, FoodUnit.G, null, per100, FoodSource.AI, null))).proposal().getId();

        actAs("bob");
        assertThat(foods.search("", 50)).isEmpty();
        assertThat(foods.find(pasta.getId())).isEmpty();
        assertThat(meals.list()).isEmpty();
        assertThat(intake.day(intake.today())).isEmpty();
        assertThat(proposals.pending()).isEmpty();
        assertThatThrownBy(() -> proposals.accept(proposalId)).isInstanceOf(ProposalNotFoundException.class);
        intake.delete(eaten.getId());
        foods.delete(pasta.getId());
        // Bob puo' avere un cibo con lo stesso nome: l'unicita' e' per persona.
        foods.save(new FoodDraft(null, "Pasta", FoodUnit.G, per100, FoodSource.MANUAL, null));

        actAs("alice");
        assertThat(intake.day(intake.today())).hasSize(1);
        assertThat(foods.find(pasta.getId())).isPresent();
        assertThat(proposals.pending()).hasSize(1);
    }
}
