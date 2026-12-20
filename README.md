# Commandes distribuées

Application de gestion de clients, catégories, produits et commandes. Java 21, Spring Boot, Spring Cloud, Axon Framework, Axon Server, MySQL, Kafka Streams, Keycloak et React.

## Architecture

```mermaid
flowchart LR
  UI[React] --> KC[Keycloak]
  UI --> GW[Gateway]
  GW --> C[Customer]
  GW --> I[Inventory]
  GW --> O[Order]
  GW --> A[Analytics]
  C --> AX[Axon Server]
  I --> AX
  O --> AX
  AX --> C
  AX --> I
  AX --> O
  O --> C
  O --> I
  O --> K[Kafka]
  K --> A
  C --> MC[(MySQL customer)]
  I --> MI[(MySQL inventory)]
  O --> MO[(MySQL orders)]
  A --> MA[(MySQL analytics)]
  GW -.-> E[Eureka]
  C -.-> E
  I -.-> E
  O -.-> E
  A -.-> E
  CFG[Config Server] -.-> GW
  CFG -.-> C
  CFG -.-> I
  CFG -.-> O
  CFG -.-> A
```

## Modèle global

```mermaid
classDiagram
  class Customer {
    id
    nom
    adresse
    email
    telephone
  }
  class Category {
    id
    nom
    description
  }
  class Product {
    id
    nom
    prix
    quantite
    etat
  }
  class Order {
    id
    dateCommande
    dateLivraison
    adresseLivraison
    status
    total
  }
  class OrderLine {
    id
    quantite
    prixUnitaire
    remise
  }
  Customer "1" --> "0..*" Order
  Category "1" --> "0..*" Product
  Order "1" *-- "1..*" OrderLine
  OrderLine "0..*" --> "1" Product
```

Le modèle métier est représenté par des données JSON validées par l’API. L’agrégat Axon `Domain.Entity` enregistre des événements `Recorded`. Les projections JDBC alimentent les lectures séparées dans chaque base MySQL. Les services métier utilisent le même binaire avec un rôle et une base distincts. Les références de commande sont vérifiées par découverte de services. Le prix est lu depuis Inventory et la remise est un pourcentage.

Le service Order publie les créations sur `orders-created`. Kafka Streams agrège les montants et le nombre par fenêtres événementielles de cinq secondes. Les fenêtres sont alignées sur l’époque Unix et sans délai de grâce. La publication et le traitement sont au moins une fois; une reprise peut compter deux fois une commande. Le stock est vérifié à la création, sans réservation atomique ni décrément automatique. Les vues sont éventuellement cohérentes. Le serveur Axon utilise un contexte partagé pour cet exercice.

## Déploiement

Prérequis Docker Desktop avec Compose. Copier `.env.example` vers `.env` et remplacer les trois valeurs par des mots de passe locaux. Ne pas publier ce fichier.

```sh
docker compose -p sd-exam-blanc config --quiet
docker compose -p sd-exam-blanc up --build -d
docker compose -p sd-exam-blanc ps
```

Le frontend est accessible sur http://localhost:18080, Keycloak sur http://localhost:18180, Gateway sur http://localhost:18000, Eureka sur http://localhost:18761 et Config sur http://localhost:18888. Dans Keycloak, ouvrir la console d’administration avec l’utilisateur `admin` et le mot de passe local configuré, sélectionner le realm `glsid`, créer un utilisateur puis définir son mot de passe non temporaire. Le client public `orders-ui` utilise Authorization Code avec PKCE. Les API vérifient le JWT et son émetteur.

```sh
docker compose -p sd-exam-blanc logs -f order analytics
docker compose -p sd-exam-blanc down
```

Les volumes sont conservés à l’arrêt. Le démarrage initial peut prendre plusieurs minutes. La configuration MySQL et le mode Keycloak de développement conviennent à une démonstration locale.

## API

Tous les appels passent par Gateway avec `Authorization: Bearer <jeton>`. Les réponses de création contiennent l’identifiant. Attendre la projection avant de lire ou de créer un objet dépendant.

| Méthode | Route | Données |
|---|---|---|
| GET, POST | /api/customer | nom, adresse, email, telephone |
| GET, POST | /api/category | nom, description |
| GET, POST | /api/inventory | nom, categoryId, prix, quantite, etat |
| GET, POST | /api/order | customerId, dateLivraison, adresseLivraison, lignes |
| GET | /api/{type}/{id} | lecture par identifiant |
| PATCH | /api/{type}/{id} | champs client, catégorie ou produit |
| PATCH | /api/order/{id} | status |
| GET | /api/analytics | fenêtres de cinq secondes |

Une ligne contient `productId`, `quantite` et `remise`. Le prix unitaire et l’identifiant de ligne sont calculés côté serveur. Les états produit sont DISPONIBLE, RUPTURE, PRODUCTION et ABANDON. Les transitions de commande sont CREE → ACTIVE → EN_PREPARATION → EXPEDIE → LIVRE. Une commande créée ou activée peut être ABANDONNE.

## Vérification

```sh
mvn -B package
```

Les tests de l’agrégat couvrent la création, l’activation et le refus d’une expédition prématurée. Pour une démonstration, créer un client et une catégorie, puis un produit lié à la catégorie et enfin une commande liée au client et au produit. Consulter les fenêtres analytiques après la création.

L’image Axon Server "latest" utilisée pour la démonstration peut nécessiter une licence après sa période d’évaluation. Vérifier les conditions Axoniq avant un déploiement durable.
