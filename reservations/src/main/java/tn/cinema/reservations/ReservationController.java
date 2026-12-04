
package tn.cinema.reservations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class ReservationController {

    private final ReservationRepository repository;

    public ReservationController(ReservationRepository repository) {
        this.repository = repository;
    }

    // Créer une réservation
    @PostMapping("/reservations")
    public ResponseEntity<Reservation> book(
            @Valid @RequestBody BookingRequest request) {

        Reservation reservation = new Reservation(
                UUID.randomUUID().toString(),
                request.screeningId(),
                request.seatLabel(),
                request.cardId()
        );

        Reservation saved = repository.save(reservation);

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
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
