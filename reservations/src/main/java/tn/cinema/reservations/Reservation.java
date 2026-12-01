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
    private Instant createdAt;
    private String status;

    protected Reservation() {}

    public Reservation(String id, String screeningId, String seatLabel, String cardId) {
        this.id = id;
        this.screeningId = screeningId;
        this.seatLabel = seatLabel;
        this.cardId = cardId;
        this.createdAt = Instant.now();
        this.status = "PENDING";
    }

    public String getId() { return id; }
    public String getScreeningId() { return screeningId; }
    public String getSeatLabel() { return seatLabel; }
    public String getCardId() { return cardId; }
    public Instant getCreatedAt() { return createdAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
