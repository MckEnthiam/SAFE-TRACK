# Déployer SafeTrack (version Flutter)

SafeTrack fonctionne **entièrement sur le téléphone** : pas de serveur à héberger, pas de base de données en ligne,
pas de clé d'API. « Déployer » signifie donc seulement **construire l'application et la distribuer**.

Dossier du projet : `D:\SAFE TRACK\safetrack_flutter`

---

## 0. Une seule fois : préparer le PC

| Outil | État sur ce PC | Remarque |
|---|---|---|
| Flutter 3.50.1 | installé dans `C:\flutter` (ajouté au PATH) | `flutter --version` pour vérifier (rouvrir le terminal) |
| SDK Android | déjà présent | utilisé automatiquement |
| Java 17 | déjà présent (Temurin) | |
| Clé de signature | `D:\SAFE TRACK\keystore\safetrack-release.jks` + `keystore.properties` | **à sauvegarder hors du PC** (voir § 4) |

Vérification complète : `flutter doctor`

---

## 1. Tester sur un téléphone Android

1. Sur le téléphone : Paramètres > À propos > appuyer 7 fois sur « Numéro de build », puis activer
   « Débogage USB » dans les Options pour les développeurs.
2. Brancher le téléphone en USB et accepter l'autorisation.
3. Dans un terminal :

```bash
cd "D:\SAFE TRACK\safetrack_flutter"
flutter devices                 # le téléphone doit apparaître
flutter run --release           # installe et lance la version optimisée
```

> Pour installer une **copie de test** à côté de la vraie application (données séparées) :
> `flutter run --release -PqaSuffix` (identifiant `com.safetrack.app.qa`).

---

## 2. Distribuer directement (APK) — le plus simple

```bash
cd "D:\SAFE TRACK\safetrack_flutter"
flutter build apk --release --split-per-abi
```

Fichiers produits dans `build\app\outputs\flutter-apk\` :

| Fichier | Pour quels téléphones |
|---|---|
| `app-arm64-v8a-release.apk` | presque tous les téléphones récents (**à envoyer en priorité**) |
| `app-armeabi-v7a-release.apk` | anciens téléphones 32 bits / entrée de gamme |
| `app-x86_64-release.apk` | émulateurs |

Envoyez l'APK par WhatsApp, Drive, clé USB ou un site web. Sur le téléphone : ouvrir le fichier,
autoriser « Installer des applications inconnues », installer.

Un APK unique (plus lourd, fonctionne partout) : `flutter build apk --release`.

---

## 3. Publier sur Google Play

### 3.1 Construire le bundle

```bash
flutter build appbundle --release
```

Fichier : `build\app\outputs\bundle\release\app-release.aab`

### 3.2 Créer l'application dans la Play Console

1. Compte développeur Google Play (frais d'inscription unique de 25 $) : <https://play.google.com/console>
2. « Créer une application » → nom **SafeTrack**, gratuite.
3. **Signature** : accepter « Play App Signing » et téléverser l'`.aab`. La clé `safetrack-release.jks`
   devient votre clé d'importation.
4. Remplir la fiche : description, captures d'écran (au moins 2), icône 512×512 (`assets/logo.png` agrandi),
   catégorie « Style de vie » ou « Outils », coordonnées.

### 3.3 Déclarations obligatoires (sinon refus)

| Élément | Ce qu'il faut déclarer |
|---|---|
| `SEND_SMS` | Formulaire « Permissions Declaration » → cas d'usage **« Physical safety / emergency alerts to send SMS »**. Joindre une courte vidéo : appui SOS → décompte → SMS reçu par le contact. |
| Services de premier plan `location` et `microphone` | Déclaration « Foreground service » : suivi GPS et enregistrement audio pendant une alerte déclenchée par l'utilisateur ; vidéo de démonstration. |
| Localisation | Uniquement « pendant l'utilisation » (aucune localisation en arrière-plan demandée). |
| Sécurité des données | Aucune donnée collectée ni partagée par l'éditeur : tout reste chiffré sur l'appareil ; les SMS sont envoyés par l'utilisateur à ses propres contacts. |
| Politique de confidentialité | URL publique obligatoire : publier le texte de l'écran « Politique de confidentialité » (Google Sites, GitHub Pages…). |
| Bluetooth | `BLUETOOTH_SCAN` avec `neverForLocation` : uniquement pour détecter les balises des objets. |
| Public cible | 13 ans et plus. |

L'accord pour `SEND_SMS` reste à la discrétion de Google (quelques jours). En cas de refus, l'APK du § 2
reste utilisable sans limite.

### 3.4 Publier

Commencez par un **test interne** (jusqu'à 100 testeurs par e-mail), puis « Production ».

### 3.5 Mises à jour

1. Augmenter la version dans `pubspec.yaml` : `version: 3.0.1+5` (le nombre après `+` doit toujours augmenter).
2. `flutter build appbundle --release`
3. Téléverser le nouvel `.aab` dans la Play Console.

---

## 4. Clé de signature : À SAUVEGARDER

`D:\SAFE TRACK\keystore\safetrack-release.jks` et `D:\SAFE TRACK\keystore.properties` signent l'application.
Copiez-les sur une clé USB **et** dans un coffre de mots de passe. Sans eux, impossible de publier une mise à jour
(il faudrait republier sous un autre nom, et les utilisateurs perdraient leurs données).

C'est la même clé que l'ancienne version Android : la version Flutter peut remplacer l'ancienne sur le Play Store.
Attention, les données de l'ancienne version (Kotlin) ne sont pas reprises : les utilisateurs recréent leur compte.

---

## 5. iPhone (App Store)

Le code iOS est prêt, mais Apple impose un **Mac** pour compiler.

1. Sur un Mac : installer Xcode (App Store) et Flutter, copier le dossier `safetrack_flutter`.
2. `cd safetrack_flutter && flutter pub get && cd ios && pod install && cd ..`
3. `open ios/Runner.xcworkspace` → onglet « Signing & Capabilities » : choisir votre équipe Apple Developer
   (99 $/an), identifiant `com.safetrack.app`.
4. Tester : `flutter run --release` avec un iPhone branché.
5. Publier : `flutter build ipa`, puis envoyer avec l'app **Transporter** vers App Store Connect.

Limites imposées par Apple (déjà gérées dans l'application) :
- les SMS ne partent pas tout seuls : l'écran Messages s'ouvre pré-rempli, il faut toucher « Envoyer » ;
- pas de mises à jour de position par SMS automatiques ;
- la détection de secousse/chute et les balises fonctionnent quand l'application est ouverte ;
- pendant une alerte, la position et l'audio continuent en arrière-plan (indicateur bleu/orange d'iOS).

---

## 6. Conseils aux utilisateurs (Android)

- **Batterie** : Paramètres > Fiabilité en arrière-plan (dans SafeTrack) > « Non restreinte ».
  Indispensable sur Tecno, Infinix, Itel, Xiaomi, Oppo, Samsung.
- **Protection en arrière-plan** : à activer sur l'accueil pour la détection écran éteint.
  Après un redémarrage du téléphone, une notification invite à rouvrir SafeTrack.
- **Double SIM** : choisir la SIM par défaut pour les SMS dans les réglages Android.
- **Crédit** : les SMS d'alerte sont facturés ; sans crédit ils échouent (l'écran d'alerte l'indique).
- **Carte** : nécessite Internet (les zones déjà vues restent en cache). Les alertes SMS n'ont pas besoin d'Internet.
