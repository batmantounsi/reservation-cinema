
package tn.cinema.reservations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;
import java.util.Map;
import java.math.BigDecimal;
import io.grpc.StatusRuntimeException;
import org.springframework.beans.factory.annotation.Value;

@RestController
@RequestMapping("/api/v1")
public class ReservationController {

    private final ReservationRepository repository;
    private final SeatClient seats;
    private final CardSoapClient cards;
    private final BigDecimal ticketPrice;

    public ReservationController(ReservationRepository repository, SeatClient seats, CardSoapClient cards,
                                 @Value("${booking.ticket-price:10.00}") BigDecimal ticketPrice) {
        this.repository = repository;
        this.seats = seats;
        this.cards = cards;
        this.ticketPrice = ticketPrice;
    }

    // Créer une réservation
    @PostMapping("/reservations")
    public ResponseEntity<Reservation> book(
            @Valid @RequestBody BookingRequest request) {

        String id = UUID.randomUUID().toString();
        Reservation reservation = new Reservation(
                id,
                request.screeningId(),
                request.seatLabel(),
                request.cardId(), ticketPrice
        );
        repository.save(reservation);
        try {
            seats.hold(request.screeningId(), request.seatLabel(), id);
        } catch (StatusRuntimeException e) {
            repository.deleteById(id);
            throw new ResponseStatusException(HttpStatusCode.valueOf(SeatClient.httpStatus(e.getStatus().getCode())), "Seat could not be held", e);
        }
        try {
            cards.debit(request.cardId(), id, ticketPrice);
        } catch (RuntimeException paymentError) {
            try { seats.release(request.screeningId(), request.seatLabel(), id); }
            catch (RuntimeException releaseError) { paymentError.addSuppressed(releaseError); }
            reservation.setStatus("PAYMENT_FAILED");
            Reservation saved = repository.save(reservation);
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "Card payment failed; seat hold released", paymentError);
        }
        try {
            seats.confirm(request.screeningId(), request.seatLabel(), id);
        } catch (RuntimeException confirmError) {
            reservation.setStatus("PAYMENT_REQUIRES_RECONCILIATION");
            repository.save(reservation);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payment completed but seat confirmation failed", confirmError);
        }
        reservation.setStatus("CONFIRMED");
        return ResponseEntity.status(HttpStatus.CREATED).body(repository.save(reservation));
    }

    // Consulter une réservation
    @GetMapping("/reservations/{id}")
    public ResponseEntity<Reservation> get(@PathVariable String id) {

        Reservation reservation = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Reservation not found"
                ));

        return ResponseEntity.ok(reservation);
    }

    // Consultation des sièges : sera reliée au service gRPC
    @GetMapping("/screenings/{id}/seats")
    public ResponseEntity<Map<String, String>> seats(@PathVariable String id) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(Map.of("message", "Seats service not implemented yet"));
    }

    public record BookingRequest(
            @NotBlank String screeningId,
            @NotBlank String seatLabel,
            @NotBlank String cardId
    ) {}
}
