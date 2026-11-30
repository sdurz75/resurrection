package org.dual.resurrection.food.adapter.out.backup;

import java.util.List;
import com.trenolab.hexa.core.backup.domain.BlobColumn;
import com.trenolab.hexa.core.backup.port.in.IBlobReferences;
import org.springframework.stereotype.Component;

/** Dove il DB tiene i nomi dei binari del tracker (le foto dei cibi): il backup esporta solo i file referenziati da queste colonne. */
@Component
public class TrackerBlobReferences implements IBlobReferences {

    @Override
    public List<BlobColumn> blobColumns() {
        return List.of(new BlobColumn("rs_food", "photo_filename"));
    }
}
