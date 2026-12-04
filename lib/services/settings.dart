import 'package:shared_preferences/shared_preferences.dart';

import '../shops.dart';

/// Benutzer-Einstellungen (ausgewählte Shops, Prüfintervall, Benachrichtigungen).
class AppSettings {
  AppSettings._(this._prefs);
  final SharedPreferences _prefs;

  static Future<AppSettings> load() async =>
      AppSettings._(await SharedPreferences.getInstance());

  static const _kShops = 'enabled_shops';
  static const _kInterval = 'check_interval_hours';
  static const _kNotify = 'notifications';
  static const _kDropPercent = 'notify_drop_percent';

  Set<String> get enabledShops =>
      (_prefs.getStringList(_kShops) ?? allShops.map((s) => s.id).toList())
          .toSet();

  Future<void> setShopEnabled(String id, bool enabled) async {
    final s = enabledShops;
    enabled ? s.add(id) : s.remove(id);
    await _prefs.setStringList(_kShops, s.toList());
  }

  /// Wie oft im Hintergrund geprüft wird (Stunden).
  int get intervalHours => _prefs.getInt(_kInterval) ?? 6;
  Future<void> setIntervalHours(int h) => _prefs.setInt(_kInterval, h);

  bool get notifications => _prefs.getBool(_kNotify) ?? true;
  Future<void> setNotifications(bool v) => _prefs.setBool(_kNotify, v);

  /// Benachrichtigen ab einer Preissenkung von X Prozent.
  int get notifyDropPercent => _prefs.getInt(_kDropPercent) ?? 3;
  Future<void> setNotifyDropPercent(int v) => _prefs.setInt(_kDropPercent, v);

  static const _kThemeStyle = 'theme_style';
  static const _kThemeMode = 'theme_mode';

  String? get themeStyle => _prefs.getString(_kThemeStyle);
  Future<void> setThemeStyle(String v) => _prefs.setString(_kThemeStyle, v);

  String? get themeMode => _prefs.getString(_kThemeMode);
  Future<void> setThemeMode(String v) => _prefs.setString(_kThemeMode, v);
}
