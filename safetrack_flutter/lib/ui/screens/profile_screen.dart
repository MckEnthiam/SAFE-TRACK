import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../app_services.dart';
import '../../core/format.dart';
import '../../data/models.dart';
import '../../data/repositories.dart';
import '../../data/settings.dart';
import '../widgets/common.dart';
import 'history_screens.dart';
import 'tracker_screen.dart';

class ProfileScreen extends StatelessWidget {
  const ProfileScreen({super.key});

  void _push(BuildContext context, Widget page) =>
      Navigator.of(context).push(MaterialPageRoute(builder: (_) => page));

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    final cs = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(title: const Text('Profil')),
      body: StreamView<User?>(
        create: s.users.watch,
        builder: (context, user, loading) {
          if (loading || user == null) return const Center(child: CircularProgressIndicator());
          return ListView(
            children: [
              Padding(
                padding: const EdgeInsets.all(16),
                child: Row(
                  children: [
                    CircleAvatar(
                      radius: 32,
                      backgroundColor: cs.primaryContainer,
                      child: Text(user.nom.isEmpty ? '?' : user.nom[0].toUpperCase(),
                          style: TextStyle(fontSize: 28, color: cs.onPrimaryContainer)),
                    ),
                    const SizedBox(width: 16),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(user.nom, style: Theme.of(context).textTheme.titleLarge),
                          Text(user.email),
                          if (user.telephone != null) Text(user.telephone!, style: TextStyle(color: cs.onSurfaceVariant)),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
              ListTile(
                leading: const Icon(Icons.edit_outlined),
                title: const Text('Modifier le profil'),
                onTap: () => _editProfile(context, user),
              ),
              ListTile(
                leading: const Icon(Icons.gps_fixed),
                title: const Text('Trackers'),
                subtitle: const Text('Objets suivis et balises Bluetooth'),
                onTap: () => _push(context, const TrackerScreen()),
              ),
              ListTile(
                leading: const Icon(Icons.gavel_outlined),
                title: const Text('Preuves & autorités'),
                subtitle: const Text("Dossiers de preuves et journal d'audit"),
                onTap: () => _push(context, const AuthorityScreen()),
              ),
              const Divider(),
              const _Header('Sécurité & Confidentialité'),
              SwitchListTile(
                secondary: const Icon(Icons.verified_user_outlined),
                title: const Text('Authentification à deux facteurs'),
                subtitle: const Text("Code d'une application d'authentification demandé à la connexion"),
                value: user.deuxFacteursActif,
                onChanged: (v) => v ? _enable2FA(context) : _disable2FA(context),
              ),
              ListTile(
                leading: const Icon(Icons.fact_check_outlined),
                title: const Text('Gestion des consentements'),
                onTap: () => _consents(context, user),
              ),
              ListTile(
                leading: const Icon(Icons.download_outlined),
                title: const Text('Exporter mes données'),
                subtitle: const Text('Fichier JSON (RGPD)'),
                onTap: () async {
                  try {
                    final f = await s.users.exportData();
                    await shareFile(f, 'Mes données SafeTrack');
                  } catch (e) {
                    if (context.mounted) showSnack(context, errorText(e), error: true);
                  }
                },
              ),
              const Divider(),
              ListTile(
                leading: const Icon(Icons.settings_outlined),
                title: const Text('Paramètres'),
                onTap: () => _push(context, const SettingsScreen()),
              ),
              ListTile(
                leading: const Icon(Icons.description_outlined),
                title: const Text("Conditions d'utilisation"),
                onTap: () => _push(context, const LegalScreen(privacy: false)),
              ),
              ListTile(
                leading: const Icon(Icons.privacy_tip_outlined),
                title: const Text('Politique de confidentialité'),
                onTap: () => _push(context, const LegalScreen(privacy: true)),
              ),
              ListTile(
                leading: const Icon(Icons.info_outline),
                title: const Text('À propos'),
                onTap: () => _push(context, const AboutScreen()),
              ),
              const Divider(),
              ListTile(
                leading: const Icon(Icons.logout),
                title: const Text('Se déconnecter'),
                onTap: () async {
                  if (await s.alerts.active() != null) {
                    if (context.mounted) {
                      showSnack(context, "Terminez d'abord l'alerte en cours avant de vous déconnecter.", error: true);
                    }
                    return;
                  }
                  s.settings.guardEnabled = false;
                  await s.auth.logout();
                },
              ),
              ListTile(
                leading: Icon(Icons.delete_forever_outlined, color: cs.error),
                title: Text('Supprimer mon compte', style: TextStyle(color: cs.error)),
                onTap: () => _deleteAccount(context),
              ),
              const SizedBox(height: 24),
            ],
          );
        },
      ),
    );
  }

  Future<void> _editProfile(BuildContext context, User user) async {
    final s = context.read<AppServices>();
    final nom = TextEditingController(text: user.nom);
    final tel = TextEditingController(text: user.telephone);
    await showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Modifier le profil'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(controller: nom, decoration: const InputDecoration(labelText: 'Nom complet')),
            const SizedBox(height: 12),
            TextField(
                controller: tel, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Téléphone')),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Annuler')),
          FilledButton(
            onPressed: () async {
              if (await runGuarded(ctx, () => s.users.updateProfile(nom.text, tel.text)) && ctx.mounted) Navigator.pop(ctx);
            },
            child: const Text('Enregistrer'),
          ),
        ],
      ),
    );
  }

  Future<void> _consents(BuildContext context, User user) async {
    final s = context.read<AppServices>();
    var loc = user.consentementLocalisation, mic = user.consentementMicro;
    await showDialog<void>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setLocal) => AlertDialog(
          title: const Text('Consentements'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Partage de la localisation'),
                value: loc,
                onChanged: (v) => setLocal(() => loc = v),
              ),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Enregistrement audio'),
                value: mic,
                onChanged: (v) => setLocal(() => mic = v),
              ),
              const Text(
                "Pour retirer complètement l'accès, désactivez aussi l'autorisation dans les réglages du téléphone.",
                style: TextStyle(fontSize: 13),
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Annuler')),
            FilledButton(
              onPressed: () async {
                if (await runGuarded(ctx, () => s.users.updateConsent(loc, mic)) && ctx.mounted) Navigator.pop(ctx);
              },
              child: const Text('Enregistrer'),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _enable2FA(BuildContext context) async {
    final s = context.read<AppServices>();
    final TwoFactorSetup setup;
    try {
      setup = await s.users.prepare2FA();
    } catch (e) {
      if (context.mounted) showSnack(context, errorText(e), error: true);
      return;
    }
    if (!context.mounted) return;
    final code = TextEditingController();
    await showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Activer la 2FA'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text('1. Scannez ce QR code avec Google Authenticator, Microsoft Authenticator ou Aegis :'),
              const SizedBox(height: 12),
              Center(
                child: Container(
                  color: Colors.white,
                  padding: const EdgeInsets.all(8),
                  child: QrImageView(data: setup.uri, size: 180),
                ),
              ),
              const SizedBox(height: 8),
              const Text('2. Ou saisissez la clé :'),
              SelectableText(setup.secret, style: const TextStyle(fontFamily: 'monospace', fontWeight: FontWeight.bold)),
              TextButton.icon(
                icon: const Icon(Icons.copy, size: 18),
                label: const Text('Copier la clé'),
                onPressed: () => Clipboard.setData(ClipboardData(text: setup.secret)),
              ),
              TextButton.icon(
                icon: const Icon(Icons.open_in_new, size: 18),
                label: const Text("Ouvrir dans l'application d'authentification"),
                onPressed: () => launchUrl(Uri.parse(setup.uri)),
              ),
              const SizedBox(height: 8),
              const Text('3. Saisissez le code à 6 chiffres affiché :'),
              const SizedBox(height: 8),
              TextField(controller: code, keyboardType: TextInputType.number, maxLength: 6),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Annuler')),
          FilledButton(
            onPressed: () async {
              final ok = await runGuarded(ctx, () => s.users.confirm2FA(setup.secret, code.text),
                  success: 'Authentification à deux facteurs activée');
              if (ok && ctx.mounted) Navigator.pop(ctx);
            },
            child: const Text('Activer'),
          ),
        ],
      ),
    );
  }

  Future<void> _disable2FA(BuildContext context) async {
    final s = context.read<AppServices>();
    final code = TextEditingController();
    await showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Désactiver la 2FA'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Text("Saisissez le code actuel de votre application d'authentification."),
            TextField(controller: code, keyboardType: TextInputType.number, maxLength: 6),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Annuler')),
          FilledButton(
            onPressed: () async {
              final ok = await runGuarded(ctx, () => s.users.disable2FA(code.text), success: '2FA désactivée');
              if (ok && ctx.mounted) Navigator.pop(ctx);
            },
            child: const Text('Désactiver'),
          ),
        ],
      ),
    );
  }

  Future<void> _deleteAccount(BuildContext context) async {
    final s = context.read<AppServices>();
    if (await s.alerts.active() != null) {
      if (context.mounted) showSnack(context, "Terminez d'abord l'alerte en cours.", error: true);
      return;
    }
    if (!context.mounted) return;
    final pwd = await askPassword(
      context,
      title: 'Supprimer mon compte',
      message: 'Cette action est irréversible. Contacts, trackers, historique et preuves seront définitivement effacés de ce téléphone.',
      confirm: 'Supprimer',
    );
    if (pwd == null || !context.mounted) return;
    s.settings.guardEnabled = false;
    await runGuarded(context, () => s.users.deleteAccount(pwd));
  }
}

class _Header extends StatelessWidget {
  const _Header(this.text);
  final String text;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 8, 16, 4),
        child: Text(text, style: TextStyle(color: Theme.of(context).colorScheme.primary, fontWeight: FontWeight.w600)),
      );
}

// ====================================================================== Paramètres

class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key});

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  late final _number = TextEditingController(text: context.read<Settings>().emergencyNumber);
  String? _testResult;
  bool _testing = false;

  Future<void> _test() async {
    final s = context.read<AppServices>();
    setState(() {
      _testing = true;
      _testResult = null;
    });
    try {
      if (Platform.isAndroid) {
        final reason = await s.native.smsUnavailableReason();
        if (reason != null) {
          setState(() => _testResult = 'Envoi impossible. $reason');
          return;
        }
      }
      final (ok, total) = await s.notifier.sendTest(s.settings.userId!);
      setState(() => _testResult = total == 0
          ? 'Aucun contact ne reçoit les alertes. Ajoutez-en dans l\'onglet Contacts.'
          : ok == total
              ? 'SMS de test remis au réseau pour $ok contact(s). Vérifiez qu\'ils l\'ont bien reçu.'
              : '$ok SMS envoyé(s) sur $total. Vérifiez les numéros et votre crédit.');
    } finally {
      if (mounted) setState(() => _testing = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final settings = context.watch<Settings>();
    final s = context.read<AppServices>();
    return Scaffold(
      appBar: AppBar(title: const Text('Paramètres')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const InfoCard(
            icon: Icons.phonelink_lock,
            text: 'Mode autonome : SafeTrack fonctionne entièrement sur ce téléphone, sans serveur. '
                'Les alertes partent par SMS (réseau GSM, sans Internet). Vos données sont chiffrées sur l\'appareil.',
          ),
          const MissingPermissionsCard(),
          if (Platform.isAndroid) ...[
            const SectionTitle('Mises à jour de position pendant une alerte'),
            Text('Un SMS avec votre nouvelle position est envoyé au plus toutes les ${settings.smsIntervalMinutes} minute(s) '
                'si vous vous déplacez (et au moins toutes les 10 minutes sinon).'),
            Slider(
              value: settings.smsIntervalMinutes.toDouble(),
              min: 1,
              max: 15,
              divisions: 14,
              label: '${settings.smsIntervalMinutes} min',
              onChanged: (v) => settings.smsIntervalMinutes = v.round(),
            ),
            const Divider(),
          ],
          SwitchListTile(
            contentPadding: EdgeInsets.zero,
            title: const Text('Effets sonores', style: TextStyle(fontWeight: FontWeight.bold)),
            subtitle: const Text(
                "Bips du décompte, son de déclenchement et de fin d'alerte. Ils se taisent aussi quand le téléphone est en mode silencieux."),
            value: settings.soundEffects,
            onChanged: (v) {
              settings.soundEffects = v;
              if (v) s.sounds.confirmed();
            },
          ),
          const Divider(),
          const SectionTitle('Numéro des secours'),
          const Text("Proposé en un geste sur l'écran d'alerte (117 : police au Togo, 118 : pompiers, 112 : urgence internationale)."),
          const SizedBox(height: 12),
          TextField(
            controller: _number,
            keyboardType: TextInputType.phone,
            decoration: const InputDecoration(labelText: "Numéro d'urgence"),
            onChanged: (v) {
              if (v.trim().isNotEmpty) settings.emergencyNumber = v;
            },
          ),
          if (Platform.isAndroid) ...[
            const Divider(height: 32),
            const SectionTitle('Fiabilité en arrière-plan'),
            const Text(
                'Certains téléphones (Tecno, Infinix, Xiaomi, Samsung…) arrêtent les applications pour économiser la batterie. '
                'Pour que l\'alerte et la protection ne soient jamais interrompues, réglez SafeTrack sur « Non restreinte ».'),
            const SizedBox(height: 8),
            OutlinedButton(onPressed: s.native.openBatterySettings, child: const Text('Ouvrir les réglages de batterie')),
          ],
          const Divider(height: 32),
          const SectionTitle("Tester l'envoi"),
          Text(Platform.isAndroid
              ? "Envoie un SMS de test (sans déclencher d'alerte) aux contacts qui reçoivent les alertes."
              : 'Prépare un SMS de test dans Messages pour les contacts qui reçoivent les alertes.'),
          const SizedBox(height: 8),
          FilledButton(
            onPressed: _testing ? null : _test,
            child: _testing ? const CircularProgressIndicator() : const Text('Envoyer un SMS de test'),
          ),
          if (_testResult != null) ...[
            const SizedBox(height: 8),
            Text(_testResult!, style: TextStyle(color: Theme.of(context).colorScheme.primary)),
          ],
        ],
      ),
    );
  }
}

// ====================================================================== Preuves & autorités

class AuthorityScreen extends StatelessWidget {
  const AuthorityScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    return Scaffold(
      appBar: AppBar(title: const Text('Preuves & autorités')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const InfoCard(
            icon: Icons.gavel,
            text: "En cas d'enquête, ouvrez l'alerte concernée puis « Exporter le dossier de preuves ». "
                'Le dossier contient un rapport, le trajet GPS horodaté, les enregistrements audio et leurs empreintes SHA-256 '
                "permettant de prouver qu'ils n'ont pas été modifiés. Vous seul décidez à qui le transmettre ; chaque export est consigné ci-dessous.",
          ),
          const SectionTitle('Alertes'),
          StreamView<List<Alert>>(
            create: s.alerts.watchAll,
            builder: (context, list, loading) {
              final alerts = list ?? const <Alert>[];
              if (!loading && alerts.isEmpty) return const Text('Aucune alerte pour le moment.');
              return Column(
                children: [
                  for (final a in alerts)
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: const Icon(Icons.folder_outlined),
                      title: Text(alertTypeLabel(a.type)),
                      subtitle: Text(displayDate(a.dateDebut)),
                      trailing: const Icon(Icons.chevron_right),
                      onTap: () =>
                          Navigator.of(context).push(MaterialPageRoute(builder: (_) => AlertDetailScreen(alertId: a.id))),
                    ),
                ],
              );
            },
          ),
          const SectionTitle("Journal d'audit"),
          StreamView<List<AuditEntry>>(
            create: s.users.watchAudit,
            builder: (context, list, loading) {
              final entries = list ?? const <AuditEntry>[];
              if (!loading && entries.isEmpty) return const Text('Aucune action enregistrée.');
              return Column(
                children: [
                  for (final e in entries.take(200))
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      dense: true,
                      title: Text('${displayDate(e.date)} • ${e.action.replaceAll('_', ' ')}'),
                      subtitle: Text(e.details),
                    ),
                ],
              );
            },
          ),
        ],
      ),
    );
  }
}

// ====================================================================== Textes légaux et à propos

class LegalScreen extends StatelessWidget {
  const LegalScreen({super.key, required this.privacy});
  final bool privacy;

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    final sections = privacy
        ? const [
            ('Politique de confidentialité', 'SafeTrack respecte la confidentialité de vos données personnelles (RGPD).'),
            (
              'Où sont vos données ?',
              "Uniquement sur votre téléphone. Le compte, les contacts, l'historique et les positions sont enregistrés dans une base chiffrée "
                  '(SQLCipher, AES-256). Les enregistrements audio sont chiffrés en AES-256-GCM avec une clé conservée dans le coffre sécurisé '
                  'du téléphone. Aucun serveur SafeTrack ne reçoit vos données.'
            ),
            (
              'Qui reçoit quoi ?',
              'Lors d\'une alerte, seuls les contacts de confiance que vous avez choisis reçoivent un SMS, selon les droits que vous leur avez '
                  'accordés (alerte, position, information sur les preuves). Les preuves ne sortent du téléphone que si vous exportez vous-même '
                  'le dossier ; chaque export est consigné dans le journal d\'audit.'
            ),
            (
              'Vos droits',
              'Vous pouvez exporter vos données (Profil > Exporter mes données) et supprimer définitivement votre compte et toutes vos données à tout moment.'
            ),
            (
              'Cartes',
              'Seuls les fonds de carte OpenStreetMap (OpenFreeMap) sont téléchargés depuis Internet ; aucune donnée personnelle n\'est transmise à cette occasion.'
            ),
          ]
        : const [
            (
              "Conditions Générales d'Utilisation",
              "SafeTrack est une solution d'assistance et de sécurité personnelle. En utilisant cette application, vous acceptez "
                  "l'ensemble des conditions d'utilisation relatives aux services de géolocalisation et d'alerte d'urgence."
            ),
            (
              'Responsabilité',
              "SafeTrack complète, sans les remplacer, les services d'urgence officiels. L'envoi des SMS dépend du réseau mobile et du "
                  "crédit de l'utilisateur ; en cas de danger immédiat, appelez aussi les secours."
            ),
            (
              'Usage loyal',
              "Les fonctions d'enregistrement et de localisation ne doivent être utilisées que pour votre propre sécurité ou celle de vos "
                  'objets, dans le respect de la vie privée d\'autrui.'
            ),
          ];
    return Scaffold(
      appBar: AppBar(title: Text(privacy ? 'Politique de confidentialité' : "Conditions d'utilisation")),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          for (final (title, body) in sections) ...[
            Text(title, style: t.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
            const SizedBox(height: 6),
            Text(body, style: t.bodyMedium?.copyWith(height: 1.5)),
            const SizedBox(height: 18),
          ],
        ],
      ),
    );
  }
}

class AboutScreen extends StatelessWidget {
  const AboutScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    return Scaffold(
      appBar: AppBar(title: const Text('À propos')),
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              ClipRRect(borderRadius: BorderRadius.circular(24), child: Image.asset('assets/logo.png', width: 96)),
              const SizedBox(height: 16),
              Text('SafeTrack', style: Theme.of(context).textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.bold)),
              const SizedBox(height: 8),
              const Text("Application de sécurité personnelle et de suivi d'urgence", textAlign: TextAlign.center),
              const SizedBox(height: 16),
              FutureBuilder<String>(
                future: s.native.appVersion(),
                builder: (_, snap) => Text('Version : ${snap.data?.isNotEmpty == true ? snap.data : '3.0.0'}'),
              ),
              const SizedBox(height: 24),
              TextButton(
                onPressed: () => showLicensePage(context: context, applicationName: 'SafeTrack'),
                child: const Text('Licences des composants'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
