package org.dual.resurrection.food.adapter.in.web;

import java.util.List;
import com.trenolab.hexa.core.crud.port.in.ICrudPage;
import org.springframework.stereotype.Component;

/** La pagina {@code /crud/food-catalog}: i cibi e le loro porzioni in due schede. */
@Component
class FoodsCrudPage implements ICrudPage {

    @Override
    public String id() {
        return "food-catalog";
    }

    @Override
    public String titleKey() {
        return "food.page.title";
    }

    /** Cibi e porzioni sono due schede, ognuna con la sua lista paginata. */
    @Override
    public boolean tabbed() {
        return true;
    }

    @Override
    public List<String> crudIds() {
        return List.of(FoodCrud.ID, FoodPortionCrud.ID);
    }
}
