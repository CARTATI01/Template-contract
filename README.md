

\# CARTATI — Socle technique commun



\## 1. Présentation



CARTATI est un projet de simulation d'un système monétique

interbancaire reposant sur une architecture microservices.



Ce repository constitue le socle technique commun aux équipes A, B et C.



\## 2. Architecture technique



| Composant | Responsabilité |

|---|---|

| Discovery Service | Enregistrement et découverte des microservices |

| Gateway Service | Point d'entrée et routage des requêtes |

| User Service | Gestion des utilisateurs et authentification |

| PostgreSQL | Persistance des données utilisateurs |



\### Technologies



\- Java 21

\- Spring Boot

\- Spring Cloud Gateway

\- Netflix Eureka

\- Spring Data JPA

\- PostgreSQL 16

\- Maven

\- Docker et Docker Compose

\- GitHub Actions

\- GitHub Container Registry (GHCR)



\## 3. Prérequis



\- JDK 21

\- Maven 3.9 ou version compatible

\- Git

\- Docker

\- Docker Compose



\## 4. Installation



Cloner le repository :



```bash

git clone https://github.com/CARTATI01/Template-contract.git

cd Template-contract

```



Créer le fichier `.env` à partir de `.env.example`.



Sous Windows PowerShell :



```powershell

Copy-Item .env.example .env

```



Sous Linux :



```bash

cp .env.example .env

```



Configurer les variables suivantes :



| Variable | Description |

|---|---|

| DB\_USERNAME | Utilisateur PostgreSQL |

| DB\_PASSWORD | Mot de passe PostgreSQL |

| ADMIN\_PHONE | Téléphone de l'administrateur initial |

| ADMIN\_PASSWORD | Mot de passe de l'administrateur initial |



Le fichier `.env` ne doit jamais être versionné.



\## 5. Compilation et tests



```bash

mvn -B clean verify

```



Cette commande compile les modules, exécute les tests

et génère les fichiers JAR nécessaires aux images Docker.



\## 6. Démarrage avec Docker Compose



Construire les images :



```bash

docker compose build

```



Démarrer les conteneurs :



```bash

docker compose up -d

```



Vérifier leur état :



```bash

docker compose ps -a

```



Consulter les logs :



```bash

docker compose logs -f

```



Arrêter les conteneurs :



```bash

docker compose stop

```



Supprimer les conteneurs et le réseau sans supprimer les données :



```bash

docker compose down

```



\## 7. Ports et accès



| Service | Port interne | Port hôte |

|---|---:|---:|

| Discovery Service | 8761 | 8761 |

| Gateway Service | 8080 | 8085 |

| User Service | 8081 | Non exposé |

| PostgreSQL | 5432 | 5434 |



Les microservices communiquent via le réseau Docker Compose.



\- Eureka : http://localhost:8761

\- Gateway : http://localhost:8085

\- Health check : http://localhost:8085/actuator/health



Les données PostgreSQL sont conservées dans le volume

Docker `postgres-data`.



\## 8. Intégration continue (CI)



Le pipeline GitHub Actions se déclenche lors :



\- D'un push sur main.

\- D'un push sur une branche feature/\*\*.

\- D'une Pull Request vers main.

\- D'un déclenchement manuel.



\### Workflows



| Fichier | Responsabilité |

|---|---|

| ci.yml | Orchestration du pipeline |

| maven-ci.yml | Compilation, tests et export des JAR |

| docker-publish.yml | Construction et publication des images |



Les workflows sont disponibles dans `.github/workflows/`.



\### Fonctionnement du pipeline



```mermaid

flowchart TD

&#x20;   A\[Push ou Pull Request] --> B\[Maven CI]

&#x20;   B --> C\[Compilation et tests]

&#x20;   C --> D\[Upload des JAR]

&#x20;   D --> E\[Discovery Docker Build]

&#x20;   D --> F\[Gateway Docker Build]

&#x20;   D --> G\[User Docker Build]

&#x20;   E --> H\[Validation globale]

&#x20;   F --> H

&#x20;   G --> H

```



Les fichiers JAR sont transférés entre les jobs grâce

aux GitHub Actions Artifacts.



Les trois images Docker sont construites en parallèle

à l'aide d'une stratégie matrix.



Le job final Build and Test valide l'ensemble du pipeline.



\## 9. GitHub Container Registry



La publication des images est configurée pour les push

sur la branche main uniquement.



Images prévues :



\- ghcr.io/cartati01/discovery-service

\- ghcr.io/cartati01/gateway-service

\- ghcr.io/cartati01/user-service



Chaque image possède deux tags :



\- main : dernière version publiée depuis main.

\- SHA du commit : identification de la version construite.



L'authentification utilise le GITHUB\_TOKEN fourni

automatiquement par GitHub Actions.



La publication effective reste à valider après

la fusion du workflow dans main.



\## 10. Sécurité



\- Ne jamais versionner les mots de passe.

\- Utiliser les variables d'environnement.

\- Ne jamais publier le fichier .env.

\- Limiter les permissions GitHub Actions.

\- Protéger la branche main.

\- Soumettre les modifications via Pull Request.



\## 11. Contribution



Créer une branche associée à un ticket Jira :



```bash

git checkout -b feature/CFL-X-description

```



Respecter la convention des commits :



```bash

git commit -m "CFL-X: description"

```



Chaque modification doit passer par :



1\. Une branche feature.

2\. Une Pull Request.

3\. Une validation du pipeline CI.

4\. Une revue de code.

5\. Une fusion vers main.



\## 12. État d'avancement



\- \[x] Configuration de la CI Maven

\- \[x] Protection de la branche main

\- \[x] Workflows réutilisables

\- \[x] Dockerfiles des microservices

\- \[x] Configuration Docker Compose

\- \[x] Validation du démarrage local

\- \[x] Transfert des artefacts Maven

\- \[x] Construction automatique des images Docker

\- \[x] Configuration de la publication GHCR

\- \[ ] Validation effective de la publication GHCR

\- \[ ] Tests de contrats inter-équipes

\- \[ ] Déploiement automatique dans l'environnement commun

\- \[ ] Monitoring et observabilité



\## 13. Organisation



\- Équipe A : Banque acquéreur

\- Équipe B : Switch interbancaire

\- Équipe C : Banque émettrice



Le socle technique est partagé entre les trois équipes.

## Déploiement du socle depuis GHCR

Les images Docker du socle sont automatiquement construites et publiées sur GitHub Container Registry (GHCR) par le pipeline CI lors des pushs sur la branche `main`.

### Images disponibles

- `ghcr.io/cartati01/discovery-service:main`
- `ghcr.io/cartati01/gateway-service:main`
- `ghcr.io/cartati01/user-service:main`

### Prérequis

- Docker et Docker Compose.
- Un compte GitHub disposant des droits de lecture sur les packages.
- Un Personal Access Token (classic) avec la permission `read:packages`.

### Authentification GHCR

```bash
docker login ghcr.io -u VOTRE_USERNAME
```

Utiliser le token personnel comme mot de passe. Ne jamais partager ni versionner ce token.

### Configuration

Créer un fichier `.env` à partir de `.env.example` et renseigner les variables nécessaires :

```dotenv
DB_USERNAME=bankati
DB_PASSWORD=
ADMIN_PHONE=
ADMIN_PASSWORD=
IMAGE_TAG=main
```

Les mots de passe doivent être définis localement. Le fichier `.env` ne doit jamais être versionné.

### Téléchargement et démarrage

```bash
docker compose -f docker-compose.deploy.yml -p cartati-deploy pull
docker compose -f docker-compose.deploy.yml -p cartati-deploy up -d --no-build
```

Aucune compilation Maven ni construction locale des images n'est nécessaire.

### Vérification

```bash
docker compose -f docker-compose.deploy.yml -p cartati-deploy ps
```

| Service | Adresse locale |
|---|---|
| Eureka | http://localhost:8761 |
| API Gateway | http://localhost:8085 |
| Gateway Health | http://localhost:8085/actuator/health |
| PostgreSQL | localhost:5434 |
| User Service | Accessible via le Gateway |

### Tests de validation réalisés

- Téléchargement des trois images GHCR : réussi.
- Démarrage des quatre conteneurs : réussi.
- PostgreSQL : healthy.
- Gateway Actuator : UP.
- Enregistrement des microservices dans Eureka : réussi.
- Authentification via `POST /api/auth/login` : HTTP 200 OK.

### Arrêt de l'environnement

```bash
docker compose -f docker-compose.deploy.yml -p cartati-deploy stop
```

Les données PostgreSQL sont conservées dans un volume Docker dédié.

### Perspectives

Cette configuration prépare le futur déploiement automatisé sur l'environnement d'intégration commun. Le pipeline CD et la validation de la réutilisation des workflows par les autres repositories restent à réaliser.

