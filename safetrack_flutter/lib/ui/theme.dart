import 'package:material_ui/material_ui.dart';

/// Couleur de marque (utilisée quand Material You n'est pas disponible).
const safeTrackRed = Color(0xFFB71C1C);

ThemeData buildTheme(ColorScheme? dynamicScheme, Brightness brightness) {
  final scheme = dynamicScheme ?? ColorScheme.fromSeed(seedColor: safeTrackRed, brightness: brightness);
  return ThemeData(
    useMaterial3: true,
    colorScheme: scheme,
    inputDecorationTheme: const InputDecorationTheme(border: OutlineInputBorder()),
    cardTheme: const CardThemeData(clipBehavior: Clip.antiAlias),
    snackBarTheme: const SnackBarThemeData(behavior: SnackBarBehavior.floating),
  );
}
