# Exemples gRPC — service seats

Le contrat est [`seats/v1/seats.proto`](../seats/src/main/proto/seats/v1/seats.proto), package `cinema.seats.v1`, service `SeatService`. Le serveur écoute sur le port `9090` par défaut. Depuis la racine du dépôt, `grpcurl` peut charger directement le contrat avec `-proto seats/src/main/proto/seats/v1/seats.proto`. Les noms JSON de grpcurl sont en lowerCamelCase, comme indiqué ci-dessous.

```sh
grpcurl -plaintext -import-path seats/src/main/proto -proto seats/v1/seats.proto \
  -d '{"screeningId":"screening-2026-12-10-20h","seatLabel":"A12","reservationId":"res-123"}' \
  localhost:9090 cinema.seats.v1.SeatService/HoldSeat
```

## HoldSeat

Bloque un siège disponible pour un `reservation_id`. Requête protobuf `HoldSeatRequest` : `screening_id`, `seat_label`, `reservation_id`.

```json
{"screeningId":"screening-2026-12-10-20h","seatLabel":"A12","reservationId":"res-123"}
```

Réponse `HoldSeatResponse` :

```json
{"reservationId":"res-123","screeningId":"screening-2026-12-10-20h","seatLabel":"A12"}
```

## ConfirmSeat

Confirme un siège détenu par la même réservation. Requête et réponse `SeatTokenRequest` puis `SeatState`.

```sh
grpcurl -plaintext -import-path seats/src/main/proto -proto seats/v1/seats.proto \
  -d '{"screeningId":"screening-2026-12-10-20h","seatLabel":"A12","reservationId":"res-123"}' \
  localhost:9090 cinema.seats.v1.SeatService/ConfirmSeat
```

Exemple de réponse : `{"screeningId":"screening-2026-12-10-20h","seatLabel":"A12","status":"SOLD"}`.

## ReleaseSeat

Libère le siège détenu par la réservation. Un siège confirmé ne peut pas être libéré par cette opération.

```sh
grpcurl -plaintext -import-path seats/src/main/proto -proto seats/v1/seats.proto \
  -d '{"screeningId":"screening-2026-12-10-20h","seatLabel":"A12","reservationId":"res-123"}' \
  localhost:9090 cinema.seats.v1.SeatService/ReleaseSeat
```

Réponse possible : `{"screeningId":"screening-2026-12-10-20h","seatLabel":"A12","status":"AVAILABLE"}`.

## StreamSeats

Retourne le snapshot courant, trié par libellé, puis termine le flux.

```sh
grpcurl -plaintext -import-path seats/src/main/proto -proto seats/v1/seats.proto \
  -d '{"screeningId":"screening-2026-12-10-20h"}' \
  localhost:9090 cinema.seats.v1.SeatService/StreamSeats
```

Chaque message est un `SeatState`, par exemple `{"screeningId":"screening-2026-12-10-20h","seatLabel":"A12","status":"AVAILABLE"}`.

## WatchSeats

Envoie d'abord un snapshot puis les états modifiés, détectés par interrogation périodique, jusqu'à l'annulation du client. Gardez la commande ouverte et interrompez-la avec `Ctrl+C`.

```sh
grpcurl -plaintext -import-path seats/src/main/proto -proto seats/v1/seats.proto \
  -d '{"screeningId":"screening-2026-12-10-20h"}' \
  localhost:9090 cinema.seats.v1.SeatService/WatchSeats
```

## Statuts gRPC

| Code | Signification selon le service |
|---|---|
| `INVALID_ARGUMENT` | Identifiant, libellé ou réservation obligatoire manquant; séance vide pour les flux. |
| `NOT_FOUND` | Siège de la séance absent pour Hold/Confirm/Release. |
| `FAILED_PRECONDITION` | Conflit de transition : siège déjà bloqué/vendu, blocage expiré, autre réservation propriétaire, siège non bloqué ou libération d'un siège vendu. |
| `INTERNAL` | Erreur interne de mise à jour/lecture ou flux Watch non annulable. |
| `UNAVAILABLE`, `DEADLINE_EXCEEDED` | Indisponibilité ou délai côté transport/client, selon l'appelant. |

Exemple d'erreur grpcurl pour un siège déjà bloqué : `Code: FailedPrecondition`, avec description `Seat is already held`. Les erreurs de concurrence et d'état sont renvoyées par le serveur sous `FAILED_PRECONDITION`.
