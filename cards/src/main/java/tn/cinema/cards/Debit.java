package tn.cinema.cards;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "debits")
public class Debit {
    @Id
    private String reservationId;
    private String cardId;
    private BigDecimal amount;

    protected Debit() {}

    public Debit(String reservationId, String cardId, BigDecimal amount) {
        this.reservationId = reservationId;
        this.cardId = cardId;
        this.amount = amount;
    }

    public String getReservationId() { return reservationId; }
    public String getCardId() { return cardId; }
    public BigDecimal getAmount() { return amount; }
}
