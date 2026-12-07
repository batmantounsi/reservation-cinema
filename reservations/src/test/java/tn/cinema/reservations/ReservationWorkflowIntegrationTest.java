package tn.cinema.reservations;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:workflow;DB_CLOSE_DELAY=-1","services.seats.host=localhost","services.seats.port=1"})
@AutoConfigureMockMvc
class ReservationWorkflowIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ReservationRepository repository;
    @MockBean SeatClient seats;
    @MockBean CardSoapClient cards;

    @BeforeEach void resetState() { repository.deleteAll(); reset(seats, cards); }
    private String payload() { return "{\"screeningId\":\"show-1\",\"seatLabel\":\"F8\",\"cardId\":\"card-1\"}"; }
    private org.springframework.test.web.servlet.ResultActions book() throws Exception {
        return mvc.perform(post("/api/v1/reservations").contentType(MediaType.APPLICATION_JSON).content(payload()));
    }

    @Test void successfulBookingHoldsChargesAndConfirms() throws Exception {
        book().andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        Reservation saved = repository.findAll().get(0);
        verify(seats).hold("show-1", "F8", saved.getId());
        verify(cards).debit("card-1", saved.getId(), new java.math.BigDecimal("10.00"));
        verify(seats).confirm("show-1", "F8", saved.getId());
    }

    @Test void occupiedSeatDoesNotChargeCard() throws Exception {
        doThrow(new StatusRuntimeException(Status.ALREADY_EXISTS)).when(seats).hold(anyString(), anyString(), anyString());
        book().andExpect(status().isConflict());
        verifyNoInteractions(cards);
    }

    @Test void declinedPaymentReleasesSeat() throws Exception {
        doThrow(new RuntimeException("declined")).when(cards).debit(anyString(), anyString(), any());
        book().andExpect(status().isPaymentRequired());
        String id = repository.findAll().get(0).getId();
        verify(seats).release("show-1", "F8", id);
        verify(seats, never()).confirm(anyString(), anyString(), anyString());
    }

    @Test void unavailableSeatServiceDoesNotCharge() throws Exception {
        doThrow(new StatusRuntimeException(Status.UNAVAILABLE)).when(seats).hold(anyString(), anyString(), anyString());
        book().andExpect(status().isServiceUnavailable());
        verifyNoInteractions(cards);
    }
}
