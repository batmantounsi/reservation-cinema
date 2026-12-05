package tn.cinema.seats;

import io.grpc.ManagedChannel;
import io.grpc.stub.ClientCallStreamObserver;
import io.grpc.stub.ClientResponseObserver;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.Server;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tn.cinema.seats.proto.HoldSeatRequest;
import tn.cinema.seats.proto.ScreeningRequest;
import tn.cinema.seats.proto.SeatServiceGrpc;
import tn.cinema.seats.proto.SeatState;
import tn.cinema.seats.proto.SeatTokenRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:seats-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "grpc.port=0"
})
class SeatGrpcIntegrationTest {
    @Autowired SeatGrpcService service;
    @Autowired SeatRepository repository;
    private Server server;
    private ManagedChannel channel;
    private SeatServiceGrpc.SeatServiceBlockingStub stub;

    @BeforeEach void startGrpc() throws Exception {
        repository.deleteAll();
        repository.save(new Seat("screening-1", "A1"));
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor().addService(service).build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        stub = SeatServiceGrpc.newBlockingStub(channel);
    }

    @AfterEach void stopGrpc() {
        if (channel != null) channel.shutdownNow();
        if (server != null) server.shutdownNow();
    }

    @Test void holdsConfirmsAndRejectsReleaseOfSoldSeat() {
        stub.holdSeat(hold("r-1"));
        assertEquals(SeatState.Status.HELD, snapshot().get(0).getStatus());
        assertEquals(io.grpc.Status.Code.FAILED_PRECONDITION,
                assertThrows(io.grpc.StatusRuntimeException.class, () -> stub.holdSeat(hold("r-2"))).getStatus().getCode());
        assertEquals(SeatState.Status.SOLD, stub.confirmSeat(token("r-1")).getStatus());
        assertEquals(io.grpc.Status.Code.FAILED_PRECONDITION,
                assertThrows(io.grpc.StatusRuntimeException.class, () -> stub.releaseSeat(token("r-1"))).getStatus().getCode());
    }

    @Test void releasesSeatAndAllowsAnotherReservationToHoldIt() {
        stub.holdSeat(hold("r-1"));
        assertEquals(SeatState.Status.AVAILABLE, stub.releaseSeat(token("r-1")).getStatus());
        assertEquals("r-2", stub.holdSeat(hold("r-2")).getReservationId());
    }

    @Test void twoConcurrentHoldsHaveExactlyOneWinner() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        try {
            List<java.util.concurrent.Future<Boolean>> attempts = List.of("r-a", "r-b").stream().map(id -> pool.submit(() -> {
                gate.await();
                try { stub.holdSeat(hold(id)); return true; }
                catch (io.grpc.StatusRuntimeException expectedConflict) { return false; }
            })).toList();
            gate.countDown();
            assertEquals(1, attempts.stream().filter(f -> {
                try { return f.get(5, TimeUnit.SECONDS); } catch (Exception e) { throw new AssertionError(e); }
            }).count());
        } finally { pool.shutdownNow(); }
    }

    @Test void reportsInvalidAndMissingSeatWithGrpcStatuses() {
        var invalid = assertThrows(io.grpc.StatusRuntimeException.class,
                () -> stub.holdSeat(HoldSeatRequest.newBuilder().setScreeningId("screening-1").build()));
        assertEquals(io.grpc.Status.Code.INVALID_ARGUMENT, invalid.getStatus().getCode());
        var missing = assertThrows(io.grpc.StatusRuntimeException.class,
                () -> stub.holdSeat(HoldSeatRequest.newBuilder().setScreeningId("screening-1").setSeatLabel("Z9").setReservationId("r").build()));
        assertEquals(io.grpc.Status.Code.NOT_FOUND, missing.getStatus().getCode());
    }

    @Test void streamSeatsEmitsAvailabilitySnapshot() {
        stub.holdSeat(hold("r-1"));
        List<SeatState> states = new ArrayList<>();
        stub.streamSeats(ScreeningRequest.newBuilder().setScreeningId("screening-1").build()).forEachRemaining(states::add);
        assertEquals(1, states.size());
        assertEquals("A1", states.get(0).getSeatLabel());
        assertEquals(SeatState.Status.HELD, states.get(0).getStatus());
    }

    @Test void watchSeatsEmitsInitialAndUpdatedAvailability() throws Exception {
        CountDownLatch initial = new CountDownLatch(1);
        CountDownLatch updated = new CountDownLatch(1);
        List<SeatState> states = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.concurrent.atomic.AtomicReference<Throwable> streamError = new java.util.concurrent.atomic.AtomicReference<>();
        ClientCallStreamObserver<ScreeningRequest>[] call = new ClientCallStreamObserver[1];
        SeatServiceGrpc.newStub(channel).watchSeats(
                ScreeningRequest.newBuilder().setScreeningId("screening-1").build(),
                new ClientResponseObserver<ScreeningRequest, SeatState>() {
                    @Override public void beforeStart(ClientCallStreamObserver<ScreeningRequest> requestStream) {
                        call[0] = requestStream;
                        requestStream.disableAutoRequestWithInitial(1);
                    }
                    @Override public void onNext(SeatState value) {
                        states.add(value);
                        if (states.size() == 1) initial.countDown();
                        else updated.countDown();
                        call[0].request(1);
                    }
                    @Override public void onError(Throwable error) { streamError.set(error); initial.countDown(); updated.countDown(); }
                    @Override public void onCompleted() { }
                });
        try {
            assertTrue(initial.await(5, TimeUnit.SECONDS), "watch should send its initial snapshot; error=" + streamError.get());
            stub.holdSeat(hold("r-1"));
            assertTrue(updated.await(2, TimeUnit.SECONDS), "watch should send the changed seat state; error=" + streamError.get());
            assertEquals(SeatState.Status.AVAILABLE, states.get(0).getStatus());
            assertEquals(SeatState.Status.HELD, states.get(1).getStatus());
        } finally { if (call[0] != null) call[0].cancel("test complete", null); }
    }

    private List<SeatState> snapshot() {
        List<SeatState> result = new ArrayList<>();
        stub.streamSeats(ScreeningRequest.newBuilder().setScreeningId("screening-1").build()).forEachRemaining(result::add);
        return result;
    }
    private HoldSeatRequest hold(String id) {
        return HoldSeatRequest.newBuilder().setScreeningId("screening-1").setSeatLabel("A1").setReservationId(id).build();
    }
    private SeatTokenRequest token(String id) {
        return SeatTokenRequest.newBuilder().setScreeningId("screening-1").setSeatLabel("A1").setReservationId(id).build();
    }
}
