# Mise en production — SafeTrack

## 1. Construire l'APK / le bundle signé

```bash
./gradlew assembleRelease     # APK signé : app/build/outputs/apk/release/app-release.apk
./gradlew bundleRelease       # Bundle Play Store : app/build/outputs/bundle/release/app-release.aab
```

La signature utilise `keystore.properties` et `keystore/safetrack-release.jks` (créés localement, exclus de git).

> **Sauvegardez ces deux fichiers hors du PC** (clé USB, coffre de mots de passe).
> Sans eux, il est impossible de publier une mise à jour de l'application : il faudrait
> la republier sous un autre nom et tous les utilisateurs perdraient leurs données.

## 2. Publication sur Google Play : déclarations obligatoires

| Élément | Ce qu'il faut déclarer dans la Play Console |
|---|---|
| `SEND_SMS` | Formulaire « Permissions Declaration » : cas d'usage **« Physical safety / emergency alerts to send SMS »** (exception prévue pour les applications d'alerte d'urgence). Fournir une courte vidéo : déclenchement SOS → SMS reçu par le contact. |
| Services de premier plan `location` et `microphone` | Déclaration « Foreground service » : suivi GPS et enregistrement audio pendant une alerte déclenchée par l'utilisateur ; vidéo de démonstration. |
| Localisation | Uniquement « pendant l'utilisation » (aucune permission d'arrière-plan n'est demandée). |
| Sécurité des données | Aucune donnée collectée ni partagée par l'éditeur : tout reste sur l'appareil, chiffré. Les SMS sont envoyés par l'utilisateur à ses propres contacts. |
| Politique de confidentialité | URL publique obligatoire (reprendre le texte de l'écran « Politique de confidentialité »). |
| Bluetooth | `BLUETOOTH_SCAN` avec `neverForLocation` : sert uniquement à détecter les balises des objets. |

L'approbation de `SEND_SMS` reste à la discrétion de Google. En cas de refus, l'APK signé peut être
distribué directement (site, WhatsApp, clé USB) : l'application ne dépend d'aucun service Google Play payant.

## 3. Réglages conseillés aux utilisateurs

- **Batterie** : Paramètres > Fiabilité en arrière-plan > régler SafeTrack sur « Non restreinte ».
  Indispensable sur Tecno, Infinix, Itel, Xiaomi, Oppo, Samsung qui ferment les applications en veille.
- **Protection en arrière-plan** : à activer sur l'accueil pour que secousse / chute / balises Bluetooth
  fonctionnent écran éteint. Après un redémarrage du téléphone, une notification demande de rouvrir
  SafeTrack (Android interdit de relancer le micro sans action de l'utilisateur).
- **Double SIM** : choisir la SIM par défaut pour les SMS dans les réglages Android.
- **Crédit** : les SMS d'alerte sont facturés par l'opérateur ; sans crédit, ils échouent (l'écran d'alerte l'indique).

## 4. Ce qui a été durci pour la production

- Statut **réel** des SMS (accepté / refusé par le réseau) au lieu d'un simple « envoyé ».
- Décompte annulable global (dans l'app et depuis la notification), avec vibration : limite les fausses alertes.
- Reprise automatique de l'alerte si l'application ou le téléphone redémarre.
- Verrou de veille pendant l'alerte : GPS, SMS et audio continuent écran éteint.
- Anti force brute : blocage progressif après 5 essais (mot de passe, code 2FA, code de récupération).
- Base de données : migrations versionnées (plus d'effacement lors d'une mise à jour) ; une base illisible
  est mise de côté, jamais supprimée.
- Permissions inutilisées retirées (localisation en arrière-plan, biométrie, capteurs haute fréquence).
- Trafic réseau en clair interdit ; sauvegarde cloud désactivée ; code obfusqué (R8).
- Avertissements à l'accueil : GPS coupé, mode avion, carte SIM absente, permissions manquantes, aucun contact.
- Stockage presque plein : l'enregistrement audio se suspend proprement.
- Effets sonores (décompte, déclenchement, annulation, fin d'alerte) : désactivables dans Paramètres et
  muets quand le téléphone est en mode silencieux, pour permettre un déclenchement discret.

## 5. Limites connues

- Fond de carte : MapLibre + fonds vectoriels OpenFreeMap (données OpenStreetMap), sans clé d'API ni quota,
  usage commercial autorisé avec la mention « © OpenStreetMap • OpenFreeMap » (affichée sur la carte).
  Les adresses des styles (clair « liberty », sombre « dark ») sont dans `ui/components/SafeTrackMap.kt`.
  La carte a besoin d'Internet (les zones déjà vues restent en cache) ; les alertes SMS, elles, n'en ont pas besoin.
- Les contacts reçoivent des SMS et non un suivi web en direct (pas de serveur).
- Balises Bluetooth : fonctionne avec les balises à adresse fixe (porte-clés « iTag », balises anti-perte
  génériques). Les AirTag / SmartTag changent d'adresse et ne sont pas compatibles.
- Les trackers GPS/GSM sans Bluetooth nécessitent la saisie de la position reçue.
- Les données sont liées au téléphone : pas de synchronisation entre appareils.
