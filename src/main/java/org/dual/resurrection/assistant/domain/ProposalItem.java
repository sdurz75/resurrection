package org.dual.resurrection.assistant.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;

/**
 * Una voce di una proposta: un cibo con i valori PER 100 g/ml e, se c'e', la quantita' da registrare. {@code foodId} punta a un cibo gia' in anagrafica
 * (allora nome e valori sono solo da mostrare). I nutrienti della quantita' li calcola sempre il codice.
 */
@Entity
@Table(name = "rs_proposal_item")
public class ProposalItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "proposal_id", nullable = false)
    private Long proposalId;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private String name;

    @Column(name = "food_id")
    private Long foodId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FoodUnit unit;

    private BigDecimal quantity;

    @Column(name = "kcal_100", nullable = false)
    private BigDecimal kcal100;

    @Column(name = "protein_100", nullable = false)
    private BigDecimal protein100;

    @Column(name = "carbs_100", nullable = false)
    private BigDecimal carbs100;

    @Column(name = "fat_100", nullable = false)
    private BigDecimal fat100;

    @Column(name = "sat_fat_100", nullable = false)
    private BigDecimal satFat100;

    @Column(name = "fiber_100")
    private BigDecimal fiber100;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FoodSource source;

    @Column(name = "source_url")
    private String sourceUrl;

    @Column(name = "portion_label")
    private String portionLabel;

    @Column(name = "portion_amount")
    private BigDecimal portionAmount;

    protected ProposalItem() {
    }

    public ProposalItem(Long proposalId, int position, ProposalLine line) {
        this.proposalId = proposalId;
        this.position = position;
        this.name = line.name();
        this.foodId = line.foodId();
        this.unit = line.unit();
        this.quantity = line.quantity();
        this.kcal100 = line.per100().kcal();
        this.protein100 = line.per100().protein();
        this.carbs100 = line.per100().carbs();
        this.fat100 = line.per100().fat();
        this.satFat100 = line.per100().satFat();
        this.fiber100 = line.per100().fiber();
        this.source = line.source();
        this.sourceUrl = line.sourceUrl();
        this.portionLabel = line.portion() == null ? null : line.portion().label();
        this.portionAmount = line.portion() == null ? null : line.portion().amount();
    }

    public Nutrients per100() {
        return new Nutrients(kcal100, protein100, carbs100, fat100, satFat100, fiber100);
    }

    /** I nutrienti della quantita' proposta, o {@code null} se la voce non ne ha. */
    public Nutrients forQuantity() {
        return quantity == null ? null : per100().forQuantity(quantity);
    }

    public ProposalLine toLine() {
        return new ProposalLine(name, foodId, unit, quantity, per100(), source, sourceUrl, portion());
    }

    /** La porzione del nuovo cibo «solo porzione», o {@code null} se si registra anche a peso. */
    public ProposalPortion portion() {
        return portionLabel == null ? null : new ProposalPortion(portionLabel, portionAmount);
    }

    public Long getId() {
        return id;
    }

    public Long getProposalId() {
        return proposalId;
    }

    public int getPosition() {
        return position;
    }

    public String getName() {
        return name;
    }

    public Long getFoodId() {
        return foodId;
    }

    public FoodUnit getUnit() {
        return unit;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public FoodSource getSource() {
        return source;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }
}
