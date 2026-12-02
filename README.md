# SafeTrack

Application de localisation et de sécurité de personnes et d'objets. Un seul geste suffit pour alerter des contacts de confiance, partager la position GPS en continu, enregistrer une preuve audio et garder une trace consultable.

## Fonctionnement 100 % autonome (version 2.0)

L'application **n'a plus besoin du serveur backend** : il n'y a rien à lancer sur le PC.
Tout fonctionne directement sur le téléphone, même sans connexion Internet :

| Besoin du cahier des charges | Réalisation sur le téléphone |
|---|---|
| Alerte en un seul geste | Appui long sur SOS (ou secousse / chute détectée) → décompte annulable de 5 s → mode urgence automatique |
| Position partagée en temps réel | SMS immédiat aux contacts avec lien Google Maps, puis SMS de mise à jour réguliers tant que l'alerte est active (réseau GSM, sans Internet) |
| Preuve audio automatique et sécurisée | Segments de 30 s chiffrés AES-256-GCM (clé dans l'Android Keystore) + empreinte SHA-256 |
| Gestion des contacts de confiance | Ajout (saisie ou répertoire), modification, suppression, suspension ; droits par contact : alertes / position / preuves |
| Objets localisés + alerte de déplacement suspect | Trackers avec zone de surveillance (rayon), carte, alerte « déplacement suspect » + notification quand l'objet sort de sa zone |
| Historique consultable | Alertes, trajet GPS sur carte, écoute des audios (intégrité vérifiée), notifications envoyées, filtres |
| Preuves pour les autorités, cadre contrôlé | Export d'un dossier (rapport, trajet CSV, audios, empreintes SHA-256) après ré-authentification + motif, journalisé |
| Données protégées et chiffrées | Base locale SQLCipher (AES-256), mots de passe PBKDF2, 2FA TOTP hors-ligne, préférences chiffrées |

Le dossier `backend/` est conservé à titre de référence mais n'est plus utilisé par l'application.

## Prérequis

- Android Studio (Ladybug ou plus récent), JDK 17
- Un téléphone Android 8.0+ avec carte SIM (pour l'envoi réel des SMS), ou un émulateur image Google APIs

## Installation

1. Ouvrir le dossier racine dans Android Studio (File > Open) et attendre la synchronisation Gradle
2. Brancher le téléphone (débogage USB activé) et cliquer sur Run
   — ou en ligne de commande : `./gradlew installDebug`
3. Au premier lancement : créer un compte (local), **noter le code de récupération**, accepter les autorisations (localisation, micro, SMS, notifications)
4. Ajouter au moins un contact de confiance, puis Profil > Paramètres > « Envoyer un SMS de test »

APK générés : `app/build/outputs/apk/debug/app-debug.apk` (installable directement sur un téléphone).

## Structure

- `app/` — Application Android (Kotlin, Jetpack Compose, Material 3, Room + SQLCipher, Hilt)
- `backend/` — Ancien serveur Node.js (facultatif, non utilisé)
- `docs/` — Documentation technique
- `scripts/` — Outils de build

## Documentation

- [Guide de test](docs/TESTER.md) — Scénarios de test pas à pas
- [Décisions techniques](docs/DECISIONS.md) — Choix d'architecture et écarts documentés

## Licence

Projet privé — tous droits réservés.
