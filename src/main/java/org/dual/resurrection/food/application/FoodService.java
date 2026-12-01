package org.dual.resurrection.food.application;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import com.trenolab.hexa.core.kernel.Paged;
import com.trenolab.hexa.core.storage.domain.StorageException;
import com.trenolab.hexa.core.storage.domain.UploadedFile;
import com.trenolab.hexa.core.storage.port.in.IImageStorageService;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodPortion;
import org.dual.resurrection.food.domain.FoodRejectedException;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.food.port.out.IFoodStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FoodService implements IFoods {

    private static final int NAME_MAX = 160;
    private static final int LABEL_MAX = 80;

    private final IFoodStore store;
    private static final java.util.Set<String> PHOTO_TYPES = java.util.Set.of("jpg", "jpeg", "png", "webp", "gif");

    private final IDataScope scope;
    private final IImageStorageService storage;

    public FoodService(IFoodStore store, IDataScope scope, IImageStorageService storage) {
        this.store = store;
        this.scope = scope;
        this.storage = storage;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Food> search(String text, int limit) {
        return store.search(text, Math.max(1, Math.min(limit, 200)));
    }

    @Override
    @Transactional(readOnly = true)
    public Paged<Food> page(String text, int pageIndex, int pageSize) {
        return store.page(text, Math.max(0, pageIndex), Math.max(1, pageSize));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Food> find(long id) {
        return store.findById(id);
    }

    @Override
    @Transactional
    public Food save(FoodDraft draft) {
        String name = draft.name() == null ? "" : draft.name().strip();
        if (name.isEmpty()) {
            throw new FoodRejectedException("food.error.nameRequired");
        }
        if (name.length() > NAME_MAX) {
            throw new FoodRejectedException("food.error.nameTooLong");
        }
        if (draft.unit() == null || draft.per100() == null) {
            throw new FoodRejectedException("food.error.valuesRequired");
        }
        if (draft.per100().isInvalid()) {
            throw new FoodRejectedException(draft.per100().satFat().compareTo(draft.per100().fat()) > 0 ? "food.error.satFat" : "food.error.negative");
        }
        Optional<Food> sameName = store.findByName(name).filter(f -> !f.getId().equals(draft.id()));
        if (sameName.isPresent()) {
            throw new FoodRejectedException("food.error.duplicate");
        }
        if (draft.id() == null) {
            Food created = new Food(scope.ownerKey(), name, draft.unit(), draft.per100(), draft.source(), draft.sourceUrl());
            created.setLogByWeight(draft.logByWeight());
            return store.save(created);
        }
        Food food = store.findById(draft.id()).orElseThrow(() -> new FoodRejectedException("food.error.notFound"));
        food.update(name, draft.unit(), draft.per100(), draft.source(), draft.sourceUrl());
        food.setLogByWeight(draft.logByWeight());
        return store.save(food);
    }

    @Override
    @Transactional
    public void delete(long id) {
        store.findById(id).ifPresent(food -> {
            String photo = food.getPhotoFilename();
            store.delete(food);
            discard(photo);
        });
    }

    @Override
    @Transactional
    public Food setPhoto(long id, UploadedFile upload) {
        Food food = store.findById(id).orElseThrow(() -> new FoodRejectedException("food.error.notFound"));
        if (upload == null || upload.size() == 0) {
            throw new FoodRejectedException("food.photo.error.missing");
        }
        String name = upload.originalFilename() == null ? "" : upload.originalFilename().toLowerCase(java.util.Locale.ROOT);
        if (!PHOTO_TYPES.contains(name.substring(name.lastIndexOf('.') + 1))) {
            throw new FoodRejectedException("food.photo.error.type");
        }
        String previous = food.getPhotoFilename();
        food.setPhotoFilename(storage.storeUpload(upload));
        Food saved = store.save(food);
        discard(previous);
        return saved;
    }

    @Override
    @Transactional
    public Food removePhoto(long id) {
        Food food = store.findById(id).orElseThrow(() -> new FoodRejectedException("food.error.notFound"));
        String previous = food.getPhotoFilename();
        if (previous == null) {
            return food;
        }
        food.setPhotoFilename(null);
        Food saved = store.save(food);
        discard(previous);
        return saved;
    }

    /** Elimina un file che nessuna riga referenzia piu': un guasto dello storage non deve far fallire l'operazione (resta un file orfano). */
    private void discard(String filename) {
        if (filename == null) {
            return;
        }
        try {
            storage.delete(filename);
        } catch (StorageException e) {
            // il file orfano non e' referenziato da nessuna riga: non finisce nel backup e non e' raggiungibile dall'app
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<FoodPortion> portions(long foodId) {
        return store.findById(foodId).map(food -> store.portions(food.getId())).orElse(List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FoodPortion> allPortions() {
        return store.allPortions();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FoodPortion> findPortion(long portionId) {
        return store.findPortion(portionId);
    }

    @Override
    @Transactional
    public FoodPortion savePortion(Long id, long foodId, String label, BigDecimal amount) {
        Food food = store.findById(foodId).orElseThrow(() -> new FoodRejectedException("food.error.notFound"));
        String trimmed = label == null ? "" : label.strip();
        if (trimmed.isEmpty() || trimmed.length() > LABEL_MAX) {
            throw new FoodRejectedException("food.portion.error.label");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new FoodRejectedException("food.portion.error.amount");
        }
        boolean duplicate = store.portions(food.getId()).stream()
                .anyMatch(other -> !java.util.Objects.equals(other.getId(), id) && other.getLabel().equalsIgnoreCase(trimmed));
        if (duplicate) {
            throw new FoodRejectedException("food.portion.error.duplicate");
        }
        if (id == null) {
            return store.savePortion(new FoodPortion(food.getId(), trimmed, amount));
        }
        FoodPortion portion = store.findPortion(id).orElseThrow(() -> new FoodRejectedException("food.error.notFound"));
        portion.moveTo(food.getId());
        portion.update(trimmed, amount);
        return store.savePortion(portion);
    }

    @Override
    @Transactional
    public void deletePortion(long portionId) {
        store.findPortion(portionId).ifPresent(store::deletePortion);
    }
}
