# Guide de test — SafeTrack

## Comptes de démonstration

Créés par `npm run seed` :

| Rôle | Email | Mot de passe | Nom |
|------|-------|-------------|-----|
| Utilisateur | alice@test.com | MotDePasse10! | Alice Martin |
| Contact | bob@test.com | MotDePasse10! | Bob Dupont |
| Autorité | autorite@test.com | MotDePasse10! | Commissaire Legrand |
| Utilisateur | kodjoakakpo@tmail.com | Verysecuremdp1977 | Kodjo Akakpo |

Bob est déjà ajouté comme contact de confiance d'Alice (actif, reçoit les alertes, voit la position).
Alice a un tracker "Mon Vélo" armé, ancré à Paris (48.8566, 2.3522), rayon 50 m.

## 1. Démarrer le backend

```bash
cd backend
npm install
npm run setup     # Première fois uniquement : génère .env
npm run seed      # Première fois : crée les comptes de test
npm run dev       # Démarre sur http://localhost:3000
```

Vérifier : `curl http://localhost:3000/api/health` doit renvoyer `{"status":"ok",...}`

## 2. Ouvrir dans Android Studio

1. File > Open > sélectionner le dossier `SAFE TRACK`
2. Attendre la synchronisation Gradle (peut prendre quelques minutes la première fois)
3. Si Android Studio demande le JDK : utiliser le JBR intégré (Settings > Build > Gradle > JDK)

## 3. Lancer sur l'émulateur

1. Sélectionner l'AVD (Medium Phone API 37 ou similaire, image **Google APIs**)
2. Run > Run 'app'
3. L'app se lance avec l'écran de démarrage (splash screen avec le logo)

## 4. Donner une position à l'émulateur

1. Dans l'émulateur : Extended Controls (⋮) > Location
2. Entrer des coordonnées (ex : Paris : 48.8566, 2.3522)
3. Cliquer "Set Location"
4. Pour simuler un déplacement : utiliser un fichier GPX ou changer les coordonnées manuellement

## 5. Scénarios de test

### 5.1 Inscription avec OTP

1. Lancer l'app, appuyer sur "Créer un compte"
2. Remplir : nom, e-mail, mot de passe (10 caractères minimum), téléphone
3. Appuyer sur "S'inscrire"
4. Le code OTP s'affiche dans la console du backend (mode développement)
5. Saisir le code sur l'écran de vérification
6. Le compte est créé, redirection vers l'accueil

### 5.2 Connexion

1. Saisir l'e-mail et le mot de passe d'un compte de test
2. Appuyer sur "Se connecter"
3. Si la 2FA est active : saisir le code (affiché dans la console du backend)

### 5.3 Ajout d'un contact de confiance

1. Onglet Contacts > "Ajouter un contact"
2. Saisir nom et téléphone
3. Choisir les droits (alertes, position, preuves)
4. Envoyer l'invitation (SMS via SmsManager si permission accordée)
5. Le contact apparaît avec le statut "En attente"

### 5.4 Déclenchement d'une alerte SOS

1. Écran d'accueil > appui long sur le bouton SOS (3 secondes)
2. Un décompte de 10 secondes s'affiche avec un bouton Annuler
3. À 0 : l'alerte est envoyée automatiquement
4. Le service de premier plan démarre (notification persistante)
5. La position GPS est envoyée en continu
6. L'enregistrement audio démarre
7. Les contacts sont notifiés (Socket.IO + SMS)

### 5.5 Page de suivi dans le navigateur

1. Dans la console du backend, noter le lien de suivi (`http://localhost:3000/t/<jeton>`)
2. Ouvrir ce lien dans le navigateur du PC
3. La carte s'affiche avec la position en temps réel
4. Changer la position de l'émulateur : la carte se met à jour

### 5.6 Arrêt de l'alerte

1. Sur l'écran d'alerte active, appuyer sur "Arrêter l'alerte"
2. Saisir le mot de passe du compte (ou utiliser la biométrie)
3. L'alerte est terminée, le service s'arrête
4. La page de suivi affiche "Alerte terminée"

### 5.7 Consultation de l'historique

1. Onglet Historique
2. Sélectionner l'alerte terminée
3. Voir : carte du trajet, positions, preuves audio (lecteur), notifications envoyées
4. Filtrer par type ou période

### 5.8 Demande d'autorité et approbation

1. Se connecter avec le compte autorité (autorite@test.com)
2. Créer une demande d'accès pour une alerte (motif + numéro de dossier)
3. Se reconnecter avec le compte utilisateur
4. Onglet Profil > Demandes d'autorité : approuver ou refuser
5. Si approuvée : l'autorité peut accéder aux preuves pendant 72h

### 5.9 Tracker et sortie de zone

1. Onglet Carte > Trackers > "Mon Vélo" (créé par seed)
2. Le tracker est armé à Paris (48.8566, 2.3522, rayon 50 m)
3. En build debug : utiliser le simulateur de tracker
4. Envoyer une position hors de la zone (ex : 48.8600, 2.3600)
5. Une alerte DEPLACEMENT_SUSPECT est créée automatiquement
6. Notification reçue dans l'app

## 6. Test sur téléphone réel

1. Connecter le téléphone au même réseau WiFi que le PC
2. Noter l'IP du PC (ex : `ipconfig` → 192.168.1.x)
3. Sur le téléphone : Réglages debug > URL du serveur > `http://192.168.1.x:3000`
4. Tester les mêmes scénarios

## 7. Vérification du thème

1. Réglages de l'émulateur > Affichage > Mode sombre : activer/désactiver
2. L'app bascule instantanément entre clair et sombre
3. Sur Android 12+ : la palette de couleurs vient du fond d'écran (couleurs dynamiques)
4. Sur Android 11 et moins : palette de repli rouge (#C62828)
5. Le bouton SOS reste toujours rouge quel que soit le thème
