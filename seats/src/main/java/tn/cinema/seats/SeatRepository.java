package tn.cinema.seats;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import java.util.List;
import java.util.Optional;

public interface SeatRepository extends JpaRepository<Seat, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Seat> findByScreeningIdAndLabel(String screeningId, String label);

    List<Seat> findByScreeningIdOrderByLabel(String screeningId);
}
