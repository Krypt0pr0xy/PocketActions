import 'package:flutter/material.dart';

import 'services/settings.dart';

/// Darstellungs-Stile – gleiche Stile wie in PocketNews.
enum AppStyle {
  kontrast('Kontrast'),
  feuilleton('Feuilleton'),
  magazin('Magazin'),
  terminal('Terminal');

  const AppStyle(this.label);
  final String label;
}

enum TagLook { soft, solid, text, bracket }

/// Hell / Dunkel / System.
const themeModeLabels = {
  ThemeMode.system: 'System',
  ThemeMode.light: 'Hell',
  ThemeMode.dark: 'Dunkel',
};

class StyleSpec extends ThemeExtension<StyleSpec> {
  const StyleSpec({
    required this.radius,
    this.font,
    this.headlineFont,
    this.titleWeight = FontWeight.w600,
    this.border = false,
    this.filledHeader = false,
    this.tags = TagLook.soft,
  });

  final double radius;
  final String? font;
  final String? headlineFont;
  final FontWeight titleWeight;
  final bool border;
  final bool filledHeader;
  final TagLook tags;

  @override
  StyleSpec copyWith() => this;

  @override
  StyleSpec lerp(StyleSpec? other, double t) => t < 0.5 ? this : (other ?? this);

  static StyleSpec of(BuildContext context) =>
      Theme.of(context).extension<StyleSpec>() ?? _kontrastSpec;
}

class _Palette {
  const _Palette({
    required this.primary,
    required this.onPrimary,
    required this.secondary,
    required this.background,
    required this.surfaceVariant,
    required this.surfaceContainer,
    required this.surfaceContainerHigh,
    required this.onBackground,
    required this.onSurfaceVariant,
    required this.outline,
    required this.outlineVariant,
  });
  final Color primary, onPrimary, secondary, background, surfaceVariant;
  final Color surfaceContainer, surfaceContainerHigh, onBackground;
  final Color onSurfaceVariant, outline, outlineVariant;
}

// --- Terminal: Phosphor-Grün auf Schwarz, Monospace, [tags] -----------------
const _terminalDark = _Palette(
  primary: Color(0xFF39FF88), onPrimary: Color(0xFF00210E), secondary: Color(0xFFFFC23D),
  background: Color(0xFF050806), surfaceVariant: Color(0xFF0E1611),
  surfaceContainer: Color(0xFF08100B), surfaceContainerHigh: Color(0xFF0F1A13),
  onBackground: Color(0xFFC8F5D6), onSurfaceVariant: Color(0xFF6FA583),
  outline: Color(0xFF1F5A35), outlineVariant: Color(0xFF15361F),
);
const _terminalLight = _Palette(
  primary: Color(0xFF0B7A3B), onPrimary: Colors.white, secondary: Color(0xFF9A6A00),
  background: Color(0xFFEFF3EC), surfaceVariant: Color(0xFFE0E8DC),
  surfaceContainer: Color(0xFFF7FAF5), surfaceContainerHigh: Color(0xFFE3EBDF),
  onBackground: Color(0xFF0D2416), onSurfaceVariant: Color(0xFF4A6655),
  outline: Color(0xFF8DB09A), outlineVariant: Color(0xFFC4D6C9),
);
const _terminalSpec = StyleSpec(
    radius: 0, font: 'monospace', titleWeight: FontWeight.w500, border: true, tags: TagLook.bracket);

// --- Feuilleton: Serifen-Titel, Haarlinien, keine Karten-Schatten -----------
const _feuilletonLight = _Palette(
  primary: Color(0xFF8C1C13), onPrimary: Colors.white, secondary: Color(0xFF8C1C13),
  background: Color(0xFFFCFBF8), surfaceVariant: Color(0xFFF0EEE8),
  surfaceContainer: Color(0xFFFCFBF8), surfaceContainerHigh: Color(0xFFF1EFEA),
  onBackground: Color(0xFF141414), onSurfaceVariant: Color(0xFF6B6B6B),
  outline: Color(0xFFBDBAB2), outlineVariant: Color(0xFFE2DFD8),
);
const _feuilletonDark = _Palette(
  primary: Color(0xFFE8A598), onPrimary: Color(0xFF2A0804), secondary: Color(0xFFE8A598),
  background: Color(0xFF121212), surfaceVariant: Color(0xFF1E1E1E),
  surfaceContainer: Color(0xFF121212), surfaceContainerHigh: Color(0xFF1F1F1F),
  onBackground: Color(0xFFECE9E2), onSurfaceVariant: Color(0xFF9C9890),
  outline: Color(0xFF4A4843), outlineVariant: Color(0xFF2C2B28),
);
const _feuilletonSpec = StyleSpec(
    radius: 0, headlineFont: 'serif', titleWeight: FontWeight.w700, border: true, tags: TagLook.text);

// --- Kontrast: kräftiger blauer Header, fette Titel, volle Tags -------------
const _kontrastLight = _Palette(
  primary: Color(0xFF1739C9), onPrimary: Colors.white, secondary: Color(0xFFFF5A1F),
  background: Color(0xFFE9ECF2), surfaceVariant: Color(0xFFDDE1EA),
  surfaceContainer: Color(0xFFFFFFFF), surfaceContainerHigh: Color(0xFFE1E5EE),
  onBackground: Color(0xFF0B0F1A), onSurfaceVariant: Color(0xFF4E5566),
  outline: Color(0xFFA9B0BF), outlineVariant: Color(0xFFD3D8E2),
);
const _kontrastDark = _Palette(
  primary: Color(0xFF3D5CFF), onPrimary: Colors.white, secondary: Color(0xFFFF7A45),
  background: Color(0xFF0B0D14), surfaceVariant: Color(0xFF191D2A),
  surfaceContainer: Color(0xFF151927), surfaceContainerHigh: Color(0xFF1C2131),
  onBackground: Color(0xFFF1F3F9), onSurfaceVariant: Color(0xFFA0A7BA),
  outline: Color(0xFF353C52), outlineVariant: Color(0xFF242A3B),
);
const _kontrastSpec = StyleSpec(
    radius: 4, titleWeight: FontWeight.w800, filledHeader: true, tags: TagLook.solid);

// --- Magazin: grosse runde Karten, warmes Koralle ---------------------------
const _magazinLight = _Palette(
  primary: Color(0xFFD9481F), onPrimary: Colors.white, secondary: Color(0xFF2A7F8F),
  background: Color(0xFFFBF6EF), surfaceVariant: Color(0xFFF1E9DE),
  surfaceContainer: Color(0xFFFFFFFF), surfaceContainerHigh: Color(0xFFF3ECE2),
  onBackground: Color(0xFF2B211B), onSurfaceVariant: Color(0xFF7A6B60),
  outline: Color(0xFFCDBFAF), outlineVariant: Color(0xFFE8DED1),
);
const _magazinDark = _Palette(
  primary: Color(0xFFFF8A65), onPrimary: Color(0xFF3A0D00), secondary: Color(0xFF6CC5D4),
  background: Color(0xFF1A1512), surfaceVariant: Color(0xFF2A221D),
  surfaceContainer: Color(0xFF241D19), surfaceContainerHigh: Color(0xFF2E2621),
  onBackground: Color(0xFFF4EBE3), onSurfaceVariant: Color(0xFFB8A89B),
  outline: Color(0xFF52463E), outlineVariant: Color(0xFF3A312B),
);
const _magazinSpec = StyleSpec(radius: 22, titleWeight: FontWeight.w700, tags: TagLook.soft);

(_Palette, StyleSpec) _resolve(AppStyle s, bool dark) => switch (s) {
      AppStyle.terminal => (dark ? _terminalDark : _terminalLight, _terminalSpec),
      AppStyle.feuilleton => (dark ? _feuilletonDark : _feuilletonLight, _feuilletonSpec),
      AppStyle.kontrast => (dark ? _kontrastDark : _kontrastLight, _kontrastSpec),
      AppStyle.magazin => (dark ? _magazinDark : _magazinLight, _magazinSpec),
    };

ThemeData buildTheme(AppStyle style, Brightness brightness) {
  final dark = brightness == Brightness.dark;
  final (p, spec) = _resolve(style, dark);
  final tint = Color.lerp(p.background, p.primary, 0.16)!;
  final scheme = ColorScheme.fromSeed(seedColor: p.primary, brightness: brightness).copyWith(
    primary: p.primary,
    onPrimary: p.onPrimary,
    secondary: p.secondary,
    tertiary: p.secondary,
    surface: p.background,
    onSurface: p.onBackground,
    onSurfaceVariant: p.onSurfaceVariant,
    surfaceContainerLowest: p.background,
    surfaceContainerLow: p.surfaceContainer,
    surfaceContainer: p.surfaceContainer,
    surfaceContainerHigh: p.surfaceContainerHigh,
    surfaceContainerHighest: p.surfaceVariant,
    outline: p.outline,
    outlineVariant: p.outlineVariant,
    primaryContainer: tint,
    onPrimaryContainer: p.onBackground,
    secondaryContainer: tint,
    onSecondaryContainer: p.onBackground,
    surfaceTint: p.primary,
  );

  final base = ThemeData(useMaterial3: true, colorScheme: scheme, fontFamily: spec.font);
  TextStyle? h(TextStyle? t) => t?.copyWith(fontFamily: spec.headlineFont ?? spec.font);
  final tt = base.textTheme;
  final textTheme = tt.copyWith(
    headlineLarge: h(tt.headlineLarge),
    headlineMedium: h(tt.headlineMedium),
    headlineSmall: h(tt.headlineSmall),
    titleLarge: h(tt.titleLarge)?.copyWith(fontWeight: spec.titleWeight),
    titleMedium: h(tt.titleMedium)?.copyWith(fontWeight: spec.titleWeight),
  );

  final r = spec.radius;
  final borderSide = spec.border
      ? BorderSide(color: p.outline.withValues(alpha: 0.7))
      : BorderSide.none;
  final shape = RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(r), side: borderSide);

  return base.copyWith(
    textTheme: textTheme,
    scaffoldBackgroundColor: p.background,
    extensions: [spec],
    appBarTheme: AppBarTheme(
      backgroundColor: spec.filledHeader ? p.primary : p.background,
      foregroundColor: spec.filledHeader ? p.onPrimary : p.onBackground,
      surfaceTintColor: Colors.transparent,
      titleTextStyle: TextStyle(
          fontSize: 22,
          fontWeight: spec.titleWeight,
          fontFamily: spec.headlineFont ?? spec.font,
          color: spec.filledHeader ? p.onPrimary : p.onBackground),
    ),
    cardTheme: CardThemeData(
      color: p.surfaceContainer,
      elevation: spec.border || style == AppStyle.feuilleton ? 0 : 1,
      shape: shape,
    ),
    chipTheme: base.chipTheme.copyWith(
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(r == 0 ? 0 : 8)),
    ),
    dialogTheme: DialogThemeData(
      shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(r == 0 ? 0 : r + 6), side: borderSide),
    ),
    navigationBarTheme: NavigationBarThemeData(
      backgroundColor: p.surfaceContainer,
      indicatorColor: tint,
      indicatorShape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(r == 0 ? 0 : 16)),
    ),
    floatingActionButtonTheme: FloatingActionButtonThemeData(
      backgroundColor: p.primary,
      foregroundColor: p.onPrimary,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(r == 0 ? 0 : r + 8)),
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(r == 0 ? 0 : 20))),
    ),
    segmentedButtonTheme: SegmentedButtonThemeData(
      style: SegmentedButton.styleFrom(
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(r == 0 ? 0 : 20))),
    ),
    inputDecorationTheme: InputDecorationTheme(
      border: OutlineInputBorder(borderRadius: BorderRadius.circular(r == 0 ? 0 : 8)),
    ),
    dividerTheme: DividerThemeData(color: p.outlineVariant),
  );
}

/// Aktuelle Darstellung (Stil + Hell/Dunkel), app-weit beobachtbar.
class ThemeController extends ChangeNotifier {
  ThemeController._();
  static final instance = ThemeController._();

  AppStyle style = AppStyle.kontrast;
  ThemeMode mode = ThemeMode.system;

  Future<void> load() async {
    final s = await AppSettings.load();
    style = AppStyle.values.firstWhere((e) => e.name == s.themeStyle,
        orElse: () => AppStyle.kontrast);
    mode = ThemeMode.values.firstWhere((e) => e.name == s.themeMode,
        orElse: () => ThemeMode.system);
  }

  Future<void> setStyle(AppStyle v) async {
    style = v;
    notifyListeners();
    await (await AppSettings.load()).setThemeStyle(v.name);
  }

  Future<void> setMode(ThemeMode v) async {
    mode = v;
    notifyListeners();
    await (await AppSettings.load()).setThemeMode(v.name);
  }
}
