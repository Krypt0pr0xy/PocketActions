import 'package:flutter/material.dart';

import '../theme.dart';

import '../services/background.dart';
import '../services/database.dart';
import '../services/demo_data.dart';
import '../services/settings.dart';
import '../shops.dart';
import 'widgets.dart';

class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key, required this.onDataChanged});
  final VoidCallback onDataChanged;

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  AppSettings? _s;

  @override
  void initState() {
    super.initState();
    AppSettings.load().then((s) => setState(() => _s = s));
  }

  Future<void> _confirm(String title, String text, Future<void> Function() action) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title),
        content: Text(text),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Abbrechen')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('OK')),
        ],
      ),
    );
    if (ok == true && mounted) {
      showDialog<void>(
        context: context,
        barrierDismissible: false,
        builder: (_) => const PopScope(
          canPop: false,
          child: Center(child: CircularProgressIndicator()),
        ),
      );
      try {
        await action();
      } finally {
        if (mounted) Navigator.of(context).pop();
      }
      widget.onDataChanged();
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(const SnackBar(content: Text('Erledigt')));
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = _s;
    if (s == null) return const Scaffold(body: Center(child: CircularProgressIndicator()));
    final t = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(title: const Text('Einstellungen')),
      body: ListView(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 4),
            child: Text('Darstellung', style: t.titleSmall),
          ),
          ListenableBuilder(
            listenable: ThemeController.instance,
            builder: (context, _) {
              final tc = ThemeController.instance;
              return Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Wrap(spacing: 8, runSpacing: 4, children: [
                    for (final st in AppStyle.values)
                      ChoiceChip(
                        label: Text(st.label),
                        selected: tc.style == st,
                        onSelected: (_) => tc.setStyle(st),
                      ),
                  ]),
                  const SizedBox(height: 4),
                  Wrap(spacing: 8, runSpacing: 4, children: [
                    for (final m in themeModeLabels.entries)
                      ChoiceChip(
                        label: Text(m.value),
                        selected: tc.mode == m.key,
                        onSelected: (_) => tc.setMode(m.key),
                      ),
                  ]),
                ]),
              );
            },
          ),
          const Divider(height: 32),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 0),
            child: Text('Distributoren', style: t.titleSmall),
          ),
          const Padding(
            padding: EdgeInsets.fromLTRB(16, 4, 16, 4),
            child: Text('Nur ausgewählte Shops werden durchsucht, verglichen und überwacht.'),
          ),
          for (final shop in allShops)
            SwitchListTile(
              secondary: ShopBadge(shop.id),
              title: Text(shop.hosts.first),
              value: s.enabledShops.contains(shop.id),
              onChanged: (v) async {
                await s.setShopEnabled(shop.id, v);
                setState(() {});
              },
            ),
          const Divider(),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
            child: Text('Überwachung', style: t.titleSmall),
          ),
          ListTile(
            title: const Text('Preise automatisch prüfen'),
            subtitle: const Text('Im Hintergrund, auch wenn die App geschlossen ist'),
            trailing: DropdownButton<int>(
              value: s.intervalHours,
              items: const [
                DropdownMenuItem(value: 1, child: Text('stündlich')),
                DropdownMenuItem(value: 3, child: Text('alle 3 h')),
                DropdownMenuItem(value: 6, child: Text('alle 6 h')),
                DropdownMenuItem(value: 12, child: Text('alle 12 h')),
                DropdownMenuItem(value: 24, child: Text('täglich')),
              ],
              onChanged: (v) async {
                if (v == null) return;
                await s.setIntervalHours(v);
                try {
                  await BackgroundScheduler.schedule();
                } catch (_) {}
                setState(() {});
              },
            ),
          ),
          SwitchListTile(
            title: const Text('Benachrichtigungen'),
            subtitle: const Text('Bei Preissenkungen und erreichtem Wunschpreis'),
            value: s.notifications,
            onChanged: (v) async {
              await s.setNotifications(v);
              setState(() {});
            },
          ),
          ListTile(
            title: const Text('Melden ab Preissenkung von'),
            trailing: DropdownButton<int>(
              value: s.notifyDropPercent,
              items: const [
                DropdownMenuItem(value: 1, child: Text('1 %')),
                DropdownMenuItem(value: 3, child: Text('3 %')),
                DropdownMenuItem(value: 5, child: Text('5 %')),
                DropdownMenuItem(value: 10, child: Text('10 %')),
              ],
              onChanged: (v) async {
                if (v == null) return;
                await s.setNotifyDropPercent(v);
                setState(() {});
              },
            ),
          ),
          const Divider(),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
            child: Text('Daten', style: t.titleSmall),
          ),
          ListTile(
            leading: const Icon(Icons.science_outlined),
            title: const Text('Demo-Daten laden'),
            subtitle: const Text('Beispielartikel mit 6 Monaten Preisverlauf'),
            onTap: () => _confirm('Demo-Daten laden?',
                'Es werden Beispielartikel mit simulierter Preishistorie hinzugefügt.',
                () => loadDemoData(AppDatabase.instance)),
          ),
          ListTile(
            leading: const Icon(Icons.delete_forever_outlined),
            title: const Text('Alle Daten löschen'),
            onTap: () => _confirm('Alles löschen?',
                'Warenkorb und gesamte Preishistorie werden gelöscht.',
                () => AppDatabase.instance.clearAll()),
          ),
          const SizedBox(height: 16),
          Padding(
            padding: const EdgeInsets.all(16),
            child: Text(
              'PocketActions liest die öffentlich sichtbaren Preise direkt auf deinem Gerät aus. '
              'Alle Daten bleiben lokal. Shops können ihre Seiten jederzeit ändern oder '
              'automatische Abfragen einschränken.',
              style: t.bodySmall,
            ),
          ),
        ],
      ),
    );
  }
}
