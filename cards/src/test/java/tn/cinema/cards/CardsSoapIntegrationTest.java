package tn.cinema.cards;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:cards-soap-integration;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class CardsSoapIntegrationTest {
    @LocalServerPort int port;
    @Autowired TestRestTemplate http;
    @Autowired CardRepository cards;
    @Autowired DebitRepository debits;

    @BeforeEach
    void resetDatabase() {
        debits.deleteAll();
        cards.deleteAll();
        cards.save(new Card("card-1", new BigDecimal("100.00")));
        cards.save(new Card("card-2", new BigDecimal("40.00")));
    }

    @Test
    void getBalanceReturnsCurrentBalanceOverSoap() {
        ResponseEntity<String> response = post(soap("getBalanceRequest", "<cards:cardId>card-1</cards:cardId>"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().contains("<cards:balance>100.00</cards:balance>"));
    }

    @Test
    void getBalanceForMissingCardReturnsBusinessSoapFault() {
        ResponseEntity<String> response = post(soap("getBalanceRequest", "<cards:cardId>missing</cards:cardId>"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertTrue(response.getBody().contains("Card not found"));
        assertTrue(response.getBody().contains("Client"));
    }

    @Test
    void successfulDebitUpdatesBalanceAndPersistsDebit() {
        ResponseEntity<String> response = post(debit("card-1", "reservation-success", "12.50"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().contains("<cards:transactionId>reservation-success</cards:transactionId>"));
        assertTrue(response.getBody().contains("<cards:balance>87.50</cards:balance>"));
        assertEquals(new BigDecimal("87.50"), cards.findById("card-1").orElseThrow().getBalance());
        assertEquals(1, debits.count());
        Debit saved = debits.findById("reservation-success").orElseThrow();
        assertEquals(new BigDecimal("12.50"), saved.getAmount());
        assertEquals(new BigDecimal("87.50"), saved.getBalanceAfter());
    }

    @Test
    void insufficientBalanceReturnsBusinessSoapFaultAndPersistsNothing() {
        ResponseEntity<String> response = post(debit("card-2", "reservation-insufficient", "50.00"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertTrue(response.getBody().contains("Insufficient balance"));
        assertTrue(response.getBody().contains("Client"));
        assertEquals(new BigDecimal("40.00"), cards.findById("card-2").orElseThrow().getBalance());
        assertEquals(0, debits.count());
    }

    @Test
    void invalidAmountReturnsBusinessSoapFault() {
        ResponseEntity<String> response = post(debit("card-1", "reservation-invalid", "not-a-number"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertTrue(response.getBody().contains("Invalid request"));
        assertTrue(response.getBody().contains("Client"));
        assertEquals(new BigDecimal("100.00"), cards.findById("card-1").orElseThrow().getBalance());
        assertEquals(0, debits.count());
    }

    @Test
    void zeroAmountReturnsBusinessSoapFault() {
        ResponseEntity<String> response = post(debit("card-1", "reservation-zero", "0.00"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertTrue(response.getBody().contains("Invalid request"));
        assertEquals(0, debits.count());
    }

    @Test
    void sameIdempotencyKeyAndParametersReturnOriginalResultWithoutSecondDebit() {
        String request = debit("card-1", "reservation-idempotent", "12.50");
        ResponseEntity<String> first = post(request);
        ResponseEntity<String> second = post(request);

        assertEquals(HttpStatus.OK, first.getStatusCode());
        assertEquals(HttpStatus.OK, second.getStatusCode());
        assertTrue(first.getBody().contains("<cards:balance>87.50</cards:balance>"));
        assertTrue(second.getBody().contains("<cards:balance>87.50</cards:balance>"));
        assertEquals(1, debits.count());
        assertEquals(new BigDecimal("87.50"), cards.findById("card-1").orElseThrow().getBalance());
    }

    @Test
    void sameIdempotencyKeyWithDifferentAmountReturnsFault() {
        post(debit("card-1", "reservation-conflict", "12.50"));

        ResponseEntity<String> response = post(debit("card-1", "reservation-conflict", "13.00"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertTrue(response.getBody().contains("Invalid request"));
        assertEquals(1, debits.count());
        assertEquals(new BigDecimal("87.50"), cards.findById("card-1").orElseThrow().getBalance());
    }

    @Test
    void sameIdempotencyKeyWithDifferentCardReturnsFault() {
        post(debit("card-1", "reservation-card-conflict", "12.50"));

        ResponseEntity<String> response = post(debit("card-2", "reservation-card-conflict", "12.50"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertTrue(response.getBody().contains("Invalid request"));
        assertEquals(new BigDecimal("87.50"), cards.findById("card-1").orElseThrow().getBalance());
        assertEquals(new BigDecimal("40.00"), cards.findById("card-2").orElseThrow().getBalance());
        assertEquals(1, debits.count());
    }

    @Test
    void concurrentRequestsWithSameIdempotencyKeyProduceOneDebitAndSameResult() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        String request = debit("card-1", "reservation-concurrent", "12.50");
        try {
            Future<ResponseEntity<String>> first = executor.submit(() -> concurrentPost(request, ready, start));
            Future<ResponseEntity<String>> second = executor.submit(() -> concurrentPost(request, ready, start));
            ready.await();
            start.countDown();
            ResponseEntity<String> firstResponse = first.get();
            ResponseEntity<String> secondResponse = second.get();

            assertEquals(HttpStatus.OK, firstResponse.getStatusCode());
            assertEquals(HttpStatus.OK, secondResponse.getStatusCode());
            assertTrue(firstResponse.getBody().contains("<cards:balance>87.50</cards:balance>"));
            assertTrue(secondResponse.getBody().contains("<cards:balance>87.50</cards:balance>"));
            assertEquals(1, debits.count());
            assertEquals(new BigDecimal("87.50"), cards.findById("card-1").orElseThrow().getBalance());
        } finally {
            executor.shutdownNow();
        }
    }

    private ResponseEntity<String> post(String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_XML);
        headers.add("SOAPAction", "\"\"");
        return http.postForEntity("http://localhost:" + port + "/ws", new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<String> concurrentPost(String body, CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        start.await();
        return post(body);
    }

    private static String debit(String cardId, String reservationId, String amount) {
        return soap("debitRequest", "<cards:cardId>" + cardId + "</cards:cardId>"
                + "<cards:reservationId>" + reservationId + "</cards:reservationId>"
                + "<cards:amount>" + amount + "</cards:amount>");
    }

    private static String soap(String operation, String fields) {
        return "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" xmlns:cards=\""
                + CardEndpoint.NAMESPACE + "\"><soapenv:Header/><soapenv:Body><cards:" + operation + ">"
                + fields + "</cards:" + operation + "></soapenv:Body></soapenv:Envelope>";
    }
}
