import 'dart:ui';

import 'package:flutter/widgets.dart';
import 'package:workmanager/workmanager.dart';

import 'monitor.dart';
import 'settings.dart';

const kRefreshTask = 'pocketactions.refresh';

/// Einstiegspunkt für den Hintergrund-Isolate (Android WorkManager / iOS BGTask).
@pragma('vm:entry-point')
void callbackDispatcher() {
  Workmanager().executeTask((task, inputData) async {
    WidgetsFlutterBinding.ensureInitialized();
    DartPluginRegistrant.ensureInitialized();
    try {
      await PriceMonitor().refreshAll();
      return true;
    } catch (_) {
      return false; // WorkManager versucht es später erneut
    }
  });
}

class BackgroundScheduler {
  static Future<void> init() async {
    await Workmanager().initialize(callbackDispatcher);
    await schedule();
  }

  /// (Neu) planen – z. B. nach Änderung des Intervalls.
  static Future<void> schedule() async {
    final settings = await AppSettings.load();
    await Workmanager().registerPeriodicTask(
      kRefreshTask,
      kRefreshTask,
      frequency: Duration(hours: settings.intervalHours),
      initialDelay: const Duration(minutes: 15),
      constraints: Constraints(networkType: NetworkType.connected),
      existingWorkPolicy: ExistingPeriodicWorkPolicy.update,
    );
  }
}
