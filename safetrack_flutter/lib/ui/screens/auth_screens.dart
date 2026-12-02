import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../../app_services.dart';
import '../../data/repositories.dart';
import '../widgets/common.dart';

class _AuthScaffold extends StatelessWidget {
  const _AuthScaffold({required this.title, required this.children, this.showBack = true});

  final String title;
  final List<Widget> children;
  final bool showBack;

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: showBack ? AppBar(title: Text(title)) : null,
        body: SafeArea(
          child: Center(
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(24),
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 480),
                child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: children),
              ),
            ),
          ),
        ),
      );
}

class _BusyButton extends StatelessWidget {
  const _BusyButton({required this.label, required this.busy, required this.onPressed});

  final String label;
  final bool busy;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) => SizedBox(
        height: 52,
        child: FilledButton(
          onPressed: busy ? null : onPressed,
          child: busy ? const SizedBox.square(dimension: 22, child: CircularProgressIndicator(strokeWidth: 2.5)) : Text(label),
        ),
      );
}

// ====================================================================== Connexion

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final _email = TextEditingController();
  final _password = TextEditingController();
  bool _busy = false;
  String? _error;

  Future<void> _login() async {
    FocusScope.of(context).unfocus();
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final r = await context.read<AppServices>().auth.login(_email.text, _password.text);
      if (r is LoginRequires2FA && mounted) {
        await Navigator.of(context).push(MaterialPageRoute(builder: (_) => OtpScreen(email: r.email)));
      }
    } catch (e) {
      _error = errorText(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return _AuthScaffold(
      title: 'Connexion',
      showBack: false,
      children: [
        const SizedBox(height: 24),
        Center(child: ClipRRect(borderRadius: BorderRadius.circular(24), child: Image.asset('assets/logo.png', width: 96))),
        const SizedBox(height: 16),
        Text('SafeTrack',
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.bold, color: cs.primary)),
        const SizedBox(height: 8),
        Text(
          "Vos données restent sur ce téléphone, chiffrées. Aucune connexion à un serveur n'est nécessaire.",
          textAlign: TextAlign.center,
          style: TextStyle(color: cs.onSurfaceVariant),
        ),
        const SizedBox(height: 32),
        TextField(
          controller: _email,
          keyboardType: TextInputType.emailAddress,
          autocorrect: false,
          decoration: const InputDecoration(labelText: 'Adresse e-mail', prefixIcon: Icon(Icons.email_outlined)),
        ),
        const SizedBox(height: 16),
        PasswordField(controller: _password, onSubmitted: (_) => _login()),
        Align(
          alignment: Alignment.centerRight,
          child: TextButton(
            onPressed: () => Navigator.of(context).push(MaterialPageRoute(builder: (_) => const ForgotPasswordScreen())),
            child: const Text('Mot de passe oublié ?'),
          ),
        ),
        if (_error != null) ...[
          Text(_error!, style: TextStyle(color: cs.error)),
          const SizedBox(height: 12),
        ],
        _BusyButton(label: 'Se connecter', busy: _busy, onPressed: _login),
        const SizedBox(height: 16),
        Row(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            const Text('Pas encore de compte ?'),
            TextButton(
              onPressed: () => Navigator.of(context).push(MaterialPageRoute(builder: (_) => const RegisterScreen())),
              child: const Text('Créer un compte'),
            ),
          ],
        ),
      ],
    );
  }
}

// ====================================================================== Inscription

class RegisterScreen extends StatefulWidget {
  const RegisterScreen({super.key});

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  final _nom = TextEditingController();
  final _email = TextEditingController();
  final _tel = TextEditingController();
  final _pwd = TextEditingController();
  final _pwd2 = TextEditingController();
  bool _busy = false;
  String? _error;

  Future<void> _register() async {
    FocusScope.of(context).unfocus();
    if (_pwd.text != _pwd2.text) {
      setState(() => _error = 'Les mots de passe ne correspondent pas');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    final services = context.read<AppServices>();
    try {
      // Le compte est créé sans ouvrir la session tout de suite : le code de récupération est d'abord montré.
      final code = await services.auth.register(_nom.text, _email.text, _tel.text, _pwd.text);
      final userId = services.settings.userId;
      services.settings.clearSession();
      if (!mounted) return;
      await showRecoveryCode(context, code);
      if (userId != null) services.settings.openSession(userId);
      if (mounted) Navigator.of(context).popUntil((r) => r.isFirst);
    } catch (e) {
      if (mounted) setState(() => _error = errorText(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => _AuthScaffold(
        title: 'Inscription',
        children: [
          TextField(controller: _nom, textCapitalization: TextCapitalization.words, decoration: const InputDecoration(labelText: 'Nom complet')),
          const SizedBox(height: 16),
          TextField(
              controller: _email,
              keyboardType: TextInputType.emailAddress,
              autocorrect: false,
              decoration: const InputDecoration(labelText: 'Adresse e-mail')),
          const SizedBox(height: 16),
          TextField(
              controller: _tel,
              keyboardType: TextInputType.phone,
              decoration: const InputDecoration(labelText: 'Numéro de téléphone', hintText: '+228 90 00 00 00')),
          const SizedBox(height: 16),
          PasswordField(controller: _pwd),
          const SizedBox(height: 4),
          Text('8 caractères minimum', style: Theme.of(context).textTheme.bodySmall),
          const SizedBox(height: 12),
          PasswordField(controller: _pwd2, label: 'Confirmer le mot de passe', onSubmitted: (_) => _register()),
          const SizedBox(height: 16),
          if (_error != null) ...[
            Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            const SizedBox(height: 12),
          ],
          _BusyButton(label: 'Créer un compte', busy: _busy, onPressed: _register),
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Déjà un compte ? Se connecter')),
        ],
      );
}

// ====================================================================== Double authentification

class OtpScreen extends StatefulWidget {
  const OtpScreen({super.key, required this.email});
  final String email;

  @override
  State<OtpScreen> createState() => _OtpScreenState();
}

class _OtpScreenState extends State<OtpScreen> {
  final _code = TextEditingController();
  bool _busy = false;
  String? _error;

  Future<void> _verify() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await context.read<AppServices>().auth.verifyTwoFactor(widget.email, _code.text);
      if (mounted) Navigator.of(context).popUntil((r) => r.isFirst);
    } catch (e) {
      if (mounted) setState(() => _error = errorText(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => _AuthScaffold(
        title: 'Vérification',
        children: [
          const Icon(Icons.verified_user_outlined, size: 56),
          const SizedBox(height: 16),
          const Text("Saisissez le code à 6 chiffres affiché par votre application d'authentification.", textAlign: TextAlign.center),
          const SizedBox(height: 24),
          TextField(
            controller: _code,
            autofocus: true,
            keyboardType: TextInputType.number,
            maxLength: 6,
            textAlign: TextAlign.center,
            style: const TextStyle(fontSize: 28, letterSpacing: 8),
            decoration: const InputDecoration(counterText: ''),
            onSubmitted: (_) => _verify(),
          ),
          const SizedBox(height: 16),
          if (_error != null) ...[
            Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            const SizedBox(height: 12),
          ],
          _BusyButton(label: 'Vérifier', busy: _busy, onPressed: _verify),
        ],
      );
}

// ====================================================================== Mot de passe oublié

class ForgotPasswordScreen extends StatefulWidget {
  const ForgotPasswordScreen({super.key});

  @override
  State<ForgotPasswordScreen> createState() => _ForgotPasswordScreenState();
}

class _ForgotPasswordScreenState extends State<ForgotPasswordScreen> {
  final _email = TextEditingController();
  final _code = TextEditingController();
  final _pwd = TextEditingController();
  bool _busy = false;
  String? _error;

  Future<void> _reset() async {
    FocusScope.of(context).unfocus();
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final newCode = await context.read<AppServices>().auth.resetPassword(_email.text, _code.text, _pwd.text);
      if (!mounted) return;
      await showRecoveryCode(context, newCode);
      if (mounted) {
        showSnack(context, 'Mot de passe modifié. Connectez-vous.');
        Navigator.pop(context);
      }
    } catch (e) {
      if (mounted) setState(() => _error = errorText(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => _AuthScaffold(
        title: 'Mot de passe oublié',
        children: [
          const Text(
              "Saisissez le code de récupération remis à la création du compte. Un nouveau code vous sera donné : l'ancien ne fonctionnera plus."),
          const SizedBox(height: 24),
          TextField(
              controller: _email,
              keyboardType: TextInputType.emailAddress,
              autocorrect: false,
              decoration: const InputDecoration(labelText: 'Adresse e-mail')),
          const SizedBox(height: 16),
          TextField(
              controller: _code,
              textCapitalization: TextCapitalization.characters,
              autocorrect: false,
              decoration: const InputDecoration(labelText: 'Code de récupération', hintText: 'XXXX-XXXX-XXXX')),
          const SizedBox(height: 16),
          PasswordField(controller: _pwd, label: 'Nouveau mot de passe', onSubmitted: (_) => _reset()),
          const SizedBox(height: 16),
          if (_error != null) ...[
            Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            const SizedBox(height: 12),
          ],
          _BusyButton(label: 'Réinitialiser', busy: _busy, onPressed: _reset),
        ],
      );
}
