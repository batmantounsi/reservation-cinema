# Réservation de places de cinéma

Projet SOA réalisé par **Mohamed Aziz Battikh** et **Souma Zayati**.

L'application permet de consulter les places d'une séance et de réserver un siège après paiement par carte. Elle illustre une architecture distribuée avec une API REST, un service gRPC et un service SOAP, orchestrés par une gateway et démarrés avec Docker Compose.

## Architecture et choix des protocoles

```text
Navigateur / client HTTP
          |
          | REST
          v
     API Gateway :8080
          |
          | REST / HTTP
          v
 Service reservations :8081 ---- H2 (réservations)
          |                 \
          | gRPC              \ SOAP 1.1
          v                    v
    Service seats :9090   Service cards :8083
          |                    |
       H2 (sièges)         H2 (cartes)
```

| Composant | Interface | Responsabilité et choix |
|---|---|---|
| Gateway | REST, port `8080` | Point d'entrée des clients web et HTTP; transmet les routes `/api/v1/**` au service reservations et sert l'interface web. |
| Reservations | REST, port interne `8081` | Crée et consulte les réservations, orchestre le blocage du siège et le paiement, puis confirme ou libère le siège selon le résultat. |
| Seats | gRPC, port `9090` | Gère l'état des sièges. gRPC convient aux échanges internes et fournit des RPC de consultation en flux (`StreamSeats`, `WatchSeats`). |
| Cards | SOAP 1.1, port `8083` | Consulte le solde et débite une carte avec une clé d'idempotence. SOAP et ses contrats XSD/WSDL représentent l'intégration avec un système de paiement partenaire. |

Chaque service métier possède son propre stockage H2. La gateway et les services communiquent sur le réseau Docker Compose; les données sont conservées dans des volumes nommés.

## Prérequis

- Docker Desktop avec Docker Compose v2 pour lancer l'application complète.
- Java 17, Spring Boot 3.3.13 et Maven 3.9 ou plus récents pour compiler et exécuter les tests localement.
- `curl` pour les exemples REST/SOAP et `grpcurl` pour l'exemple gRPC.

## Démarrer l'application

Depuis la racine du dépôt :

```sh
docker compose up
```

Compose construit les images si nécessaire, démarre les quatre services et attend que leurs contrôles de santé soient prêts. Pour lancer en arrière-plan :

```sh
docker compose up -d --build
docker compose ps
```

Arrêter les services en conservant les données :

```sh
docker compose down
```

Pour effacer également les bases H2 et repartir avec les données de démonstration initiales :

```sh
docker compose down -v
docker compose up --build
```

## Interface web et données de démonstration

- Accueil : [http://localhost:8080/](http://localhost:8080/)
- Réservation : [http://localhost:8080/booking.html](http://localhost:8080/booking.html)

Compose active le profil `demo` pour les services seats et cards. Au premier démarrage, celui-ci ajoute la séance `demo-screening` avec 100 sièges (A1 à J10), la carte `card-demo` avec un solde de `100.00` et `card-low` avec `5.00`. Les données déjà présentes ne sont pas réinitialisées au redémarrage; les volumes persistent jusqu'à leur suppression avec `docker compose down -v`.

Le prix du billet est défini par la propriété Spring `booking.ticket-price` et vaut `10.00` par défaut. Il ne figure pas dans la requête REST. La carte `card-low` permet de montrer un paiement refusé et la libération du siège.

## Ports et URL

| Service | Port dans Compose | Accès depuis l'hôte |
|---|---:|---|
| Gateway et site web | `8080` | `http://localhost:8080` |
| Reservations REST | `8081` | Interne au réseau Compose |
| Seats HTTP / Actuator | `8082` | Interne au réseau Compose |
| Seats gRPC | `9090` | `localhost:9090` |
| Cards SOAP / Actuator | `8083` | `http://localhost:8083` |

La santé des services est disponible sur `/actuator/health` à l'intérieur du réseau Compose. Les noms d'hôtes internes sont les noms des services (`reservations`, `seats`, `cards`).

## API et exemples d'appels

### REST

La spécification OpenAPI est dans [`docs/openapi.yaml`](docs/openapi.yaml) et est servie à [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs). Les exemples REST détaillés sont dans [`docs/rest-examples.md`](docs/rest-examples.md).

Consulter les places d'une séance :

```sh
curl http://localhost:8080/api/v1/screenings/demo-screening/seats
```

Créer une réservation pour un siège disponible :

```sh
curl -i -X POST http://localhost:8080/api/v1/reservations \
  -H 'Content-Type: application/json' \
  -d '{"screeningId":"demo-screening","seatLabel":"A1","cardId":"card-demo"}'
```

La création renvoie `201 Created` si le siège est confirmé. Une place déjà réservée produit un conflit `409`; un paiement refusé renvoie `402` et libère la place. Le montant est déterminé par la configuration du service, pas par le client REST.

### gRPC

Le contrat versionné est [`seats/v1/seats.proto`](seats/src/main/proto/seats/v1/seats.proto). Avec `grpcurl` installé, consulter le snapshot des places :

```sh
grpcurl -plaintext \
  -import-path seats/src/main/proto \
  -proto seats/v1/seats.proto \
  -d '{"screeningId":"demo-screening"}' \
  localhost:9090 cinema.seats.v1.SeatService/StreamSeats
```

Les autres RPC permettent de bloquer, confirmer et libérer un siège, ou de suivre les changements avec `WatchSeats`. Voir [`docs/grpc-examples.md`](docs/grpc-examples.md) pour les appels et statuts gRPC.

### SOAP

Le contrat XSD est [`cards.xsd`](cards/src/main/resources/cards.xsd); le WSDL généré est [`cards.wsdl`](cards/contracts/cards.wsdl). Le endpoint est `http://localhost:8083/ws`; le WSDL est disponible à [http://localhost:8083/ws/cards.wsdl](http://localhost:8083/ws/cards.wsdl).

Exemple SOAP 1.1 pour consulter le solde de `card-demo` :

```sh
curl -X POST http://localhost:8083/ws \
  -H 'Content-Type: text/xml; charset=utf-8' \
  -H 'SOAPAction: ""' \
  --data-binary '<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:cards="https://cinema.tn/cards/v1"><soapenv:Header/><soapenv:Body><cards:getBalanceRequest><cards:cardId>card-demo</cards:cardId></cards:getBalanceRequest></soapenv:Body></soapenv:Envelope>'
```

Le service SOAP fournit aussi l'opération `debit`. Les requêtes complètes et exemples de SOAP Fault sont dans [`docs/soap-examples.md`](docs/soap-examples.md).

## Compiler et tester

Compiler tous les modules et exécuter les tests automatisés :

```sh
mvn clean test
```

Créer les archives exécutables :

```sh
mvn clean package
```

Pour utiliser le profil de démonstration lors d'un lancement local, définissez `SPRING_PROFILES_ACTIVE=demo` pour les services `seats` et `cards`. Les commandes et scénarios manuels REST, gRPC et SOAP sont détaillés dans le dossier [`docs`](docs/).

## Contrats du projet

- REST / OpenAPI : [`docs/openapi.yaml`](docs/openapi.yaml)
- gRPC / Protocol Buffers : [`seats/src/main/proto/seats/v1/seats.proto`](seats/src/main/proto/seats/v1/seats.proto)
- SOAP / XSD : [`cards/src/main/resources/cards.xsd`](cards/src/main/resources/cards.xsd)
- SOAP / WSDL : [`cards/contracts/cards.wsdl`](cards/contracts/cards.wsdl)
