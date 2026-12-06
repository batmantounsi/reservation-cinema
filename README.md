# Réservation de places de cinéma

Projet SOA de Mohamed Aziz Battikh et Souma Zayati.

Ce dépôt contient une application SOA de réservation de places de cinéma. Les endpoints REST de réservation et les opérations SOAP de carte sont implémentés. Le parcours complet REST–gRPC–SOAP reste à intégrer.

## État actuel

- Le module gateway contient la passerelle API et route les appels /api/v1/** vers le service reservations.
- Le module reservations expose la création (`POST /api/v1/reservations`) et la consultation (`GET /api/v1/reservations/{id}`) des réservations, avec validation des champs et persistance H2. La réservation n'appelle pas encore les services sièges et cartes.
- Le module seats contient le modèle des sièges, le dépôt de données et un serveur gRPC. `HoldSeat`, `ConfirmSeat` et `ReleaseSeat` appliquent des transitions transactionnelles avec verrou pessimiste; `StreamSeats` renvoie un instantané et `WatchSeats` envoie l'instantané initial puis les changements jusqu'à l'annulation du client.
- Le module cards expose en SOAP la consultation de solde et le débit idempotent par `reservationId`; les faults métier signalent notamment une carte inconnue, un solde insuffisant ou une requête invalide.
- Chaque service métier possède sa configuration H2. Les quatre services ont un Dockerfile, et Compose définit le réseau, les volumes, les contrôles de santé et l'ordre de démarrage.
- `mvn clean package` a été vérifié. Le lancement complet avec Docker Compose reste à démontrer.

La copie prototype-complet.zip conserve la version précédente et est exclue de Git.

## Contrats et architecture

Le fichier seats/src/main/proto/seats/v1/seats.proto définit les échanges internes gRPC. Le fichier cards/src/main/resources/cards.xsd définit le contrat SOAP; cards/contracts/cards.wsdl montre le WSDL généré. Les contrats peuvent évoluer avec les fonctionnalités.

    Client HTTP -> API Gateway -> Réservations REST
                                        |        |
                                      gRPC      SOAP
                                        |        |
                                     Places   Cartes prépayées

Chaque service métier possède son propre stockage H2. Les URL, ports et connexions sont définis dans les fichiers application.yml et surchargés par des variables d'environnement dans Compose.

## Construire et démarrer

Prévoir Java 17 et Maven pour la compilation :

    mvn clean package

Avec Docker Desktop, depuis la racine du projet :

    docker compose up

Cette commande démarre les services. Le parcours complet nécessite encore l'intégration des appels REST vers les services gRPC et SOAP.

## Reste à développer et à vérifier

- Intégrer le parcours de réservation : bloquer un siège avec `HoldSeat`, débiter la carte par SOAP, confirmer avec `ConfirmSeat`, et libérer le siège si le paiement échoue.
- Ajouter `GET /api/v1/screenings/{id}/seats` en le reliant au flux de places gRPC.
- Mettre à jour OpenAPI et fournir les exemples d'appels REST, gRPC et SOAP.
- Vérifier `docker compose up` et démontrer deux demandes simultanées pour F8, un paiement refusé avec libération du siège et une panne simulée.
- Rédiger le rapport PDF de 8 à 12 pages et préparer la soutenance de 15 minutes et les questions individuelles.

## Organisation du travail restant

Les responsabilités ci-dessous servent de proposition de départ. Chaque membre réalise et commit ses propres changements; les tâches d'intégration sont revues ensemble.

### Mohamed Aziz Battikh

- Implémenter l'orchestration REST de la réservation avec les clients gRPC et SOAP, y compris les délais d'attente et la gestion des échecs.
- Ajouter les tests d'intégration du parcours complet et les scénarios de concurrence et de paiement refusé.
- Vérifier le démarrage Compose et préparer la démonstration technique.

### Souma Zayati

- Ajouter des tests unitaires et d'intégration pour les opérations SOAP de solde et de débit, notamment les faults et l'idempotence.
- Compléter `GET /api/v1/screenings/{id}/seats` avec un client gRPC et ses tests.
- Mettre à jour la documentation OpenAPI et les exemples de requêtes REST, gRPC et SOAP.
- Préparer une partie du rapport décrivant les contrats, les choix SOAP/gRPC et les difficultés rencontrées.

### À faire ensemble

- Relire l'intégration et les résultats des scénarios de démonstration.
- Finaliser le rapport et répartir les parties de la présentation et des questions individuelles.
