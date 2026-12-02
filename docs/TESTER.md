# Guide de test — SafeTrack 2.0 (mode autonome)

Aucun serveur n'est nécessaire : ne lancez rien sur le PC. Installez l'application et testez directement sur le téléphone.

> Sur émulateur, l'envoi de SMS est simulé par l'émulateur (pas de vrai SMS) et la position se règle dans
> Extended Controls (⋮) > Location. Pour un test réaliste, utilisez un vrai téléphone avec carte SIM.

## 1. Création du compte

1. Lancer l'app > « Pas encore de compte ? »
2. Remplir nom, e-mail, téléphone, mot de passe (8 caractères minimum)
3. Un **code de récupération** s'affiche (ex : `7KQ2-M9XD-4TPA`) : le noter
4. Écran des consentements > « Accepter et continuer » > accepter les autorisations Android
5. Au prochain lancement, la session est conservée (pas besoin de se reconnecter)

## 2. Mot de passe oublié

1. Se déconnecter (Profil > Se déconnecter) > « Mot de passe oublié ? »
2. Saisir e-mail + code de récupération + nouveau mot de passe
3. Un **nouveau** code de récupération est affiché (l'ancien est consommé)

## 3. Authentification à deux facteurs (2FA)

1. Profil > activer « Authentification à deux facteurs »
2. Ajouter la clé dans Google Authenticator / Aegis, saisir le code à 6 chiffres
3. Se déconnecter puis se reconnecter : le code est demandé après le mot de passe

## 4. Contacts de confiance

1. Onglet Contacts > « Ajouter un contact » (saisie ou « Choisir dans le répertoire »)
2. Choisir les droits : alertes, position, preuves
3. Crayon = modifier ; corbeille = supprimer ; puce « Actif » = suspendre/réactiver
4. Profil > Paramètres > « Envoyer un SMS de test » : le contact doit recevoir le SMS

## 5. Alerte SOS

1. Accueil > appui long sur SOS (3 s) → décompte de 5 s annulable
2. À 0, l'alerte démarre : notification persistante, écran « Alerte en cours »
3. Les contacts (droit alertes/position) reçoivent un SMS avec le lien Google Maps
   (au plus tard 15 s après, même sans position GPS)
4. En se déplaçant, des SMS de mise à jour sont envoyés (intervalle réglable dans Paramètres)
5. L'audio est enregistré par segments de 30 s, chiffrés
6. « Terminer l'alerte » + mot de passe → SMS de fin envoyé aux contacts
7. Fermer l'application pendant l'alerte : le service continue ; à la réouverture, l'accueil affiche « ALERTE EN COURS »

Variantes : secouer fortement le téléphone 3 fois (type « Secousse ») ; détection de chute (type « Chute »).
Les deux détections s'activent/désactivent sur l'accueil (réglage mémorisé).

## 6. Historique et preuves

1. Onglet Historique > filtrer par type > ouvrir une alerte
2. Trajet sur la carte, notifications envoyées, lecture des audios (« intégrité vérifiée » si l'empreinte SHA-256 correspond)
3. « Exporter le dossier de preuves » > motif + mot de passe → fichier ZIP partagé (e-mail, WhatsApp, Bluetooth…)
4. Le ZIP contient `rapport.txt`, `positions.csv`, `audio/`, `empreintes.sha256`
   (contrôle sur PC : `sha256sum -c empreintes.sha256` dans le dossier décompressé)
5. Profil > Preuves & autorités : liste des alertes + journal d'audit (exports, connexions…)

## 7. Trackers d'objets

1. Profil > Trackers (ou bouton sur la carte) > « Ajouter un tracker »
2. « Position » > « Utiliser la position du téléphone » (ou saisir latitude/longitude)
3. « Armer » > rayon (ex : 100 m)
4. « Simuler un vol » (ou saisir une position hors zone) → notification « Déplacement suspect »,
   carte rouge « HORS ZONE », alerte « Déplacement suspect » dans l'historique
5. Onglet Carte : zone orange, position de l'objet et la vôtre

## 8. Données personnelles

- Profil > « Exporter mes données » → fichier JSON
- Profil > « Supprimer mon compte » (mot de passe) → toutes les données et preuves sont effacées
