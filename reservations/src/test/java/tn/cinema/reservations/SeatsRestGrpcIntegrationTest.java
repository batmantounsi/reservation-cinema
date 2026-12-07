package tn.cinema.reservations;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tn.cinema.seats.proto.ScreeningRequest;
import tn.cinema.seats.proto.SeatServiceGrpc;
import tn.cinema.seats.proto.SeatState;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:reservations-seats-endpoint;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "services.seats.deadline=2s"
})
@AutoConfigureMockMvc
class SeatsRestGrpcIntegrationTest {
    private static final TestSeatService SEATS = new TestSeatService();
    private static final Server GRPC_SERVER = startGrpcServer();

    @Autowired MockMvc mockMvc;

    @DynamicPropertySource
    static void grpcProperties(DynamicPropertyRegistry registry) {
        registry.add("services.seats.host", () -> "127.0.0.1");
        registry.add("services.seats.port", GRPC_SERVER::getPort);
    }

    @BeforeEach
    void resetGrpcService() {
        SEATS.reset();
    }

    @AfterAll
    static void stopGrpcServer() {
        GRPC_SERVER.shutdownNow();
    }

    @Test
    void returnsSeatInformationReceivedFromGrpc() throws Exception {
        mockMvc.perform(get("/api/v1/screenings/screening-1/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].screeningId").value("screening-1"))
                .andExpect(jsonPath("$[0].seatLabel").value("A1"))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$[1].seatLabel").value("A2"))
                .andExpect(jsonPath("$[1].status").value("HELD"));
        assertEquals(1, SEATS.calls.get());
    }

    @Test
    void returnsNotFoundWhenGrpcHasNoSeatRows() throws Exception {
        mockMvc.perform(get("/api/v1/screenings/empty/seats"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Screening seats not found"));
    }

    @Test
    void mapsUnknownScreeningFromGrpcToNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/screenings/missing/seats"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Screening seats not found"));
    }

    @Test
    void mapsUnavailableGrpcServiceWithoutLeakingRemoteDetails() throws Exception {
        SEATS.failure.set(Status.UNAVAILABLE);

        mockMvc.perform(get("/api/v1/screenings/screening-1/seats"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("Seats service is unavailable"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private-service-detail"))));
    }

    @Test
    void mapsGrpcDeadlineExceededToGatewayTimeout() throws Exception {
        SEATS.delayMillis.set(3500);

        mockMvc.perform(get("/api/v1/screenings/screening-1/seats"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.error").value("Seats service request timed out"));
    }

    @Test
    void mapsInvalidGrpcArgumentToBadRequest() throws Exception {
        SEATS.failure.set(Status.INVALID_ARGUMENT);

        mockMvc.perform(get("/api/v1/screenings/screening-1/seats"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid screening identifier"));
    }

    @Test
    void validatesBlankScreeningIdentifierBeforeMakingGrpcCall() throws Exception {
        mockMvc.perform(get(URI.create("http://localhost/api/v1/screenings/%20/seats")))
                .andExpect(status().isBadRequest());
        assertEquals(0, SEATS.calls.get());
    }

    private static Server startGrpcServer() {
        try {
            return ServerBuilder.forPort(0).addService(SEATS).build().start();
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static final class TestSeatService extends SeatServiceGrpc.SeatServiceImplBase {
        private final AtomicInteger calls = new AtomicInteger();
        private final AtomicLong delayMillis = new AtomicLong();
        private final AtomicReference<Status> failure = new AtomicReference<>();

        void reset() {
            calls.set(0);
            delayMillis.set(0);
            failure.set(null);
        }

        @Override
        public void streamSeats(ScreeningRequest request, StreamObserver<SeatState> observer) {
            calls.incrementAndGet();
            if ("missing".equals(request.getScreeningId())) {
                observer.onError(Status.NOT_FOUND.withDescription("private-service-detail").asRuntimeException());
                return;
            }
            Status configuredFailure = failure.get();
            if (configuredFailure != null) {
                observer.onError(configuredFailure.withDescription("private-service-detail").asRuntimeException());
                return;
            }
            long delay = delayMillis.get();
            if (delay > 0) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    observer.onError(Status.CANCELLED.asRuntimeException());
                    return;
                }
            }
            if ("empty".equals(request.getScreeningId())) {
                observer.onCompleted();
                return;
            }
            observer.onNext(SeatState.newBuilder().setScreeningId(request.getScreeningId())
                    .setSeatLabel("A1").setStatus(SeatState.Status.AVAILABLE).build());
            observer.onNext(SeatState.newBuilder().setScreeningId(request.getScreeningId())
                    .setSeatLabel("A2").setStatus(SeatState.Status.HELD).build());
            observer.onCompleted();
        }
    }
}
