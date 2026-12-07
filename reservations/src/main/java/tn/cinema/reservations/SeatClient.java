package tn.cinema.reservations;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.cinema.seats.proto.*;
import java.util.ArrayList;
import java.util.List;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component
public class SeatClient {
    private final ManagedChannel channel;
    private final SeatServiceGrpc.SeatServiceBlockingStub stub;
    private final Duration deadline;
    public SeatClient(@Value("${services.seats.host:seats}") String host,
                      @Value("${services.seats.port:9090}") int port,
                      @Value("${services.seats.deadline:2s}") Duration deadline) {
        channel = ManagedChannelBuilder.forAddress(host, port).usePlaintext().build();
        stub = SeatServiceGrpc.newBlockingStub(channel);
        this.deadline = deadline;
    }
    public void hold(String screening, String seat, String id) { requestStub().holdSeat(HoldSeatRequest.newBuilder().setScreeningId(screening).setSeatLabel(seat).setReservationId(id).build()); }
    public void confirm(String screening, String seat, String id) { requestStub().confirmSeat(token(screening, seat, id)); }
    public void release(String screening, String seat, String id) { requestStub().releaseSeat(token(screening, seat, id)); }
    public List<SeatState> streamSeats(String screening) {
        var states = requestStub().streamSeats(ScreeningRequest.newBuilder().setScreeningId(screening).build());
        List<SeatState> result = new ArrayList<>();
        states.forEachRemaining(result::add);
        return List.copyOf(result);
    }
    private SeatServiceGrpc.SeatServiceBlockingStub requestStub() {
        return stub.withDeadlineAfter(Math.max(1, deadline.toMillis()), TimeUnit.MILLISECONDS);
    }
    private SeatTokenRequest token(String screening, String seat, String id) { return SeatTokenRequest.newBuilder().setScreeningId(screening).setSeatLabel(seat).setReservationId(id).build(); }
    @PreDestroy public void close() { channel.shutdownNow(); }
    public static int httpStatus(Status.Code code) { return switch (code) { case INVALID_ARGUMENT -> 400; case NOT_FOUND -> 404; case ALREADY_EXISTS, FAILED_PRECONDITION -> 409; case DEADLINE_EXCEEDED, UNAVAILABLE -> 503; default -> 502; }; }
}
