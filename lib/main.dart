import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

import 'screens/basket_screen.dart';
import 'screens/deals_screen.dart';
import 'screens/settings_screen.dart';
import 'services/background.dart';
import 'services/monitor.dart';
import 'services/notifications.dart';
import 'theme.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await initializeDateFormatting('de_CH');
  if (Platform.isLinux || Platform.isWindows) {
    // Desktop (Entwicklung/Tests): SQLite über FFI
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  }
  try {
    await Notifier.instance.init();
  } catch (_) {}
  if (Platform.isAndroid || Platform.isIOS) {
    try {
      await BackgroundScheduler.init();
    } catch (e) {
      debugPrint('Hintergrundprüfung nicht verfügbar: $e');
    }
  }
  await ThemeController.instance.load();
  runApp(const PocketActionsApp());
}

class PocketActionsApp extends StatelessWidget {
  const PocketActionsApp({super.key});

  @override
  Widget build(BuildContext context) {
    final tc = ThemeController.instance;
    return ListenableBuilder(
      listenable: tc,
      builder: (context, _) => MaterialApp(
        title: 'PocketActions',
        debugShowCheckedModeBanner: false,
        theme: buildTheme(tc.style, Brightness.light),
        darkTheme: buildTheme(tc.style, Brightness.dark),
        themeMode: tc.mode,
        home: const HomeShell(),
      ),
    );
  }
}

class HomeShell extends StatefulWidget {
  const HomeShell({super.key});

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  static const _share = MethodChannel('pocketactions/share');
  final _basketKey = GlobalKey<BasketScreenState>();
  int _tab = 0;

  @override
  void initState() {
    super.initState();
    _share.setMethodCallHandler((call) async {
      if (call.method == 'onShare' && call.arguments is String) {
        await _handleShared(call.arguments as String);
      }
    });
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      await Notifier.instance.requestPermission();
      try {
        final text = await _share.invokeMethod<String>('getInitialShare');
        if (text != null) await _handleShared(text);
      } on MissingPluginException {
        // iOS: Share-Extension folgt später
      }
    });
  }

  Future<void> _handleShared(String text) async {
    if (!mounted) return;
    setState(() => _tab = 0);
    final messenger = ScaffoldMessenger.of(context);
    messenger.showSnackBar(const SnackBar(content: Text('Artikel wird hinzugefügt …')));
    try {
      final monitor = PriceMonitor();
      final id = await monitor.addFromUrl(text);
      _basketKey.currentState?.reload();
      messenger.showSnackBar(const SnackBar(content: Text('Hinzugefügt – suche in anderen Shops …')));
      final product = await monitor.db.product(id);
      if (product != null) await monitor.discoverOffers(product);
      _basketKey.currentState?.reload();
    } catch (e) {
      messenger.showSnackBar(SnackBar(content: Text('Fehler: $e')));
    }
  }

  @override
  Widget build(BuildContext context) {
    final pages = [
      BasketScreen(key: _basketKey),
      const DealsScreen(),
      SettingsScreen(onDataChanged: () => _basketKey.currentState?.reload()),
    ];
    return Scaffold(
      body: IndexedStack(index: _tab, children: pages),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _tab,
        onDestinationSelected: (i) {
          setState(() => _tab = i);
          if (i == 0) _basketKey.currentState?.reload();
        },
        destinations: const [
          NavigationDestination(
              icon: Icon(Icons.shopping_basket_outlined),
              selectedIcon: Icon(Icons.shopping_basket),
              label: 'Warenkorb'),
          NavigationDestination(
              icon: Icon(Icons.local_offer_outlined),
              selectedIcon: Icon(Icons.local_offer),
              label: 'Aktionen'),
          NavigationDestination(
              icon: Icon(Icons.tune_outlined),
              selectedIcon: Icon(Icons.tune),
              label: 'Einstellungen'),
        ],
      ),
    );
  }
}
