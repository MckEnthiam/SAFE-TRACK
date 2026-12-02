# SafeTrack (Flutter)

Application de localisation et de sécurité de personnes et d'objets, **100 % sur le téléphone** (aucun serveur).
Réécriture Flutter de l'application Android d'origine (`D:\SAFE TRACK\app`), pour Android et iOS.

## Fonctionnalités

- **Alerte en un geste** : bouton SOS 3D, secousse (3 fois), chute (chute libre + impact + immobilité),
  bouton SOS dans la notification. Décompte annulable (5 s / 10 s), vibration et sons.
- **Contacts de confiance** avec droits par contact (alertes, position, preuves), choix dans le répertoire,
  révocation, SMS de test.
- **SMS automatiques** (Android) : début d'alerte avec lien Google Maps, mises à jour de position, fin d'alerte ;
  statut réel d'envoi (envoyé / échoué), double SIM. iOS : écran Messages pré-rempli.
- **Preuves audio** : segments de 30 s chiffrés AES-256-GCM, empreinte SHA-256, écoute avec vérification
  d'intégrité, **dossier de preuves** (ZIP : rapport, trajet CSV, audio, empreintes) pour les autorités.
- **Carte** vectorielle OpenStreetMap (clair/sombre), trajet de l'alerte, objets et zones.
- **Trackers d'objets** : zone de surveillance GPS ou balise Bluetooth ; alerte « déplacement suspect ».
- **Protection en arrière-plan** (Android) : détection écran éteint via un service de premier plan.
- **Sécurité** : base SQLCipher chiffrée, mots de passe PBKDF2, 2FA TOTP (QR code), code de récupération,
  blocage progressif après 5 essais, journal d'audit, export RGPD, suppression du compte.
- Material You (couleurs du fond d'écran), thème sombre.

## Architecture

```
lib/
  core/        constantes, formats, distance
  security/    PBKDF2, TOTP, AES-256-GCM
  data/        base chiffrée (sqflite_sqlcipher), modèles, dépôts, préférences sécurisées
  platform/    passerelle vers le code natif (SMS, service, notifications)
  services/    moteur d'alerte, déclencheur, SMS, capteurs, Bluetooth, export des preuves
  ui/          écrans et composants (bouton SOS, carte)
android/app/src/main/kotlin/com/safetrack/app/
               moteur Flutter persistant, service de premier plan, SMS, notifications, redémarrage
ios/Runner/AppDelegate.swift
               écran Messages, sons, vibration
```

## Commandes

```bash
flutter pub get
flutter analyze
flutter test
flutter run                       # téléphone branché
flutter build apk --release       # APK à distribuer
flutter build appbundle --release # Google Play
```

Déploiement détaillé : [DEPLOIEMENT.md](DEPLOIEMENT.md).
