import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

import '../models.dart';
import '../services/monitor.dart';
import '../services/settings.dart';
import '../shops.dart';
import 'widgets.dart';

class AddProductScreen extends StatefulWidget {
  const AddProductScreen({super.key});

  @override
  State<AddProductScreen> createState() => _AddProductScreenState();
}

class _ShopResult {
  final Shop shop;
  List<SearchHit> hits = [];
  String? error;
  bool loading = true;
  _ShopResult(this.shop);
}

class _AddProductScreenState extends State<AddProductScreen> {
  final _monitor = PriceMonitor();
  final _searchCtrl = TextEditingController();
  final _urlCtrl = TextEditingController();
  List<_ShopResult> _results = [];
  bool _busy = false;
  String? _status;
  String _lastQuery = '';

  @override
  void dispose() {
    _searchCtrl.dispose();
    _urlCtrl.dispose();
    super.dispose();
  }

  Future<void> _search() async {
    final q = _searchCtrl.text.trim();
    if (q.isEmpty) return;
    FocusScope.of(context).unfocus();
    _lastQuery = q;
    final settings = await AppSettings.load();
    final shops = allShops.where((s) => settings.enabledShops.contains(s.id)).toList();
    setState(() => _results = shops.map(_ShopResult.new).toList());
    await Future.wait(_results.map((r) async {
      try {
        r.hits = await _monitor.scraper.search(r.shop, q, limit: 6);
        if (r.hits.isEmpty) r.error = 'Keine Treffer';
      } catch (e) {
        r.error = e.toString();
      }
      r.loading = false;
      if (mounted) setState(() {});
    }));
  }

  Future<void> _run(Future<int> Function() add) async {
    setState(() {
      _busy = true;
      _status = 'Artikel wird gelesen …';
    });
    try {
      final id = await add();
      setState(() => _status = 'Suche denselben Artikel in weiteren Shops …');
      final p = await _monitor.db.product(id);
      if (p != null) await _monitor.discoverOffers(p);
      if (mounted) Navigator.of(context).pop(true);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        _status = null;
      });
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('$e')));
    }
  }

  Future<void> _pasteUrl() async {
    final data = await Clipboard.getData(Clipboard.kTextPlain);
    final url = data?.text == null ? null : extractUrl(data!.text!);
    if (url != null) setState(() => _urlCtrl.text = url);
  }

  @override
  Widget build(BuildContext context) {
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        appBar: AppBar(
          title: const Text('Artikel hinzufügen'),
          bottom: const TabBar(tabs: [
            Tab(icon: Icon(Icons.search), text: 'Suchen'),
            Tab(icon: Icon(Icons.link), text: 'Link'),
          ]),
        ),
        body: Stack(
          children: [
            TabBarView(children: [_searchTab(), _linkTab()]),
            if (_busy)
              Container(
                color: Colors.black45,
                child: Center(
                  child: Card(
                    child: Padding(
                      padding: const EdgeInsets.all(24),
                      child: Column(mainAxisSize: MainAxisSize.min, children: [
                        const CircularProgressIndicator(),
                        const SizedBox(height: 16),
                        Text(_status ?? ''),
                      ]),
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }

  Widget _searchTab() => Column(
        children: [
          Padding(
            padding: const EdgeInsets.all(12),
            child: TextField(
              controller: _searchCtrl,
              textInputAction: TextInputAction.search,
              onSubmitted: (_) => _search(),
              decoration: InputDecoration(
                hintText: 'Produktname oder EAN, z. B. "Sony WH-1000XM5"',
                prefixIcon: const Icon(Icons.search),
                suffixIcon: IconButton(onPressed: _search, icon: const Icon(Icons.arrow_forward)),
                border: const OutlineInputBorder(),
              ),
            ),
          ),
          Expanded(
            child: _results.isEmpty
                ? const Padding(
                    padding: EdgeInsets.all(24),
                    child: Text(
                      'Es wird in allen aktivierten Shops gleichzeitig gesucht. '
                      'Tippe auf einen Treffer, um ihn in den Warenkorb zu legen – '
                      'PocketActions sucht danach automatisch die Preise in den anderen Shops.',
                      textAlign: TextAlign.center,
                    ),
                  )
                : ListView(
                    children: [
                      for (final r in _results) ...[
                        Padding(
                          padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
                          child: Row(children: [
                            ShopBadge(r.shop.id),
                            const SizedBox(width: 8),
                            if (r.loading)
                              const SizedBox(
                                  width: 14,
                                  height: 14,
                                  child: CircularProgressIndicator(strokeWidth: 2)),
                            if (r.error != null)
                              Expanded(
                                child: Text(r.error!,
                                    style: Theme.of(context).textTheme.bodySmall,
                                    overflow: TextOverflow.ellipsis),
                              ),
                            if (r.error != null && r.error != 'Keine Treffer')
                              TextButton.icon(
                                icon: const Icon(Icons.open_in_new, size: 16),
                                label: const Text('Im Browser'),
                                onPressed: () => launchUrl(
                                    Uri.parse(r.shop.searchUrl(_lastQuery)),
                                    mode: LaunchMode.externalApplication),
                              ),
                          ]),
                        ),
                        for (final h in r.hits)
                          ListTile(
                            leading: ProductImage(h.imageUrl, size: 44),
                            title: Text(h.name ?? h.url,
                                maxLines: 2, overflow: TextOverflow.ellipsis),
                            subtitle: h.price == null ? null : Text(chf.format(h.price!)),
                            trailing: const Icon(Icons.add_shopping_cart),
                            onTap: () => _run(() => _monitor.addFromHit(h)),
                          ),
                      ],
                    ],
                  ),
          ),
        ],
      );

  Widget _linkTab() => ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const Text(
            'Füge den Link einer Produktseite ein. Tipp: In der Shop-App oder im Browser '
            'auf "Teilen" tippen und PocketActions wählen – dann geht es automatisch.',
          ),
          const SizedBox(height: 16),
          TextField(
            controller: _urlCtrl,
            keyboardType: TextInputType.url,
            decoration: InputDecoration(
              labelText: 'Produkt-Link',
              hintText: 'https://www.brack.ch/…',
              border: const OutlineInputBorder(),
              suffixIcon: IconButton(
                  tooltip: 'Aus Zwischenablage einfügen',
                  onPressed: _pasteUrl,
                  icon: const Icon(Icons.content_paste)),
            ),
          ),
          const SizedBox(height: 16),
          FilledButton.icon(
            onPressed: () {
              final t = _urlCtrl.text.trim();
              if (t.isNotEmpty) _run(() => _monitor.addFromUrl(t));
            },
            icon: const Icon(Icons.add_shopping_cart),
            label: const Text('Hinzufügen & überwachen'),
          ),
          const SizedBox(height: 24),
          Text('Unterstützte Shops', style: Theme.of(context).textTheme.titleSmall),
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [for (final s in allShops) ShopBadge(s.id)],
          ),
        ],
      );
}
