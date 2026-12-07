# Exemples SOAP — service cards

Le contrat est [`cards.xsd`](../cards/src/main/resources/cards.xsd) et le WSDL [`cards.wsdl`](../cards/contracts/cards.wsdl). Le namespace est `https://cinema.tn/cards/v1`, SOAP 1.1, endpoint Docker `http://localhost:8083/ws`. Avec Docker Compose, l'adresse interne du service est `http://cards:8083/ws`; le WSDL est servi à `http://localhost:8083/ws/cards.wsdl`.

## getBalance

Consulte le solde actuel associé à `cardId`.

```sh
curl -i http://localhost:8083/ws \
  -H 'Content-Type: text/xml; charset=utf-8' \
  -H 'SOAPAction: ""' \
  --data-binary @- <<'XML'
<?xml version="1.0" encoding="UTF-8"?>
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:cards="https://cinema.tn/cards/v1">
  <soapenv:Header/>
  <soapenv:Body>
    <cards:getBalanceRequest><cards:cardId>card-1001</cards:cardId></cards:getBalanceRequest>
  </soapenv:Body>
</soapenv:Envelope>
XML
```

Réponse représentative :

```xml
<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
  <soap:Body>
    <cards:getBalanceResponse xmlns:cards="https://cinema.tn/cards/v1"><cards:balance>50.00</cards:balance></cards:getBalanceResponse>
  </soap:Body>
</soap:Envelope>
```

## debit

Débite un montant positif. `reservationId` est la clé d'idempotence : répétée avec la même carte et le même montant, la réponse initiale est rejouée; réutilisée avec des paramètres différents, la requête est rejetée.

```sh
curl -i http://localhost:8083/ws \
  -H 'Content-Type: text/xml; charset=utf-8' \
  -H 'SOAPAction: ""' \
  --data-binary @- <<'XML'
<?xml version="1.0" encoding="UTF-8"?>
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:cards="https://cinema.tn/cards/v1">
  <soapenv:Header/>
  <soapenv:Body>
    <cards:debitRequest>
      <cards:cardId>card-1001</cards:cardId>
      <cards:reservationId>res-123</cards:reservationId>
      <cards:amount>10.00</cards:amount>
    </cards:debitRequest>
  </soapenv:Body>
</soapenv:Envelope>
XML
```

Réponse représentative :

```xml
<soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
  <soap:Body>
    <cards:debitResponse xmlns:cards="https://cinema.tn/cards/v1">
      <cards:transactionId>res-123</cards:transactionId>
      <cards:balance>40.00</cards:balance>
    </cards:debitResponse>
  </soap:Body>
</soap:Envelope>
```

## SOAP Faults métier

Les faults sont des SOAP 1.1 `Client` pour les erreurs de requête/métier; le fault string configuré est stable. La forme habituelle du corps est :

```xml
<soap:Fault xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
  <faultcode>soap:Client</faultcode>
  <faultstring>Card not found</faultstring>
</soap:Fault>
```

| Situation | `faultcode` | `faultstring` |
|---|---|---|
| Carte inexistante | `soap:Client` | `Card not found` |
| Solde insuffisant | `soap:Client` | `Insufficient balance` |
| Identifiant ou champ manquant, montant invalide/non positif, clé réutilisée avec des détails différents | `soap:Client` | `Invalid request` |
| Erreur non classée par la configuration | `soap:Server` | Fault serveur générique |

Le WSDL/XSD ne déclarent pas d'éléments dédiés aux faults métier; les erreurs ci-dessus sont exposées par le résolveur Spring-WS.
