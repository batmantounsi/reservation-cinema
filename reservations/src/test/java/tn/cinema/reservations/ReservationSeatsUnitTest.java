package tn.cinema.reservations;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tn.cinema.seats.proto.SeatState;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReservationSeatsUnitTest {
    @Mock ReservationRepository repository;
    @Mock SeatClient seats;
    @Mock CardSoapClient cards;

    @Test
    void mapsGrpcSeatStatesToRestResponse() {
        when(seats.streamSeats("screening-1")).thenReturn(List.of(
                state("screening-1", "A1", SeatState.Status.AVAILABLE),
                state("screening-1", "A2", SeatState.Status.SOLD)));
        ReservationController controller = controller();

        var response = controller.seats("screening-1");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(2, response.getBody().size());
        assertEquals(new ReservationController.ScreeningSeatResponse("screening-1", "A1", "AVAILABLE"), response.getBody().get(0));
        assertEquals(new ReservationController.ScreeningSeatResponse("screening-1", "A2", "SOLD"), response.getBody().get(1));
        verify(seats).streamSeats("screening-1");
    }

    @Test
    void returnsNotFoundWhenGrpcHasNoSeatData() {
        when(seats.streamSeats("screening-empty")).thenReturn(List.of());

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller().seats("screening-empty"));

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
    }

    @Test
    void rejectsBlankScreeningIdentifierBeforeCallingGrpc() {
        ReservationController controller = controller();

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller.seats("  "));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
    }

    @Test
    void mapsGrpcDeadlineToGatewayTimeout() {
        when(seats.streamSeats("screening-1")).thenThrow(new StatusRuntimeException(Status.DEADLINE_EXCEEDED));

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller().seats("screening-1"));

        assertEquals(HttpStatus.GATEWAY_TIMEOUT, failure.getStatusCode());
    }

    @Test
    void mapsGrpcNotFoundToHttpNotFound() {
        when(seats.streamSeats("missing")).thenThrow(new StatusRuntimeException(Status.NOT_FOUND));

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller().seats("missing"));

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
    }

    private ReservationController controller() {
        return new ReservationController(repository, seats, cards, new BigDecimal("10.00"));
    }

    private static SeatState state(String screening, String label, SeatState.Status status) {
        return SeatState.newBuilder().setScreeningId(screening).setSeatLabel(label).setStatus(status).build();
    }
}
