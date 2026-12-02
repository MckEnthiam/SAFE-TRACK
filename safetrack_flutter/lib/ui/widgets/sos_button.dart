import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';

const _red = Color(0xFFC62828);
const _redDark = Color(0xFF8E0000);
const _redLight = Color(0xFFFF5F52);

/// Bouton SOS en relief : socle biseauté, calotte bombée avec reflet, ombre portée,
/// halo pulsant et enfoncement réel au toucher. Il reste rouge quel que soit le thème Material You.
class SosButton extends StatefulWidget {
  const SosButton({super.key, required this.onPressed, this.enabled = true, this.size = 248});

  final VoidCallback onPressed;
  final bool enabled;
  final double size;

  @override
  State<SosButton> createState() => _SosButtonState();
}

class _SosButtonState extends State<SosButton> with TickerProviderStateMixin {
  late final AnimationController _pulse =
      AnimationController(vsync: this, duration: const Duration(milliseconds: 1600))..repeat();
  late final AnimationController _press =
      AnimationController(vsync: this, duration: const Duration(milliseconds: 90), reverseDuration: const Duration(milliseconds: 260));

  @override
  void dispose() {
    _pulse.dispose();
    _press.dispose();
    super.dispose();
  }

  void _down() {
    if (widget.enabled) _press.forward();
  }

  void _up() => _press.reverse();

  @override
  Widget build(BuildContext context) {
    final travel = widget.size * 0.036;
    return Semantics(
      button: true,
      label: "Bouton SOS d'urgence",
      enabled: widget.enabled,
      child: Opacity(
        opacity: widget.enabled ? 1 : 0.55,
        child: GestureDetector(
          behavior: HitTestBehavior.opaque,
          onTapDown: (_) => _down(),
          onTapUp: (_) => _up(),
          onTapCancel: _up,
          onTap: widget.enabled
              ? () {
                  HapticFeedback.heavyImpact();
                  widget.onPressed();
                }
              : null,
          child: SizedBox.square(
            dimension: widget.size,
            child: AnimatedBuilder(
              animation: Listenable.merge([_pulse, _press]),
              builder: (context, _) {
                final depth = Curves.easeOut.transform(_press.value);
                final lift = travel * (1 - depth);
                return Stack(
                  alignment: Alignment.center,
                  children: [
                    CustomPaint(
                      size: Size.square(widget.size),
                      painter: _SosPainter(
                        pulse: widget.enabled ? _pulse.value : null,
                        depth: depth,
                        travel: travel,
                      ),
                    ),
                    Transform.translate(
                      offset: Offset(0, -lift + travel / 2),
                      child: Text(
                        'SOS',
                        style: TextStyle(
                          color: Colors.white,
                          fontSize: widget.size * 0.218,
                          fontWeight: FontWeight.w900,
                          letterSpacing: 1,
                          shadows: const [Shadow(color: Color(0x73000000), offset: Offset(0, 4), blurRadius: 8)],
                        ),
                      ),
                    ),
                  ],
                );
              },
            ),
          ),
        ),
      ),
    );
  }
}

class _SosPainter extends CustomPainter {
  _SosPainter({required this.pulse, required this.depth, required this.travel});

  final double? pulse;
  final double depth;
  final double travel;

  @override
  void paint(Canvas canvas, Size size) {
    final center = size.center(Offset.zero);
    final outer = size.shortestSide / 2;
    final bezel = outer * 0.86;
    final cap = outer * 0.74;
    final lift = travel * (1 - depth);
    final capCenter = Offset(center.dx, center.dy - lift + travel / 2);

    // 1. Halo pulsant
    final p = pulse;
    if (p != null) {
      canvas.drawCircle(center, bezel + (outer - bezel) * p, Paint()..color = _red.withValues(alpha: 0.22 * (1 - p)));
    }

    // 2. Ombre portée au sol
    final shadowCenter = Offset(center.dx, center.dy + outer * 0.10);
    canvas.drawCircle(
      shadowCenter,
      bezel * 1.12,
      Paint()
        ..shader = RadialGradient(colors: [Colors.black.withValues(alpha: 0.38), Colors.transparent])
            .createShader(Rect.fromCircle(center: shadowCenter, radius: bezel * 1.12)),
    );

    // 3. Socle biseauté (anneau métallique éclairé par le haut) puis creux du socle
    final bezelRect = Rect.fromCircle(center: center, radius: bezel);
    canvas.drawCircle(
      center,
      bezel,
      Paint()
        ..shader = const LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [Color(0xFFF2F2F2), Color(0xFFBDBDBD), Color(0xFF6E6E6E)],
        ).createShader(bezelRect),
    );
    canvas.drawCircle(
      center,
      bezel * 0.93,
      Paint()
        ..shader = const LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [Color(0xFF3A0A0A), Color(0xFF5C1010), Color(0xFF7A1A1A)],
        ).createShader(bezelRect),
    );

    // 4. Flanc de la calotte (épaisseur visible sous la face avant)
    final sideCenter = Offset(capCenter.dx, capCenter.dy + lift);
    canvas.drawCircle(
      sideCenter,
      cap,
      Paint()
        ..shader = const LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [_redDark, Color(0xFF5A0000)],
        ).createShader(Rect.fromLTRB(capCenter.dx - cap, capCenter.dy - cap, capCenter.dx + cap, capCenter.dy + cap + lift)),
    );

    // 5. Face avant bombée : dégradé radial décentré vers la lumière (haut-gauche)
    final light = Offset(capCenter.dx - cap * 0.28, capCenter.dy - cap * 0.38);
    canvas.drawCircle(
      capCenter,
      cap,
      Paint()
        ..shader = const RadialGradient(colors: [_redLight, _red, _redDark])
            .createShader(Rect.fromCircle(center: light, radius: cap * 1.45)),
    );

    // 6. Liseré lumineux sur l'arête supérieure
    canvas.drawCircle(
      capCenter,
      cap - 2,
      Paint()
        ..style = PaintingStyle.stroke
        ..strokeWidth = 3
        ..shader = LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [Colors.white.withValues(alpha: 0.55), Colors.transparent],
        ).createShader(Rect.fromLTRB(capCenter.dx - cap, capCenter.dy - cap, capCenter.dx + cap, capCenter.dy + cap * 0.2)),
    );

    // 7. Reflet brillant ovale, atténué à l'enfoncement
    final glossW = cap * 1.25, glossH = cap * 0.72;
    final glossRect = Rect.fromLTWH(capCenter.dx - glossW / 2, capCenter.dy - cap * 0.92, glossW, glossH);
    canvas.drawOval(
      glossRect,
      Paint()
        ..shader = LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [Colors.white.withValues(alpha: 0.42 * (1 - 0.5 * depth)), Colors.white.withValues(alpha: 0.04)],
        ).createShader(glossRect),
    );

    // 8. Ombre interne en bas de la face (accentue le bombé)
    canvas.drawCircle(
      capCenter,
      cap,
      Paint()
        ..shader = LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: [Colors.transparent, Colors.black.withValues(alpha: 0.28)],
        ).createShader(Rect.fromLTRB(capCenter.dx - cap, capCenter.dy + cap * 0.25, capCenter.dx + cap, capCenter.dy + cap)),
    );
  }

  @override
  bool shouldRepaint(_SosPainter old) => old.pulse != pulse || old.depth != depth;
}
