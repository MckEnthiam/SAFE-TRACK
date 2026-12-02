import 'package:material_ui/material_ui.dart';
import 'package:flutter_native_contact_picker/flutter_native_contact_picker.dart' as picker;
import 'package:provider/provider.dart';
import 'package:share_plus/share_plus.dart';

import '../../app_services.dart';
import '../../data/models.dart';
import '../widgets/common.dart';

class ContactsScreen extends StatelessWidget {
  const ContactsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    return Scaffold(
      appBar: AppBar(title: const Text('Contacts')),
      floatingActionButton: FloatingActionButton.extended(
        icon: const Icon(Icons.person_add),
        label: const Text('Ajouter'),
        onPressed: () => showContactEditor(context),
      ),
      body: StreamView<List<Contact>>(
        create: s.contacts.watch,
        builder: (context, contacts, loading) {
          if (loading) return const Center(child: CircularProgressIndicator());
          final list = contacts ?? const <Contact>[];
          if (list.isEmpty) {
            return EmptyState(
              icon: Icons.people_outline,
              title: 'Aucun contact de confiance',
              text: 'Ajoutez des proches pour qu\'ils puissent être alertés en cas d\'urgence.',
              action: FilledButton.icon(
                icon: const Icon(Icons.person_add),
                label: const Text('Ajouter un contact'),
                onPressed: () => showContactEditor(context),
              ),
            );
          }
          return ListView(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 96),
            children: [
              Text('Choisissez pour chaque contact ce qu\'il reçoit : alertes, position, preuves.',
                  style: TextStyle(color: Theme.of(context).colorScheme.onSurfaceVariant)),
              const SizedBox(height: 8),
              for (final c in list) _ContactCard(contact: c),
            ],
          );
        },
      ),
    );
  }
}

class _ContactCard extends StatelessWidget {
  const _ContactCard({required this.contact});
  final Contact contact;

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    final c = contact;
    final cs = Theme.of(context).colorScheme;
    final rights = [
      if (c.droitAlertes) 'Alertes',
      if (c.droitPosition) 'Position',
      if (c.droitPreuves) 'Preuves',
    ];
    final revoked = !c.isActive;
    return Card(
      elevation: 0,
      color: cs.surfaceContainerHigh,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 8, 4),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                CircleAvatar(child: Text(c.nom.isEmpty ? '?' : c.nom[0].toUpperCase())),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(c.nom, style: Theme.of(context).textTheme.titleMedium),
                      Text(c.telephone, style: TextStyle(color: cs.onSurfaceVariant)),
                    ],
                  ),
                ),
                Chip(
                  label: Text(revoked ? 'Révoqué' : 'Actif'),
                  backgroundColor: revoked ? cs.errorContainer : cs.primaryContainer,
                  side: BorderSide.none,
                ),
              ],
            ),
            const SizedBox(height: 8),
            Text(rights.isEmpty ? 'Ne reçoit rien' : 'Reçoit : ${rights.join(', ')}'),
            Wrap(
              children: [
                TextButton.icon(
                  icon: const Icon(Icons.sms_outlined, size: 18),
                  label: const Text('Inviter'),
                  onPressed: () => SharePlus.instance.share(ShareParams(
                    text: "Bonjour ${c.nom}, je t'ai ajouté(e) comme contact de confiance dans SafeTrack. "
                        'En cas de danger, tu recevras un SMS avec ma position. Merci de garder ton téléphone joignable.',
                  )),
                ),
                TextButton.icon(
                  icon: const Icon(Icons.edit_outlined, size: 18),
                  label: const Text('Modifier'),
                  onPressed: () => showContactEditor(context, contact: c),
                ),
                TextButton.icon(
                  icon: Icon(revoked ? Icons.check_circle_outline : Icons.block, size: 18),
                  label: Text(revoked ? 'Réactiver' : 'Révoquer'),
                  onPressed: () async {
                    if (!revoked &&
                        !await confirmDialog(context,
                            title: 'Révoquer ${c.nom} ?',
                            message: 'Ce contact ne recevra plus vos alertes ni votre position.',
                            confirm: 'Révoquer')) {
                      return;
                    }
                    if (context.mounted) await runGuarded(context, () => s.contacts.setStatus(c.id, revoked ? 'actif' : 'revoque'));
                  },
                ),
                TextButton.icon(
                  style: TextButton.styleFrom(foregroundColor: cs.error),
                  icon: const Icon(Icons.delete_outline, size: 18),
                  label: const Text('Supprimer'),
                  onPressed: () async {
                    if (await confirmDialog(context,
                            title: 'Supprimer ${c.nom} ?',
                            message: 'Ce contact ne recevra plus vos alertes ni votre position.',
                            confirm: 'Supprimer',
                            destructive: true) &&
                        context.mounted) {
                      await runGuarded(context, () => s.contacts.remove(c.id));
                    }
                  },
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

/// Ajout ou modification d'un contact (avec choix dans le répertoire du téléphone).
Future<void> showContactEditor(BuildContext context, {Contact? contact}) => showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (_) => _ContactEditor(contact: contact),
    );

class _ContactEditor extends StatefulWidget {
  const _ContactEditor({this.contact});
  final Contact? contact;

  @override
  State<_ContactEditor> createState() => _ContactEditorState();
}

class _ContactEditorState extends State<_ContactEditor> {
  late final _nom = TextEditingController(text: widget.contact?.nom);
  late final _tel = TextEditingController(text: widget.contact?.telephone);
  late bool _alertes = widget.contact?.droitAlertes ?? true;
  late bool _position = widget.contact?.droitPosition ?? true;
  late bool _preuves = widget.contact?.droitPreuves ?? false;
  String? _error;
  bool _busy = false;

  Future<void> _pick() async {
    try {
      final picked = await picker.FlutterNativeContactPicker().selectPhoneNumber();
      if (picked == null) return;
      setState(() {
        if ((picked.fullName ?? '').isNotEmpty) _nom.text = picked.fullName!;
        final number = picked.selectedPhoneNumber ?? (picked.phoneNumbers?.isNotEmpty == true ? picked.phoneNumbers!.first : null);
        if (number != null) _tel.text = number;
      });
    } catch (_) {
      if (mounted) showSnack(context, "Impossible d'ouvrir le répertoire", error: true);
    }
  }

  Future<void> _save() async {
    final s = context.read<AppServices>();
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      if (widget.contact == null) {
        await s.contacts.add(_nom.text, _tel.text, alertes: _alertes, position: _position, preuves: _preuves);
      } else {
        await s.contacts.edit(widget.contact!.id, _nom.text, _tel.text, alertes: _alertes, position: _position, preuves: _preuves);
      }
      if (mounted) Navigator.pop(context);
    } catch (e) {
      if (mounted) setState(() => _error = errorText(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Padding(
        padding: EdgeInsets.fromLTRB(24, 0, 24, MediaQuery.viewInsetsOf(context).bottom + 24),
        child: SingleChildScrollView(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(widget.contact == null ? 'Ajouter un contact' : 'Modifier le contact',
                  style: Theme.of(context).textTheme.titleLarge),
              const SizedBox(height: 12),
              OutlinedButton.icon(
                  icon: const Icon(Icons.contacts_outlined), label: const Text('Choisir dans le répertoire'), onPressed: _pick),
              const SizedBox(height: 16),
              TextField(
                  controller: _nom,
                  textCapitalization: TextCapitalization.words,
                  decoration: const InputDecoration(labelText: 'Nom du contact')),
              const SizedBox(height: 12),
              TextField(
                  controller: _tel,
                  keyboardType: TextInputType.phone,
                  decoration: const InputDecoration(labelText: 'Numéro de téléphone', hintText: '+228 90 00 00 00')),
              const SizedBox(height: 12),
              const SectionTitle('Droits accordés'),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Recevoir les alertes'),
                value: _alertes,
                onChanged: (v) => setState(() => _alertes = v ?? false),
              ),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Voir ma position'),
                value: _position,
                onChanged: (v) => setState(() => _position = v ?? false),
              ),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Être informé des preuves'),
                value: _preuves,
                onChanged: (v) => setState(() => _preuves = v ?? false),
              ),
              if (_error != null) Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
              const SizedBox(height: 12),
              Row(
                mainAxisAlignment: MainAxisAlignment.end,
                children: [
                  TextButton(onPressed: () => Navigator.pop(context), child: const Text('Annuler')),
                  const SizedBox(width: 8),
                  FilledButton(onPressed: _busy ? null : _save, child: const Text('Enregistrer')),
                ],
              ),
            ],
          ),
        ),
      );
}
