package tn.cinema.cards;

import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Element;
import org.w3c.dom.Document;
import javax.xml.parsers.DocumentBuilderFactory;
import java.math.BigDecimal;

@Endpoint
public class CardEndpoint {
    static final String NAMESPACE = "https://cinema.tn/cards/v1";
    private final CardRepository cards;
    private final DebitRepository debits;

    public CardEndpoint(CardRepository cards, DebitRepository debits) {
        this.cards = cards;
        this.debits = debits;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "getBalanceRequest")
    @ResponsePayload
    public Element balance(@RequestPayload Element request) {
        Card card = cards.findById(value(request, "cardId")).orElseThrow(CardNotFoundException::new);
        return response("getBalanceResponse", "balance", card.getBalance().toPlainString());
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "debitRequest")
    @ResponsePayload
    @Transactional
    public Element debit(@RequestPayload Element request) {
        String cardId = value(request, "cardId");
        String reservationId = value(request, "reservationId");
        BigDecimal amount;
        try { amount = new BigDecimal(value(request, "amount")); }
        catch (NumberFormatException ex) { throw new IllegalArgumentException("Invalid amount"); }
        if (amount.signum() <= 0) throw new IllegalArgumentException("Amount must be positive");
        Debit previous = debits.findById(reservationId).orElse(null);
        if (previous != null) return replay(previous, cardId, amount);
        Card card = cards.findById(cardId).orElseThrow(CardNotFoundException::new);
        previous = debits.findById(reservationId).orElse(null);
        if (previous != null) return replay(previous, cardId, amount);
        if (card.getBalance().compareTo(amount) < 0) throw new InsufficientBalanceException();
        card.debit(amount);
        debits.save(new Debit(reservationId, cardId, amount, card.getBalance()));
        return response("debitResponse", "transactionId", reservationId, "balance", card.getBalance().toPlainString());
    }

    private static Element replay(Debit previous, String cardId, BigDecimal amount) {
        if (!previous.getCardId().equals(cardId) || previous.getAmount().compareTo(amount) != 0)
            throw new IllegalArgumentException("Idempotency key reused with different details");
        return response("debitResponse", "transactionId", previous.getReservationId(), "balance", previous.getBalanceAfter().toPlainString());
    }

    private static String value(Element request, String name) {
        var nodes = request.getElementsByTagNameNS(NAMESPACE, name);
        if (nodes.getLength() == 0 || nodes.item(0).getTextContent().isBlank()) throw new IllegalArgumentException("Missing " + name);
        return nodes.item(0).getTextContent().trim();
    }

    private static Element response(String root, String... fields) {
        try {
            Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
            Element response = document.createElementNS(NAMESPACE, "cards:" + root);
            document.appendChild(response);
            for (int i = 0; i < fields.length; i += 2) {
                Element field = document.createElementNS(NAMESPACE, "cards:" + fields[i]);
                field.setTextContent(fields[i + 1]); response.appendChild(field);
            }
            return response;
        } catch (Exception e) { throw new IllegalStateException("Cannot create SOAP response", e); }
    }
}
