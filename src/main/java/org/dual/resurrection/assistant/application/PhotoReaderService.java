package org.dual.resurrection.assistant.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import com.trenolab.hexa.core.storage.domain.SourceImage;
import com.trenolab.hexa.core.storage.port.in.IImageStorageService;
import org.dual.resurrection.assistant.domain.LabelReading;
import org.dual.resurrection.assistant.domain.PlateComponent;
import org.dual.resurrection.assistant.domain.PlateEstimate;
import org.dual.resurrection.assistant.domain.ProposalKind;
import org.dual.resurrection.assistant.domain.PortionNeededException;
import org.dual.resurrection.assistant.domain.ProposalLine;
import org.dual.resurrection.assistant.domain.ProposalPortion;
import org.dual.resurrection.assistant.domain.ProposalView;
import org.dual.resurrection.assistant.domain.VisionUnreadableException;
import org.dual.resurrection.assistant.port.in.IPhotoReader;
import org.dual.resurrection.assistant.port.in.IProposals;
import org.dual.resurrection.assistant.port.out.INutritionVision;
import org.dual.resurrection.food.domain.FoodSource;
import org.springframework.stereotype.Service;

/**
 * Foto -> proposta. Il modello legge; il codice converte (porzione -> 100 g, kJ -> kcal nell'adapter), controlla che i valori siano possibili e deposita la
 * proposta. Nessuna transazione intorno alla chiamata al modello: la proposta si salva dopo, con la sua.
 */
@Service
public class PhotoReaderService implements IPhotoReader {

    private static final int MAX_COMPONENTS = 12;
    private static final BigDecimal MAX_COMPONENT_QUANTITY = new BigDecimal("2000");

    private final IImageStorageService storage;
    private final INutritionVision vision;
    private final IProposals proposals;

    public PhotoReaderService(IImageStorageService storage, INutritionVision vision, IProposals proposals) {
        this.storage = storage;
        this.vision = vision;
        this.proposals = proposals;
    }

    @Override
    public ProposalView readLabel(String imageFilename, String productName, BigDecimal logQuantity, Instant eatenAt, ProposalPortion portion) {
        LabelReading reading = vision.readLabel(image(imageFilename), productName);
        if (reading.servingAmount() != null && reading.servingAmount().signum() <= 0) {
            throw new VisionUnreadableException("The label gives values per serving but the serving size could not be read.");
        }
        if (!reading.per100().isPlausiblePer100()) {
            throw new VisionUnreadableException("The values read from the label are not plausible per 100 g/ml.");
        }
        String name = productName != null && !productName.isBlank() ? productName.strip()
                : reading.productName() != null && !reading.productName().isBlank() ? reading.productName().strip() : "Label product";
        BigDecimal quantity = logQuantity != null && logQuantity.signum() > 0 ? logQuantity : null;
        ProposalPortion chosen = portion;
        if (portion != null && (portion.amount() == null || portion.amount().signum() <= 0)) {
            if (reading.servingAmount() == null) {
                throw new PortionNeededException("The label does not give the portion size in g/ml. Ask the user how many " + reading.unit().symbol()
                        + " one \"" + portion.label() + "\" is, then call readNutritionLabel again with portionAmount.");
            }
            chosen = new ProposalPortion(portion.label(), reading.servingAmount());
        }
        return proposals.propose(ProposalKind.FOOD, name, eatenAt,
                List.of(new ProposalLine(name, null, reading.unit(), quantity, reading.per100(), FoodSource.LABEL, null, chosen)));
    }

    @Override
    public ProposalView estimatePlate(String imageFilename, String hint, Instant eatenAt) {
        PlateEstimate estimate = vision.estimatePlate(image(imageFilename), hint);
        if (estimate.components().isEmpty()) {
            throw new VisionUnreadableException("No food could be recognised in the photo.");
        }
        List<ProposalLine> lines = new ArrayList<>();
        for (PlateComponent c : estimate.components().subList(0, Math.min(MAX_COMPONENTS, estimate.components().size()))) {
            if (c.quantity() == null || c.quantity().signum() <= 0 || c.quantity().compareTo(MAX_COMPONENT_QUANTITY) > 0 || !c.per100().isPlausiblePer100()) {
                throw new VisionUnreadableException("The estimate for \"" + c.name() + "\" is not plausible.");
            }
            lines.add(new ProposalLine(c.name(), null, c.unit(), c.quantity(), c.per100(), FoodSource.AI, null));
        }
        String title = estimate.title() == null || estimate.title().isBlank() ? (hint == null || hint.isBlank() ? "Photo meal" : hint) : estimate.title();
        return proposals.propose(ProposalKind.INTAKE, title, eatenAt, lines);
    }

    private SourceImage image(String filename) {
        return storage.read(filename);
    }
}
