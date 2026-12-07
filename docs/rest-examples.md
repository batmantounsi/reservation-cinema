# Exemples REST

La passerelle écoute par défaut sur `http://localhost:8080` et transmet `/api/v1/**` à `reservations`. La documentation OpenAPI est fournie dans [`openapi.yaml`](openapi.yaml); Springdoc expose aussi `/v3/api-docs` et `/swagger-ui/index.html` sur la passerelle lorsque l'application reservations est accessible.

## Créer une réservation

Le montant n'est pas envoyé par le client REST : le service utilise `booking.ticket-price` (10.00 par défaut). Le service crée un identifiant et le réutilise comme identifiant de réservation et clé d'idempotence SOAP.

```sh
curl -i -X POST http://localhost:8080/api/v1/reservations \
  -H 'Content-Type: application/json' \
  -d '{"screeningId":"screening-2026-12-10-20h","seatLabel":"A12","cardId":"card-1001"}'
```

Réponse `201 Created` (valeurs illustratives) :

```json
{
  "id": "12bfb083-9e27-4c01-9b4b-1ce1a9ce68e7",
  "screeningId": "screening-2026-12-10-20h",
  "seatLabel": "A12",
  "cardId": "card-1001",
  "amount": 10.00,
  "createdAt": "2026-12-07T14:00:00Z",
  "status": "CONFIRMED"
}
```

La création échoue avant toute réservation persistée si le blocage gRPC du siège échoue. Le siège est libéré lorsque le débit SOAP est refusé. Un échec de confirmation après paiement renvoie `503` et conserve l'état `PAYMENT_REQUIRES_RECONCILIATION` pour signaler la réconciliation nécessaire.

## Consulter une réservation

```sh
curl -i http://localhost:8080/api/v1/reservations/12bfb083-9e27-4c01-9b4b-1ce1a9ce68e7
```

Réponse `200 OK` : même structure JSON que la réponse de création. Un identifiant absent renvoie `404` avec `{"timestamp":"…","status":404,"error":"Reservation not found"}`.

## Consulter les sièges d'une séance

```sh
curl -i http://localhost:8080/api/v1/screenings/screening-2026-12-10-20h/seats
```

Réponse `200 OK` :

```json
[
  {"screeningId":"screening-2026-12-10-20h","seatLabel":"A12","status":"AVAILABLE"},
  {"screeningId":"screening-2026-12-10-20h","seatLabel":"A13","status":"HELD"}
]
```

Codes exposés : `400` identifiant vide/invalide, `404` aucune donnée de siège, `409` conflit, `503` service gRPC indisponible, `504` deadline dépassée, `502` autre erreur amont. Les réponses d'erreur utilisent les champs `timestamp`, `status`, `error` (et `details` pour les erreurs de validation).

La création peut également renvoyer `400` pour les champs obligatoires manquants, `404` ou `409` lorsque le service seats refuse le siège, `402` lorsque le débit est refusé, et `503` si le service seats est indisponible ou si la confirmation échoue après le paiement.
