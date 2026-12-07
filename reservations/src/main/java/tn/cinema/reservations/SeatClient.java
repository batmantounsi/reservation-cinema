package tn.cinema.reservations;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.cinema.seats.proto.*;
import java.util.concurrent.TimeUnit;

@Component
public class SeatClient {
    private final ManagedChannel channel;
    private final SeatServiceGrpc.SeatServiceBlockingStub stub;
    public SeatClient(@Value("${services.seats.host:seats}") String host,
                      @Value("${services.seats.port:9090}") int port,
                      @Value("${services.seats.deadline:2s}") java.time.Duration deadline) {
        channel = ManagedChannelBuilder.forAddress(host, port).usePlaintext().build();
        stub = SeatServiceGrpc.newBlockingStub(channel).withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS);
    }
    public void hold(String screening, String seat, String id) { stub.holdSeat(HoldSeatRequest.newBuilder().setScreeningId(screening).setSeatLabel(seat).setReservationId(id).build()); }
    public void confirm(String screening, String seat, String id) { stub.confirmSeat(token(screening, seat, id)); }
    public void release(String screening, String seat, String id) { stub.releaseSeat(token(screening, seat, id)); }
    private SeatTokenRequest token(String screening, String seat, String id) { return SeatTokenRequest.newBuilder().setScreeningId(screening).setSeatLabel(seat).setReservationId(id).build(); }
    @PreDestroy public void close() { channel.shutdownNow(); }
    public static int httpStatus(Status.Code code) { return switch (code) { case INVALID_ARGUMENT -> 400; case NOT_FOUND -> 404; case ALREADY_EXISTS, FAILED_PRECONDITION -> 409; case DEADLINE_EXCEEDED, UNAVAILABLE -> 503; default -> 502; }; }
}
