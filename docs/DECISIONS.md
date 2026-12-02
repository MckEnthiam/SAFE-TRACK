# DECISIONS.md — Choix techniques et résultats

## Phase 0 : Vérification de l'environnement

| Outil | Version / Résultat |
|---|---|
| Node.js | v22.23.3 ✓ |
| npm | 10.9.9 ✓ |
| Java/JDK | OpenJDK 25.0.3 (Android Studio JBR, `D:\android\jbr`) ✓ |
| Android SDK | `C:\Users\Claire\AppData\Local\Android\Sdk` ✓ |
| Plateforme installée | android-37.0 (API 37) |
| Build-tools | 36.0.0 |
| Système d'images | android-37.0 / google_apis_playstore / x86_64 |
| AVD | Medium_Phone_API_37.0 ✓ |
| Gradle | Pas installé en standalone ; utilisation du wrapper avec distribution Gradle 8.11 |
| `logo.png` | 300×300 px, RGBA (fond transparent) ✓ |
| `logo.ico` | Présent (41 208 octets) ✓ |

### Remarques Phase 0
- JAVA_HOME n'est pas défini ; `org.gradle.java.home` sera configuré dans `gradle.properties` pour pointer vers le JBR d'Android Studio (`D:/android/jbr`).
- Le logo fait 300 px, inférieur aux 432 px recommandés pour l'icône adaptive. Il sera redimensionné avec des marges appropriées. La zone de sécurité de 66 % sera respectée.
- L'AVD utilise une image Google APIs avec Play Store : la localisation (FusedLocationProvider) fonctionnera.

---

## Choix techniques

### Versions des dépendances

| Composant | Version | Justification |
|---|---|---|
| compileSdk / targetSdk | 37 | Dernière plateforme installée |
| minSdk | 26 | Requis par le cahier des charges |
| AGP | 8.9.0 | Dernière stable compatible AGP pour compileSdk 37 |
| Kotlin | 2.1.0 | Stable, compatible avec Compose compiler 2.1.0 |
| Compose BOM | 2025.05.00 | BOM stable récent |
| Hilt | 2.54 | Dernière stable |
| Room | 2.7.1 | Dernière stable avec KSP |
| Retrofit | 2.11.0 | Dernière stable |
| OkHttp | 4.12.0 | Dernière 4.x stable |
| kotlinx-serialization | 1.7.3 | Dernière stable |
| osmdroid | 6.1.20 | Dernière stable |
| Socket.IO client Java | 2.1.1 | Dernière stable |
| WorkManager | 2.10.0 | Dernière stable |
| Gradle distribution | 8.11 | Compatible avec AGP 8.9 |

### Backend

| Composant | Version | Justification |
|---|---|---|
| TypeScript | 5.7 | Dernière stable |
| Express | 4.21 | Stable, large écosystème |
| Socket.IO | 4.8 | Dernière stable |
| better-sqlite3 | 11.x | Dernière stable |
| argon2 | 0.41 | argon2id recommandé ; bcrypt en fallback |
| jsonwebtoken | 9.x | Standard JWT |
| zod | 3.24 | Dernière stable |
| helmet | 8.x | Sécurité HTTP |
| nodemailer | 6.x | Envoi d'e-mails |
| vitest + supertest | Dernières stables | Tests d'intégration |

### Écarts volontaires avec le document d'analyse

1. **Flutter → Kotlin natif** : l'analyse prévoyait Flutter ; le cahier des charges impose Android natif Kotlin + Jetpack Compose.
2. **MySQL → SQLite** : l'analyse utilisait MySQL ; le cahier impose SQLite (portable vers PostgreSQL).
3. **`latitudeLongitude DECIMAL` → deux colonnes `latitude REAL` + `longitude REAL`** : le schéma SQL du document était incorrect.
4. **`dateDebutFin DATETIME` → `date_debut TEXT` + `date_fin TEXT`** : colonnes séparées, format ISO 8601.
5. **`Concerne` → `utilisateur`** : table renommée pour clarté.
6. **`Alerte.tracker_id` nullable** : le document forçait un tracker sur chaque alerte ; une alerte SOS n'a pas de tracker.
7. **Notification liée à un contact précis** : le document la liait mal.
8. **Tables ajoutées** : `refresh_token`, `code_otp`, `invitation_contact`, `demande_autorite`, `journal_audit` pour un fonctionnement réel.
9. **Distances en haversine** : pas de PostGIS, calculs dans le code.
10. **Chiffrement** : chiffrement au repos côté serveur (AES-256-GCM avec clé maître), pas E2E complet.

### Logo

- Source : `logo.png` 300×300 RGBA, fond transparent.
- Couleur source extraite du logo pour la palette de repli : **#C62828** (rouge foncé / crimson, couleur dominante du fond arrondi du logo).
- La couleur orange de la figure (#FF8F00) est secondaire.
- Le logo est plus petit que 432 px : il sera centré avec marge sur fond blanc/sombre pour l'icône adaptive.
- Icône monochrome : silhouette de la figure (personnage bras levés) en blanc pour la barre de statut.


---

## Version 2.0 : application autonome (sans serveur)

**Problème** : l'application ne fonctionnait que si le backend Node.js tournait sur le PC et que le téléphone était sur le même réseau Wi-Fi. De plus, aucune permission (GPS, micro, SMS) n'était demandée à l'exécution, ce qui empêchait la localisation et l'audio de fonctionner.

**Décision** : toute la logique métier est déplacée sur le téléphone. Le backend n'est plus nécessaire.

| Fonction | Avant (serveur) | Maintenant (téléphone) |
|---|---|---|
| Comptes | API + JWT | Base locale, mots de passe PBKDF2-HMAC-SHA256 (120 000 itérations, sel 16 octets) |
| 2FA | Code e-mail via serveur | TOTP RFC 6238 (application d'authentification), hors-ligne |
| Mot de passe oublié | E-mail | Code de récupération remis à l'inscription (haché), renouvelé à chaque usage |
| Notification des contacts | Socket.IO + lien de suivi web | SMS directs (SmsManager), lien Google Maps, mises à jour périodiques |
| Stockage | SQLite serveur | Room + SQLCipher (AES-256), phrase de passe aléatoire protégée par l'Android Keystore |
| Preuves audio | Upload + chiffrement serveur | AES-256-GCM avec clé non extractible de l'Android Keystore, empreinte SHA-256 du contenu original |
| Accès des autorités | Demande / approbation via serveur | Export d'un dossier ZIP après ré-authentification + motif, journalisé (journal d'audit local) |
| Trackers | Géorepérage serveur | Géorepérage local (haversine), notification locale, alerte « déplacement_suspect » |

**Limites assumées**
- Les contacts reçoivent des SMS (facturés selon le forfait) et non un suivi en direct sur une page web : c'est le seul canal fiable sans serveur ni Internet.
- Les preuves ne sont pas transmises automatiquement : l'utilisateur exporte le dossier quand il le décide (cadre contrôlé).
- Les positions des trackers proviennent de la saisie (coordonnées transmises par le détecteur), de la position du téléphone ou de la simulation : l'intégration d'un modèle matériel précis (BLE/GSM) dépendra du détecteur choisi.
- Les données sont liées au téléphone : une désinstallation efface tout (pas de sauvegarde cloud, volontairement).
- Les fonds de carte OpenStreetMap nécessitent Internet au premier affichage (ils sont ensuite mis en cache).
