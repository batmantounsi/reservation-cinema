package tn.cinema.seats;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "seats", uniqueConstraints = @UniqueConstraint(columnNames = {"screening_id", "label"}))
public class Seat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "screening_id", nullable = false)
    private String screeningId;

    @Column(nullable = false)
    private String label;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private State state = State.AVAILABLE;

    private String reservationId;
    private Instant holdExpiresAt;

    protected Seat() {}

    public Seat(String screeningId, String label) {
        this.screeningId = screeningId;
        this.label = label;
    }

    public enum State { AVAILABLE, HELD, SOLD }

    public String getScreeningId() { return screeningId; }
    public String getLabel() { return label; }
    public State getState() { return state; }
    public String getReservationId() { return reservationId; }

    public void hold(String reservationId) {
        this.state = State.HELD;
        this.reservationId = reservationId;
        this.holdExpiresAt = Instant.now().plusSeconds(120);
    }

    public boolean holdExpired() {
        return state == State.HELD && holdExpiresAt != null && holdExpiresAt.isBefore(Instant.now());
    }

    public void confirm() {
        this.state = State.SOLD;
        this.holdExpiresAt = null;
    }

    public void release() {
        this.state = State.AVAILABLE;
        this.reservationId = null;
        this.holdExpiresAt = null;
    }
}
