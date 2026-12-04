package org.dual.resurrection.food.adapter.in.web;

import java.util.List;
import com.trenolab.hexa.core.crud.port.in.ICrudPage;
import org.springframework.stereotype.Component;

/** La scheda «Porzioni» ({@code /crud/food-portion-list}): le porzioni dei cibi. Le schede sono quelle di {@code fragments/app/food-tabs}, condivise con la galleria ({@code /foods}). */
@Component
class FoodPortionListPage implements ICrudPage {

    @Override
    public String id() {
        return "food-portion-list";
    }

    @Override
    public String titleKey() {
        return "food.page.title";
    }

    @Override
    public List<String> crudIds() {
        return List.of(FoodPortionCrud.ID);
    }

    @Override
    public String headerFragment() {
        return "fragments/app/food-tabs :: portionsTab";
    }
}
