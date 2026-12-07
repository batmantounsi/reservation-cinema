package tn.cinema.reservations;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "reservations")
public class Reservation {
    @Id
    private String id;
    private String screeningId;
    private String seatLabel;
    private String cardId;
    private java.math.BigDecimal amount;
    private Instant createdAt;
    private String status;

    protected Reservation() {}

    public Reservation(String id, String screeningId, String seatLabel, String cardId) {
        this(id, screeningId, seatLabel, cardId, java.math.BigDecimal.TEN);
    }

    public Reservation(String id, String screeningId, String seatLabel, String cardId, java.math.BigDecimal amount) {
        this.id = id;
        this.screeningId = screeningId;
        this.seatLabel = seatLabel;
        this.cardId = cardId;
        this.amount = amount;
        this.createdAt = Instant.now();
        this.status = "PENDING";
    }

    public String getId() { return id; }
    public String getScreeningId() { return screeningId; }
    public String getSeatLabel() { return seatLabel; }
    public String getCardId() { return cardId; }
    public java.math.BigDecimal getAmount() { return amount; }
    public Instant getCreatedAt() { return createdAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
