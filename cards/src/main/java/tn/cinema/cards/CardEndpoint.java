package tn.cinema.cards;

import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;
import org.w3c.dom.Element;

@Endpoint
public class CardEndpoint {
    static final String NAMESPACE = "https://cinema.tn/cards/v1";

    @PayloadRoot(namespace = NAMESPACE, localPart = "getBalanceRequest")
    @ResponsePayload
    public Element balance(@RequestPayload Element request) {
        throw new UnsupportedOperationException("Implement card balance lookup");
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "debitRequest")
    @ResponsePayload
    public Element debit(@RequestPayload Element request) {
        throw new UnsupportedOperationException("Implement idempotent card debit");
    }
}
