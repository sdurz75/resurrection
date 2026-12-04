package org.dual.resurrection.food.adapter.in.web;

import java.util.List;
import com.trenolab.hexa.core.crud.port.in.ICrudPage;
import org.springframework.stereotype.Component;

/** La scheda «Cibi» ({@code /crud/food-list}): l'anagrafica coi valori per 100. Le schede sono quelle di {@code fragments/app/food-tabs}, condivise con la galleria ({@code /foods}). */
@Component
class FoodListPage implements ICrudPage {

    @Override
    public String id() {
        return "food-list";
    }

    @Override
    public String titleKey() {
        return "food.page.title";
    }

    @Override
    public List<String> crudIds() {
        return List.of(FoodCrud.ID);
    }

    @Override
    public String headerFragment() {
        return "fragments/app/food-tabs :: foodsTab";
    }
}
