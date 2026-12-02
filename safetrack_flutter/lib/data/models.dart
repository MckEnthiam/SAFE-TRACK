/// Modèles de données (dictionnaire de données de l'analyse fonctionnelle).
library;

bool _b(Object? v) => v == 1 || v == true;
double? _d(Object? v) => v == null ? null : (v as num).toDouble();

class User {
  final String id, nom, email;
  final String? telephone;
  final String motDePasseHash, sel, codeRecuperationHash, creeLe;
  final bool deuxFacteursActif, consentementLocalisation, consentementMicro;
  final String? secretTotp;

  User({
    required this.id,
    required this.nom,
    required this.email,
    this.telephone,
    required this.motDePasseHash,
    required this.sel,
    required this.codeRecuperationHash,
    required this.creeLe,
    this.deuxFacteursActif = false,
    this.secretTotp,
    this.consentementLocalisation = false,
    this.consentementMicro = false,
  });

  factory User.fromRow(Map<String, Object?> r) => User(
        id: r['id'] as String,
        nom: r['nom'] as String,
        email: r['email'] as String,
        telephone: r['telephone'] as String?,
        motDePasseHash: r['motDePasseHash'] as String,
        sel: r['sel'] as String,
        codeRecuperationHash: r['codeRecuperationHash'] as String,
        creeLe: r['creeLe'] as String,
        deuxFacteursActif: _b(r['deuxFacteursActif']),
        secretTotp: r['secretTotp'] as String?,
        consentementLocalisation: _b(r['consentementLocalisation']),
        consentementMicro: _b(r['consentementMicro']),
      );

  Map<String, Object?> toRow() => {
        'id': id,
        'nom': nom,
        'email': email,
        'telephone': telephone,
        'motDePasseHash': motDePasseHash,
        'sel': sel,
        'codeRecuperationHash': codeRecuperationHash,
        'creeLe': creeLe,
        'deuxFacteursActif': deuxFacteursActif ? 1 : 0,
        'secretTotp': secretTotp,
        'consentementLocalisation': consentementLocalisation ? 1 : 0,
        'consentementMicro': consentementMicro ? 1 : 0,
      };
}

class Contact {
  final String id, utilisateurId, nom, telephone;

  /// actif, en_attente ou revoque
  final String statut;
  final bool droitAlertes, droitPosition, droitPreuves;

  Contact({
    required this.id,
    required this.utilisateurId,
    required this.nom,
    required this.telephone,
    required this.statut,
    required this.droitAlertes,
    required this.droitPosition,
    required this.droitPreuves,
  });

  bool get isActive => statut != 'revoque';

  factory Contact.fromRow(Map<String, Object?> r) => Contact(
        id: r['id'] as String,
        utilisateurId: r['utilisateurId'] as String,
        nom: r['nom'] as String,
        telephone: r['telephone'] as String,
        statut: r['statut'] as String,
        droitAlertes: _b(r['droitAlertes']),
        droitPosition: _b(r['droitPosition']),
        droitPreuves: _b(r['droitPreuves']),
      );

  Map<String, Object?> toRow() => {
        'id': id,
        'utilisateurId': utilisateurId,
        'nom': nom,
        'telephone': telephone,
        'statut': statut,
        'droitAlertes': droitAlertes ? 1 : 0,
        'droitPosition': droitPosition ? 1 : 0,
        'droitPreuves': droitPreuves ? 1 : 0,
      };
}

class Tracker {
  final String id, utilisateurId, nom;

  /// GPS, Bluetooth…
  final String typeSignal;

  /// actif, inactif, hors_zone
  final String statut;
  final bool arme;
  final double? ancreLatitude, ancreLongitude, rayon, latitude, longitude;
  final String? dernierePositionLe;
  final String? adresseBle;

  Tracker({
    required this.id,
    required this.utilisateurId,
    required this.nom,
    required this.typeSignal,
    required this.statut,
    this.arme = false,
    this.ancreLatitude,
    this.ancreLongitude,
    this.rayon,
    this.latitude,
    this.longitude,
    this.dernierePositionLe,
    this.adresseBle,
  });

  bool get isBluetooth => typeSignal.toLowerCase() == 'bluetooth';
  bool get hasPosition => latitude != null && longitude != null;
  bool get outOfZone => statut == 'hors_zone';

  factory Tracker.fromRow(Map<String, Object?> r) => Tracker(
        id: r['id'] as String,
        utilisateurId: r['utilisateurId'] as String,
        nom: r['nom'] as String,
        typeSignal: r['typeSignal'] as String,
        statut: r['statut'] as String,
        arme: _b(r['arme']),
        ancreLatitude: _d(r['ancreLatitude']),
        ancreLongitude: _d(r['ancreLongitude']),
        rayon: _d(r['rayon']),
        latitude: _d(r['latitude']),
        longitude: _d(r['longitude']),
        dernierePositionLe: r['dernierePositionLe'] as String?,
        adresseBle: r['adresseBle'] as String?,
      );
}

class Alert {
  final String id, utilisateurId;

  /// manuel, secousse, chute, deplacement_suspect
  final String type;

  /// manuel ou automatique
  final String modeDeclenchement;

  /// active ou terminee
  final String statut;
  final double? latitude, longitude;
  final String dateDebut;
  final String? dateFin, trackerId;

  Alert({
    required this.id,
    required this.utilisateurId,
    required this.type,
    required this.modeDeclenchement,
    required this.statut,
    this.latitude,
    this.longitude,
    required this.dateDebut,
    this.dateFin,
    this.trackerId,
  });

  bool get isActive => statut == 'active';

  factory Alert.fromRow(Map<String, Object?> r) => Alert(
        id: r['id'] as String,
        utilisateurId: r['utilisateurId'] as String,
        type: r['type'] as String,
        modeDeclenchement: r['modeDeclenchement'] as String,
        statut: r['statut'] as String,
        latitude: _d(r['latitude']),
        longitude: _d(r['longitude']),
        dateDebut: r['dateDebut'] as String,
        dateFin: r['dateFin'] as String?,
        trackerId: r['trackerId'] as String?,
      );

  Map<String, Object?> toRow() => {
        'id': id,
        'utilisateurId': utilisateurId,
        'type': type,
        'modeDeclenchement': modeDeclenchement,
        'statut': statut,
        'latitude': latitude,
        'longitude': longitude,
        'dateDebut': dateDebut,
        'dateFin': dateFin,
        'trackerId': trackerId,
      };
}

class GpsPosition {
  final String id, alerteId, horodatage;
  final double latitude, longitude;
  final double? precision;

  GpsPosition({
    required this.id,
    required this.alerteId,
    required this.latitude,
    required this.longitude,
    this.precision,
    required this.horodatage,
  });

  factory GpsPosition.fromRow(Map<String, Object?> r) => GpsPosition(
        id: r['id'] as String,
        alerteId: r['alerteId'] as String,
        latitude: _d(r['latitude'])!,
        longitude: _d(r['longitude'])!,
        precision: _d(r['precision']),
        horodatage: r['horodatage'] as String,
      );
}

class Evidence {
  final String id, alerteId, type, cheminFichier, hashIntegrite, algorithme, vecteurInit, creeLe;
  final int taille, longueurCle;
  final bool estChiffree;

  Evidence({
    required this.id,
    required this.alerteId,
    required this.type,
    required this.cheminFichier,
    required this.taille,
    required this.hashIntegrite,
    required this.estChiffree,
    required this.algorithme,
    required this.longueurCle,
    required this.vecteurInit,
    required this.creeLe,
  });

  factory Evidence.fromRow(Map<String, Object?> r) => Evidence(
        id: r['id'] as String,
        alerteId: r['alerteId'] as String,
        type: r['type'] as String,
        cheminFichier: r['cheminFichier'] as String,
        taille: (r['taille'] as num).toInt(),
        hashIntegrite: r['hashIntegrite'] as String,
        estChiffree: _b(r['estChiffree']),
        algorithme: r['algorithme'] as String,
        longueurCle: (r['longueurCle'] as num).toInt(),
        vecteurInit: r['vecteurInit'] as String,
        creeLe: r['creeLe'] as String,
      );
}

class AlertNotification {
  final String id, alerteId, contactNom, type, canal, statut, envoyeeLe;
  final String? contactId;

  AlertNotification({
    required this.id,
    required this.alerteId,
    this.contactId,
    required this.contactNom,
    required this.type,
    required this.canal,
    required this.statut,
    required this.envoyeeLe,
  });

  factory AlertNotification.fromRow(Map<String, Object?> r) => AlertNotification(
        id: r['id'] as String,
        alerteId: r['alerteId'] as String,
        contactId: r['contactId'] as String?,
        contactNom: r['contactNom'] as String,
        type: r['type'] as String,
        canal: r['canal'] as String,
        statut: r['statut'] as String,
        envoyeeLe: r['envoyeeLe'] as String,
      );
}

class AuditEntry {
  final String id, action, details, date;
  AuditEntry(this.id, this.action, this.details, this.date);

  factory AuditEntry.fromRow(Map<String, Object?> r) =>
      AuditEntry(r['id'] as String, r['action'] as String, r['details'] as String, r['date'] as String);
}

class AlertDetail {
  final Alert alert;
  final List<GpsPosition> positions;
  final List<Evidence> preuves;
  final List<AlertNotification> notifications;
  AlertDetail(this.alert, this.positions, this.preuves, this.notifications);
}
