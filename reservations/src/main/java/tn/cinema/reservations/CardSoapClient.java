package tn.cinema.reservations;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.core.SoapActionCallback;
import org.springframework.xml.transform.StringSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringWriter;
import java.math.BigDecimal;

@Component
public class CardSoapClient {
    private static final String NS="https://cinema.tn/cards/v1";
    private final WebServiceTemplate template=new WebServiceTemplate();
    private final String url;
    public CardSoapClient(@Value("${services.cards.url:http://cards:8083/ws}") String url) { this.url=url; }
    public void debit(String card, String reservation, BigDecimal amount) {
        String xml="<c:debitRequest xmlns:c=\""+NS+"\"><c:cardId>"+escape(card)+"</c:cardId><c:reservationId>"+escape(reservation)+"</c:reservationId><c:amount>"+amount.toPlainString()+"</c:amount></c:debitRequest>";
        StringWriter out=new StringWriter(); template.sendSourceAndReceiveToResult(url,new StringSource(xml),new StreamResult(out));
    }
    private static String escape(String s) { return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;"); }
}
