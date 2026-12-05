package tn.cinema.seats;

import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import tn.cinema.seats.proto.HoldSeatRequest;
import tn.cinema.seats.proto.HoldSeatResponse;
import tn.cinema.seats.proto.ScreeningRequest;
import tn.cinema.seats.proto.SeatServiceGrpc;
import tn.cinema.seats.proto.SeatState;
import tn.cinema.seats.proto.SeatTokenRequest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class SeatGrpcService extends SeatServiceGrpc.SeatServiceImplBase {
    private final SeatOperations operations;
    private final ScheduledExecutorService watcher = Executors.newScheduledThreadPool(2, task -> {
        Thread thread = new Thread(task, "seat-watch");
        thread.setDaemon(true);
        return thread;
    });

    public SeatGrpcService(SeatOperations operations) { this.operations = operations; }

    @PreDestroy
    void stopWatcher() { watcher.shutdownNow(); }

    @Override public void holdSeat(HoldSeatRequest request, StreamObserver<HoldSeatResponse> observer) {
        if (blank(request.getScreeningId(), request.getSeatLabel(), request.getReservationId())) {
            fail(observer, Status.INVALID_ARGUMENT, "screening_id, seat_label and reservation_id are required"); return;
        }
        try {
            operations.hold(request.getScreeningId(), request.getSeatLabel(), request.getReservationId());
            observer.onNext(HoldSeatResponse.newBuilder().setScreeningId(request.getScreeningId())
                    .setSeatLabel(request.getSeatLabel()).setReservationId(request.getReservationId()).build());
            observer.onCompleted();
        } catch (RuntimeException e) { failFor(e, observer); }
    }

    @Override public void confirmSeat(SeatTokenRequest request, StreamObserver<SeatState> observer) {
        change(request, observer, true);
    }

    @Override public void releaseSeat(SeatTokenRequest request, StreamObserver<SeatState> observer) {
        change(request, observer, false);
    }

    private void change(SeatTokenRequest request, StreamObserver<SeatState> observer, boolean confirm) {
        if (blank(request.getScreeningId(), request.getSeatLabel(), request.getReservationId())) {
            fail(observer, Status.INVALID_ARGUMENT, "screening_id, seat_label and reservation_id are required"); return;
        }
        try {
            Seat seat = confirm
                    ? operations.confirm(request.getScreeningId(), request.getSeatLabel(), request.getReservationId())
                    : operations.release(request.getScreeningId(), request.getSeatLabel(), request.getReservationId());
            observer.onNext(toProto(seat));
            observer.onCompleted();
        } catch (RuntimeException e) { failFor(e, observer); }
    }

    /** Emits a point-in-time snapshot in label order and completes the RPC. */
    @Override public void streamSeats(ScreeningRequest request, StreamObserver<SeatState> observer) {
        if (request.getScreeningId().isBlank()) { fail(observer, Status.INVALID_ARGUMENT, "screening_id is required"); return; }
        try {
            for (Seat seat : operations.list(request.getScreeningId())) observer.onNext(toProto(seat));
            observer.onCompleted();
        } catch (RuntimeException e) { failFor(e, observer); }
    }

    /** Emits an initial snapshot and then changed seat states until the client cancels. */
    @Override public void watchSeats(ScreeningRequest request, StreamObserver<SeatState> observer) {
        if (request.getScreeningId().isBlank()) { fail(observer, Status.INVALID_ARGUMENT, "screening_id is required"); return; }
        if (!(observer instanceof ServerCallStreamObserver<?>)) {
            fail(observer, Status.INTERNAL, "WatchSeats requires a cancellable gRPC stream"); return;
        }
        @SuppressWarnings("unchecked") ServerCallStreamObserver<SeatState> stream = (ServerCallStreamObserver<SeatState>) observer;
        AtomicBoolean closed = new AtomicBoolean();
        Map<String, SeatState> sent = new HashMap<>();
        ScheduledFuture<?>[] job = new ScheduledFuture<?>[1];
        Runnable stop = () -> { closed.set(true); if (job[0] != null) job[0].cancel(false); };
        stream.setOnCancelHandler(stop);
        stream.setOnCloseHandler(stop);
        try {
            for (Seat seat : operations.list(request.getScreeningId())) {
                SeatState state = toProto(seat);
                stream.onNext(state);
                sent.put(seat.getLabel(), state);
            }
        } catch (RuntimeException e) {
            failFor(e, stream);
            return;
        }
        job[0] = watcher.scheduleWithFixedDelay(() -> {
            if (closed.get() || stream.isCancelled()) { stop.run(); return; }
            try {
                List<Seat> current = operations.list(request.getScreeningId());
                for (Seat seat : current) {
                    SeatState state = toProto(seat);
                    if (!state.equals(sent.get(seat.getLabel()))) {
                        if (closed.get()) return;
                        stream.onNext(state);
                        sent.put(seat.getLabel(), state);
                    }
                }
            } catch (RuntimeException e) {
                if (closed.compareAndSet(false, true)) stream.onError(Status.INTERNAL
                        .withDescription("Unable to read seat availability").withCause(e).asRuntimeException());
                stop.run();
            }
        }, 0, 500, TimeUnit.MILLISECONDS);
    }

    private static SeatState toProto(Seat seat) {
        Seat.State effectiveState = seat.holdExpired() ? Seat.State.AVAILABLE : seat.getState();
        SeatState.Status status = switch (effectiveState) {
            case AVAILABLE -> SeatState.Status.AVAILABLE;
            case HELD -> SeatState.Status.HELD;
            case SOLD -> SeatState.Status.SOLD;
        };
        return SeatState.newBuilder().setScreeningId(seat.getScreeningId())
                .setSeatLabel(seat.getLabel()).setStatus(status).build();
    }

    private static boolean blank(String... values) {
        for (String value : values) if (value == null || value.isBlank()) return true;
        return false;
    }

    private static void failFor(RuntimeException e, StreamObserver<?> observer) {
        if (e instanceof SeatOperations.SeatNotFoundException) fail(observer, Status.NOT_FOUND, e.getMessage());
        else if (e instanceof SeatOperations.SeatConflictException) fail(observer, Status.FAILED_PRECONDITION, e.getMessage());
        else fail(observer, Status.INTERNAL, "Unable to update seat state");
    }

    private static void fail(StreamObserver<?> observer, Status status, String message) {
        observer.onError(status.withDescription(message).asRuntimeException());
    }
}
