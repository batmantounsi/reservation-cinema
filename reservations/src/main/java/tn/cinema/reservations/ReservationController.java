package tn.cinema.reservations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class ReservationController {
    @PostMapping("/reservations")
    public ResponseEntity<Map<String, String>> book(@Valid @RequestBody BookingRequest request) {
        return pending();
    }

    @GetMapping("/reservations/{id}")
    public ResponseEntity<Map<String, String>> get(@PathVariable String id) {
        return pending();
    }

    @GetMapping("/screenings/{id}/seats")
    public ResponseEntity<Map<String, String>> seats(@PathVariable String id) {
        return pending();
    }

    private ResponseEntity<Map<String, String>> pending() {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(Map.of("message", "Business workflow to be implemented"));
    }

    public record BookingRequest(
            @NotBlank String screeningId,
            @NotBlank String seatLabel,
            @NotBlank String cardId) {}
}
