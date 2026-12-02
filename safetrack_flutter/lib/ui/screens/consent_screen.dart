import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:provider/provider.dart';

import '../../app_services.dart';
import '../widgets/common.dart';

/// Consentements explicites (RGPD) puis demande des autorisations du téléphone.
class ConsentScreen extends StatefulWidget {
  const ConsentScreen({super.key});

  @override
  State<ConsentScreen> createState() => _ConsentScreenState();
}

class _ConsentScreenState extends State<ConsentScreen> {
  bool _busy = false;

  Future<void> _accept() async {
    setState(() => _busy = true);
    final s = context.read<AppServices>();
    try {
      await s.users.updateConsent(true, true);
      await corePermissions().request();
      await s.notifications.requestPermission();
    } catch (_) {}
    s.settings.consentDone = true;
    await s.engine.sync();
  }

  @override
  Widget build(BuildContext context) {
    final sms = Platform.isAndroid
        ? "En cas d'alerte, SafeTrack envoie directement depuis votre téléphone un SMS à vos contacts de confiance avec votre position. Aucun serveur ni connexion Internet n'est nécessaire. Les SMS sont facturés selon votre forfait."
        : "En cas d'alerte, SafeTrack prépare un SMS à vos contacts de confiance avec votre position : il suffit de toucher « Envoyer ». Aucun serveur n'est nécessaire.";
    return Scaffold(
      appBar: AppBar(title: const Text('Autorisations nécessaires')),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(24),
          children: [
            Text('Votre sécurité en toute transparence', style: Theme.of(context).textTheme.headlineSmall),
            const SizedBox(height: 24),
            const _ConsentItem(
              icon: Icons.location_on_outlined,
              title: 'Partage de localisation',
              text: 'Permet de partager votre position avec vos contacts de confiance en cas d\'alerte.',
            ),
            const _ConsentItem(
              icon: Icons.mic_none,
              title: 'Enregistrement audio',
              text: "Permet d'enregistrer l'environnement sonore comme preuve en cas d'alerte. Les enregistrements sont chiffrés sur le téléphone.",
            ),
            _ConsentItem(icon: Icons.sms_outlined, title: "Envoi de SMS d'alerte", text: sms),
            const _ConsentItem(
              icon: Icons.notifications_none,
              title: 'Notifications',
              text: "Affiche le décompte avant l'alerte (avec un bouton Annuler) et vous prévient si un objet surveillé s'éloigne.",
            ),
            const SizedBox(height: 8),
            Text(
              'Vous pourrez retirer ces autorisations à tout moment dans les réglages du téléphone ou dans Profil > Gestion des consentements.',
              style: Theme.of(context).textTheme.bodySmall,
            ),
            const SizedBox(height: 24),
            SizedBox(
              height: 52,
              child: FilledButton(
                onPressed: _busy ? null : _accept,
                child: _busy ? const CircularProgressIndicator() : const Text('Accepter et continuer'),
              ),
            ),
            TextButton(
              onPressed: _busy
                  ? null
                  : () async {
                      final s = context.read<AppServices>();
                      s.settings.consentDone = true;
                      await s.engine.sync();
                    },
              child: const Text('Plus tard'),
            ),
            if (_busy) ...[
              const SizedBox(height: 8),
              const Text('Répondez aux demandes du téléphone…', textAlign: TextAlign.center),
            ],
          ],
        ),
      ),
    );
  }
}

class _ConsentItem extends StatelessWidget {
  const _ConsentItem({required this.icon, required this.title, required this.text});

  final IconData icon;
  final String title, text;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(bottom: 20),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            CircleAvatar(
              backgroundColor: Theme.of(context).colorScheme.primaryContainer,
              child: Icon(icon, color: Theme.of(context).colorScheme.onPrimaryContainer),
            ),
            const SizedBox(width: 16),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(title, style: Theme.of(context).textTheme.titleMedium),
                  const SizedBox(height: 4),
                  Text(text),
                ],
              ),
            ),
          ],
        ),
      );
}

/// Accès rapide aux réglages de l'application.
Future<void> openPermissionSettings() => openAppSettings();
