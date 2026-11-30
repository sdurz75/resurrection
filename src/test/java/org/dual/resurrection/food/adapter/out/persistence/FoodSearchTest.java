package org.dual.resurrection.food.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** La ricerca dei cibi su Postgres vero (pg_trgm + unaccent): refusi, accenti, parole parziali; prima chi contiene il testo. */
@SpringBootTest
@Transactional
class FoodSearchTest {

    @Autowired
    private IFoods foods;

    private void food(String name) {
        foods.save(new FoodDraft(null, name, FoodUnit.G, new Nutrients(new BigDecimal("100"), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO),
                FoodSource.MANUAL, null));
    }

    @Test
    void toleratesTyposAccentsAndCase() {
        food("Yogurt greco 2%");
        food("Caffè espresso");
        food("Pane integrale");
        food("Parmigiano Reggiano");

        assertThat(foods.search("yougurt", 10)).extracting(Food::getName).containsExactly("Yogurt greco 2%");
        assertThat(foods.search("CAFFE", 10)).extracting(Food::getName).containsExactly("Caffè espresso");
        assertThat(foods.search("integ", 10)).extracting(Food::getName).containsExactly("Pane integrale");
        assertThat(foods.search("parmiggiano", 10)).extracting(Food::getName).containsExactly("Parmigiano Reggiano");
        assertThat(foods.search("sushi", 10)).isEmpty();
    }

    @Test
    void namesContainingTheTextComeFirst() {
        food("Pane");
        food("Panna da cucina");
        food("Pane integrale");

        assertThat(foods.search("pane", 10)).extracting(Food::getName).startsWith("Pane", "Pane integrale");
        assertThat(foods.search("", 10)).hasSize(3);
        // le parole in qualunque ordine
        assertThat(foods.search("integrale pane", 10)).extracting(Food::getName).startsWith("Pane integrale");
    }
}
