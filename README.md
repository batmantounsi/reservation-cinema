# Réservation de places de cinéma

Projet SOA réalisé par Mohamed Aziz Battikh et Souma Zayati.

L'application orchestre une réservation de siège au moyen de trois technologies : REST pour les clients, gRPC pour le service des places et SOAP pour le service des cartes.

## État du projet

- **Gateway** : expose l'API REST sur le port 8080 et transmet les routes `/api/v1/**` au service de réservation.
- **Reservations** : crée et consulte les réservations. Le prix du billet est configurable et vaut 10,00 par défaut. Le parcours de réservation bloque le siège par gRPC, débite la carte par SOAP, puis confirme le siège. Un paiement refusé libère le siège.
- **Seats** : gère les états des sièges dans une base H2. Le service gRPC fournit les opérations de blocage, confirmation, libération, consultation (`StreamSeats`) et suivi (`WatchSeats`).
- **Cards** : expose en SOAP la consultation du solde et le débit idempotent, avec des faults métier pour les cartes inconnues, les soldes insuffisants et les requêtes invalides.
- **Consultation REST des sièges** : `GET /api/v1/screenings/{id}/seats` renvoie les sièges et leur état courant.
- Chaque service métier possède son stockage H2. Docker Compose définit le réseau, les volumes, les contrôles de santé et l'ordre de démarrage.

## Vérification Docker

Le 8 décembre 2026, les quatre images ont été construites et les quatre services ont atteint l'état `healthy`. Les scénarios suivants ont été exécutés via la gateway :

- Deux demandes simultanées pour le même siège : une réponse `201` et une réponse `409`.
- Paiement refusé pour solde insuffisant : réponse `402`, puis siège de nouveau disponible.
- Arrêt temporaire du service seats : la requête REST a expiré avec `504`; après redémarrage, la consultation a répondu `200`.

Les Dockerfiles construisent avec `-DskipTests`. Le démarrage et les scénarios ci-dessus ont été vérifiés, mais la suite Maven n'a pas été relancée après les derniers changements.

Les bases de démonstration utilisées pour cette vérification ont été créées manuellement dans les volumes Docker de cette machine. Elles ne sont pas incluses dans un nouveau clone du dépôt.

## Construire et démarrer

Prérequis : Java 17 et Maven pour construire localement, ou Docker Desktop pour lancer les services.

Construction Maven :

```sh
mvn clean package
```

Lancement complet depuis la racine du projet :

```sh
docker compose up --build
```

En arrière-plan, utilisez `docker compose up -d --build`. Vérifiez l'état avec `docker compose ps` et arrêtez les services avec `docker compose down`. Cette dernière commande conserve les données; `docker compose down -v` supprime aussi les volumes.

La gateway est accessible sur [http://localhost:8080](http://localhost:8080). Les contrats et exemples sont dans `docs/openapi.yaml`, `docs/rest-examples.md`, `docs/grpc-examples.md` et `docs/soap-examples.md`.

## Travail restant

1. Ajouter des données de démonstration reproductibles afin qu'un nouveau clone puisse exécuter les scénarios sans insertion manuelle en base.
2. Préparer une interface web légère pour consulter les sièges et déclencher une réservation pendant la soutenance.
3. Exécuter `mvn clean package` sur le dernier état du dépôt et corriger les éventuels échecs.
4. Rédiger le rapport PDF de 8 à 12 pages et préparer la soutenance de 15 minutes ainsi que les questions individuelles.

## Contributions

### Mohamed Aziz Battikh

- Orchestration REST–gRPC–SOAP et logique de réservation.
- Vérification Docker et scénarios de démonstration.

### Souma Zayati

- Endpoint REST de consultation des sièges par séance.
- Documentation OpenAPI et exemples REST, gRPC et SOAP.
- Tests unitaires et d'intégration de la consultation des sièges.
- Préparer une partie du rapport sur les contrats, les choix SOAP/gRPC et les difficultés rencontrées.

### À faire ensemble

- Ajouter les données de démonstration et réaliser l'interface web.
- Relancer les vérifications Maven et Docker, puis finaliser le rapport et la présentation.

## Contrats et architecture

Le contrat gRPC est défini dans `seats/src/main/proto/seats/v1/seats.proto`. Le schéma SOAP est dans `cards/src/main/resources/cards.xsd`; le WSDL généré est disponible dans `cards/contracts/cards.wsdl`.

```text
Client HTTP -> API Gateway -> Reservations REST
                                  |          |
                                gRPC       SOAP
                                  |          |
                               Seats       Cards
```

Chaque service métier utilise sa propre base H2. Les paramètres de connexion et les ports sont configurés dans les fichiers `application.yml` et peuvent être surchargés par les variables d'environnement de Docker Compose.
