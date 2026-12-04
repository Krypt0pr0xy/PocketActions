import 'package:flutter/material.dart';

import '../models.dart';
import '../services/database.dart';
import '../services/monitor.dart';
import 'add_product_screen.dart';
import 'product_screen.dart';
import 'widgets.dart';

class BasketItem {
  final Product product;
  final List<Offer> offers;
  final double? priceWeekAgo;

  BasketItem(this.product, this.offers, this.priceWeekAgo);

  Offer? get best => PriceMonitor.bestOffer(offers);

  /// Veränderung des Bestpreises gegenüber vor 7 Tagen (in %).
  double? get weekChange {
    final b = best?.price;
    if (b == null || priceWeekAgo == null || priceWeekAgo == 0) return null;
    return (b - priceWeekAgo!) / priceWeekAgo! * 100;
  }
}

class BasketScreen extends StatefulWidget {
  const BasketScreen({super.key});

  @override
  State<BasketScreen> createState() => BasketScreenState();
}

class BasketScreenState extends State<BasketScreen> {
  final _db = AppDatabase.instance;
  List<BasketItem> _items = [];
  bool _loading = true;
  bool _refreshing = false;

  @override
  void initState() {
    super.initState();
    reload();
  }

  Future<void> reload() async {
    final products = await _db.products();
    final allOffers = await _db.offers();
    final weekAgo = DateTime.now().subtract(const Duration(days: 7));
    final items = <BasketItem>[];
    for (final p in products) {
      final hist = await _db.history(p.id!, since: weekAgo.subtract(const Duration(days: 3)));
      // günstigster Preis zum Zeitpunkt "vor 7 Tagen"
      final perShop = <String, double>{};
      for (final h in hist) {
        if (h.time.isBefore(weekAgo)) perShop[h.shopId] = h.price;
      }
      final old = perShop.values.isEmpty
          ? null
          : perShop.values.reduce((a, b) => a < b ? a : b);
      items.add(BasketItem(
          p, allOffers.where((o) => o.productId == p.id).toList(), old));
    }
    if (!mounted) return;
    setState(() {
      _items = items;
      _loading = false;
    });
  }

  Future<void> _refreshAll() async {
    setState(() => _refreshing = true);
    final r = await PriceMonitor().refreshAll();
    await reload();
    if (!mounted) return;
    setState(() => _refreshing = false);
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(
      content: Text(
          '${r.checked} Preise geprüft${r.failed > 0 ? ', ${r.failed} fehlgeschlagen' : ''}${r.drops > 0 ? ', ${r.drops} Preissenkung(en)!' : ''}'),
    ));
  }

  Future<void> _add() async {
    final added = await Navigator.of(context)
        .push<bool>(MaterialPageRoute(builder: (_) => const AddProductScreen()));
    if (added == true) reload();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Mein Warenkorb'),
        actions: [
          IconButton(
            tooltip: 'Alle Preise jetzt prüfen',
            onPressed: _refreshing || _items.isEmpty ? null : _refreshAll,
            icon: _refreshing
                ? const SizedBox(
                    width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2))
                : const Icon(Icons.refresh),
          ),
        ],
      ),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: _add,
        icon: const Icon(Icons.add),
        label: const Text('Artikel'),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _items.isEmpty
              ? _empty()
              : RefreshIndicator(
                  onRefresh: _refreshAll,
                  child: ListView(
                    padding: const EdgeInsets.only(bottom: 96),
                    children: [
                      _summary(),
                      for (final it in _items) _tile(it),
                    ],
                  ),
                ),
    );
  }

  Widget _empty() => Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.shopping_basket_outlined, size: 72),
              const SizedBox(height: 16),
              Text('Dein Warenkorb ist leer',
                  style: Theme.of(context).textTheme.titleLarge),
              const SizedBox(height: 8),
              const Text(
                'Füge Artikel per Suche oder Link hinzu – oder teile einen Produkt-Link '
                'direkt aus der Shop-App mit PocketActions. Die Preise werden danach '
                'automatisch überwacht.',
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 16),
              FilledButton.icon(
                  onPressed: _add,
                  icon: const Icon(Icons.add),
                  label: const Text('Ersten Artikel hinzufügen')),
            ],
          ),
        ),
      );

  Widget _summary() {
    var cheapestMix = 0.0;
    var complete = 0;
    final perShop = <String, double>{};
    final perShopCount = <String, int>{};
    for (final it in _items) {
      final b = it.best;
      if (b != null) {
        cheapestMix += b.price! * it.product.quantity;
        complete++;
      }
      for (final o in it.offers.where((o) => o.price != null && o.available)) {
        perShop[o.shopId] = (perShop[o.shopId] ?? 0) + o.price! * it.product.quantity;
        perShopCount[o.shopId] = (perShopCount[o.shopId] ?? 0) + 1;
      }
    }
    // Shop, bei dem alle Artikel erhältlich sind
    final full = perShop.keys.where((s) => perShopCount[s] == _items.length).toList()
      ..sort((a, b) => perShop[a]!.compareTo(perShop[b]!));
    final onSale = _items.where((i) => i.offers.any((o) => o.isOnSale)).length;
    final t = Theme.of(context).textTheme;
    return Card(
      margin: const EdgeInsets.fromLTRB(12, 8, 12, 8),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Günstigste Kombination', style: t.labelLarge),
            Text(chf.format(cheapestMix),
                style: t.headlineMedium?.copyWith(fontWeight: FontWeight.bold)),
            Text('$complete von ${_items.length} Artikeln mit Preis', style: t.bodySmall),
            if (full.isNotEmpty) ...[
              const Divider(height: 24),
              Text('Alles bei einem Shop:', style: t.labelLarge),
              const SizedBox(height: 6),
              for (final s in full.take(3))
                Padding(
                  padding: const EdgeInsets.symmetric(vertical: 2),
                  child: Row(children: [
                    ShopBadge(s, dense: true),
                    const Spacer(),
                    Text(chf.format(perShop[s]!),
                        style: const TextStyle(fontWeight: FontWeight.w600)),
                    if (perShop[s]! - cheapestMix > 0.01)
                      Text('  (+${chf.format(perShop[s]! - cheapestMix)})',
                          style: t.bodySmall),
                  ]),
                ),
            ],
            if (onSale > 0) ...[
              const SizedBox(height: 10),
              Row(children: [
                const Icon(Icons.local_offer, size: 16, color: Color(0xFFE4002B)),
                const SizedBox(width: 6),
                Text('$onSale Artikel aktuell in Aktion'),
              ]),
            ],
          ],
        ),
      ),
    );
  }

  Widget _tile(BasketItem it) {
    final best = it.best;
    final change = it.weekChange;
    final t = Theme.of(context).textTheme;
    return Card(
      margin: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () async {
          await Navigator.of(context).push(MaterialPageRoute(
              builder: (_) => ProductScreen(productId: it.product.id!)));
          reload();
        },
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Row(
            children: [
              ProductImage(it.product.imageUrl),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      it.product.quantity > 1
                          ? '${it.product.quantity}× ${it.product.name}'
                          : it.product.name,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: t.titleSmall,
                    ),
                    const SizedBox(height: 6),
                    Wrap(spacing: 6, runSpacing: 4, crossAxisAlignment: WrapCrossAlignment.center, children: [
                      if (best != null) ShopBadge(best.shopId, dense: true),
                      Text('${it.offers.length} ${it.offers.length == 1 ? 'Shop' : 'Shops'}',
                          style: t.bodySmall),
                      if (best != null && best.isOnSale)
                        SaleBadge('-${best.discountPercent!.round()}%'),
                    ]),
                  ],
                ),
              ),
              const SizedBox(width: 8),
              Column(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  Text(best == null ? '–' : chf.format(best.price!),
                      style: t.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                  if (change != null && change.abs() >= 0.5)
                    Row(mainAxisSize: MainAxisSize.min, children: [
                      Icon(change < 0 ? Icons.trending_down : Icons.trending_up,
                          size: 16, color: change < 0 ? Colors.green : Colors.red),
                      Text(' ${change.abs().toStringAsFixed(1)}% / 7T',
                          style: t.bodySmall?.copyWith(
                              color: change < 0 ? Colors.green : Colors.red)),
                    ]),
                  if (it.product.targetPrice != null)
                    Text('Ziel ${chf.format(it.product.targetPrice!)}', style: t.bodySmall),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}
