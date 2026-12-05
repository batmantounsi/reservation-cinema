# Réservation de places de cinéma

Projet SOA de Mohamed Aziz Battikh et Souma Zayati.

Ce dépôt contient la structure technique du mini-projet. Les quatre modules Maven, les contrats des services et la configuration sont en place. Le parcours de réservation reste à implémenter.

## État actuel

- Le module gateway contient la passerelle API et route les appels /api/v1/** vers le service reservations.
- Le module reservations contient les chemins REST prévus pour créer et consulter une réservation et pour consulter les sièges. Ces chemins répondent actuellement 501 Not Implemented. Le modèle et le dépôt des réservations sont présents.
- Le module seats contient le modèle des sièges, le dépôt de données et un serveur gRPC. `HoldSeat`, `ConfirmSeat` et `ReleaseSeat` appliquent des transitions transactionnelles avec verrou pessimiste; `StreamSeats` renvoie un instantané et `WatchSeats` envoie l'instantané initial puis les changements jusqu'à l'annulation du client.
- Le module cards contient les modèles des cartes et des débits, le contrat XSD et la génération du WSDL. Les deux opérations SOAP sont déclarées; leur logique métier reste à écrire.
- Chaque service métier possède sa configuration H2. Les quatre services ont un Dockerfile, et Compose définit le réseau, les volumes, les contrôles de santé et l'ordre de démarrage.
- La commande mvn clean package compile les quatre modules. Le lancement avec Docker Compose n'a pas encore été vérifié.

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

Cette commande doit démarrer le socle technique. Les réservations resteront indisponibles jusqu'à l'implémentation du parcours métier.

## Reste à développer et à vérifier

- Implémenter la création et la consultation des réservations REST avec validation, codes HTTP adaptés et gestion centralisée des erreurs.
- RPC gRPC seats : `HoldSeat` crée un blocage temporaire de 120 secondes, `ConfirmSeat` transforme le blocage du propriétaire en siège vendu, et `ReleaseSeat` libère un blocage actif du propriétaire. Un autre client ne peut ni confirmer ni libérer un blocage. Les sièges confirmés ne sont pas libérables. Les blocages expirés peuvent être repris; une confirmation après expiration échoue.
- Les erreurs gRPC sont mappées sur `INVALID_ARGUMENT` (requête incomplète), `NOT_FOUND` (siège absent), `FAILED_PRECONDITION` (transition ou conflit invalide) et `INTERNAL` (erreur inattendue). `StreamSeats` émet les sièges connus triés par libellé puis termine. `WatchSeats` commence par ces sièges, signale les états modifiés toutes les 500 ms et s'arrête à l'annulation du flux. Pour observer un siège, il doit déjà exister dans le stockage.
- Implémenter la consultation du solde et le débit des cartes en SOAP, avec un débit idempotent et des SOAP Faults pour les erreurs métier.
- Relier le service reservations aux deux autres services par de vrais appels gRPC et SOAP, avec deadlines, timeouts, circuit breaker et méthode de repli.
- Ajouter les tests unitaires et au moins un test d'intégration pour chaque style de service. Générer l'OpenAPI final et préparer les scripts curl et grpcurl.
- Vérifier docker compose up sur une machine équipée de Docker, puis démontrer une réservation confirmée, un siège déjà pris, un paiement refusé et une panne simulée.
- Publier le dépôt Git partagé avec des commits des deux membres, rédiger le rapport PDF de 8 à 12 pages et préparer la soutenance.
