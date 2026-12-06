package tn.cinema.cards;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CardEndpointUnitTest {
    @Mock CardRepository cards;
    @Mock DebitRepository debits;
    private CardEndpoint endpoint;

    @BeforeEach
    void setUp() {
        endpoint = new CardEndpoint(cards, debits);
    }

    @Test
    void returnsExistingCardBalance() throws Exception {
        when(cards.findById("card-1")).thenReturn(Optional.of(new Card("card-1", new BigDecimal("50.00"))));

        Element response = endpoint.balance(request("getBalanceRequest", "<cards:cardId>card-1</cards:cardId>"));

        assertEquals("50.00", response.getElementsByTagNameNS(CardEndpoint.NAMESPACE, "balance").item(0).getTextContent());
    }

    @Test
    void rejectsInvalidDebitAmounts() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> endpoint.debit(debitRequest("not-a-number")));
        assertThrows(IllegalArgumentException.class, () -> endpoint.debit(debitRequest("0.00")));
        assertThrows(IllegalArgumentException.class, () -> endpoint.debit(debitRequest("-1.00")));

        verifyNoInteractions(cards, debits);
    }

    @Test
    void rejectsDebitWhenBalanceIsInsufficient() throws Exception {
        when(debits.findById("reservation-1")).thenReturn(Optional.empty());
        when(cards.findById("card-1")).thenReturn(Optional.of(new Card("card-1", new BigDecimal("5.00"))));

        assertThrows(InsufficientBalanceException.class, () -> endpoint.debit(debitRequest("10.00")));

        verify(debits, never()).save(any());
    }

    @Test
    void debitsAndPersistsSuccessfulOperation() throws Exception {
        Card card = new Card("card-1", new BigDecimal("50.00"));
        when(debits.findById("reservation-1")).thenReturn(Optional.empty());
        when(cards.findById("card-1")).thenReturn(Optional.of(card));

        Element response = endpoint.debit(debitRequest("12.50"));

        assertEquals("reservation-1", response.getElementsByTagNameNS(CardEndpoint.NAMESPACE, "transactionId").item(0).getTextContent());
        assertEquals("37.50", response.getElementsByTagNameNS(CardEndpoint.NAMESPACE, "balance").item(0).getTextContent());
        assertEquals(new BigDecimal("37.50"), card.getBalance());
        verify(debits).save(any(Debit.class));
    }

    @Test
    void idempotentReplayReturnsOriginalResultWithoutAnotherDebit() throws Exception {
        when(debits.findById("reservation-1")).thenReturn(Optional.of(
                new Debit("reservation-1", "card-1", new BigDecimal("12.50"), new BigDecimal("37.50"))));

        Element response = endpoint.debit(debitRequest("12.50"));

        assertEquals("37.50", response.getElementsByTagNameNS(CardEndpoint.NAMESPACE, "balance").item(0).getTextContent());
        verifyNoInteractions(cards);
        verify(debits, never()).save(any());
    }

    private static Element debitRequest(String amount) throws Exception {
        return request("debitRequest", "<cards:cardId>card-1</cards:cardId>"
                + "<cards:reservationId>reservation-1</cards:reservationId>"
                + "<cards:amount>" + amount + "</cards:amount>");
    }

    private static Element request(String operation, String fields) throws Exception {
        String xml = "<cards:" + operation + " xmlns:cards=\"" + CardEndpoint.NAMESPACE + "\">" + fields + "</cards:" + operation + ">";
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).getDocumentElement();
    }
}
