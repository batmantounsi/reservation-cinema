package tn.cinema.seats;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Transactional seat state transitions shared by the RPC implementation. */
@Service
public class SeatOperations {
    private final SeatRepository repository;

    public SeatOperations(SeatRepository repository) { this.repository = repository; }

    @Transactional(noRollbackFor = SeatConflictException.class)
    public Seat hold(String screeningId, String label, String reservationId) {
        Seat seat = find(screeningId, label);
        if (seat.holdExpired()) seat.release();
        if (seat.getState() == Seat.State.HELD)
            throw new SeatConflictException("Seat is already held");
        if (seat.getState() == Seat.State.SOLD)
            throw new SeatConflictException("Seat has already been confirmed");
        seat.hold(reservationId);
        return seat;
    }

    @Transactional(noRollbackFor = SeatConflictException.class)
    public Seat confirm(String screeningId, String label, String reservationId) {
        Seat seat = find(screeningId, label);
        if (seat.holdExpired()) {
            seat.release();
            throw new SeatConflictException("Seat hold has expired");
        }
        if (seat.getState() != Seat.State.HELD)
            throw new SeatConflictException("Seat is not currently held");
        if (!reservationId.equals(seat.getReservationId()))
            throw new SeatConflictException("Seat is held by a different reservation");
        seat.confirm();
        return seat;
    }

    @Transactional(noRollbackFor = SeatConflictException.class)
    public Seat release(String screeningId, String label, String reservationId) {
        Seat seat = find(screeningId, label);
        if (seat.getState() == Seat.State.SOLD)
            throw new SeatConflictException("A confirmed seat cannot be released");
        if (seat.getState() == Seat.State.HELD) {
            if (seat.holdExpired()) seat.release();
            else if (!reservationId.equals(seat.getReservationId()))
                throw new SeatConflictException("Seat is held by a different reservation");
            else seat.release();
        }
        return seat;
    }

    @Transactional(readOnly = true)
    public List<Seat> list(String screeningId) {
        return repository.findByScreeningIdOrderByLabel(screeningId);
    }

    private Seat find(String screeningId, String label) {
        return repository.findByScreeningIdAndLabel(screeningId, label)
                .orElseThrow(() -> new SeatNotFoundException("Seat not found for screening and label"));
    }

    public static class SeatNotFoundException extends RuntimeException {
        public SeatNotFoundException(String message) { super(message); }
    }
    public static class SeatConflictException extends RuntimeException {
        public SeatConflictException(String message) { super(message); }
    }
}
