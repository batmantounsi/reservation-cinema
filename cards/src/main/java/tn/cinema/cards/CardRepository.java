package tn.cinema.cards;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

public interface CardRepository extends JpaRepository<Card, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Card> findById(String id);
}
