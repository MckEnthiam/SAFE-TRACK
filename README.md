# SafeTrack

Application de localisation et de sécurité de personnes et d'objets. Un seul geste suffit pour alerter des contacts de confiance, partager la position GPS en continu, enregistrer une preuve audio et garder une trace consultable.

## Prérequis

- Android Studio (Ladybug ou plus récent)
- JDK 17+ (fourni par Android Studio)
- Node.js 18+ et npm
- SDK Android API 37 (ou la dernière stable)
- Un émulateur avec image Google APIs

## Démarrage rapide

### Backend
```bash
cd backend
npm install
npm run setup    # Génère le fichier .env avec des secrets aléatoires
npm run seed     # Crée les comptes de test (voir docs/TESTER.md)
npm run dev      # Démarre le serveur sur http://localhost:3000
```

### Application Android
1. Ouvrir le dossier racine dans Android Studio (File > Open)
2. Attendre la synchronisation Gradle
3. Lancer sur l'émulateur (image Google APIs recommandée)
4. L'app se connecte au backend via `http://10.0.2.2:3000`

Pour un téléphone réel : modifier l'URL du serveur dans les réglages debug (accessible uniquement en build debug).

## Génération des icônes

```bash
python scripts/generate-icons.py
```

Lit `logo.png` à la racine et génère les ressources dans `app/src/main/res/` et `backend/public/`.

## Structure

- `app/` — Application Android (Kotlin, Jetpack Compose, Material 3)
- `backend/` — Serveur Node.js (TypeScript, Express, Socket.IO, SQLite)
- `docs/` — Documentation technique
- `scripts/` — Outils de build

## Documentation

- [Guide de test](docs/TESTER.md) — Scénarios de test pas à pas
- [Décisions techniques](docs/DECISIONS.md) — Choix d'architecture et écarts documentés

## Licence

Projet privé — tous droits réservés.
