import 'package:flutter/material.dart';

import '../models.dart';
import '../services/database.dart';
import '../services/monitor.dart';
import '../services/scraper.dart';
import '../services/settings.dart';
import '../shops.dart';
import 'product_screen.dart';
import 'widgets.dart';

/// Aktionen: (1) Artikel im Warenkorb, die gerade reduziert oder auf
/// Tiefstpreis sind, (2) aktuelle Aktionen/Tagesangebote der Shops.
class DealsScreen extends StatefulWidget {
  const DealsScreen({super.key});

  @override
  State<DealsScreen> createState() => _DealsScreenState();
}

class _BasketDeal {
  final Product product;
  final Offer offer;
  final String reason;
  final double? percent;
  _BasketDeal(this.product, this.offer, this.reason, this.percent);
}

class _DealsScreenState extends State<DealsScreen> {
  final _db = AppDatabase.instance;
  final _monitor = PriceMonitor();
  List<_BasketDeal> _basketDeals = [];
  List<Shop> _shops = [];
  String? _shopId;
  final Map<String, List<SearchHit>> _cache = {};
  final Map<String, String> _errors = {};
  bool _loadingShop = false;
  final Set<String> _adding = {};

  @override
  void initState() {
    super.initState();
    _init();
  }

  Future<void> _init() async {
    final settings = await AppSettings.load();
    _shops = allShops.where((s) => settings.enabledShops.contains(s.id)).toList();
    await _loadBasketDeals();
    if (_shops.isNotEmpty) _selectShop(_shops.first.id);
  }

  Future<void> _loadBasketDeals() async {
    final deals = <_BasketDeal>[];
    final since = DateTime.now().subtract(const Duration(days: 30));
    for (final p in await _db.products()) {
      final offers = await _db.offers(productId: p.id);
      final hist = await _db.history(p.id!, since: since);
      for (final o in offers.where((o) => o.price != null && o.available)) {
        if (o.isOnSale) {
          deals.add(_BasketDeal(p, o, 'Aktion statt ${chf.format(o.regularPrice!)}', o.discountPercent));
          continue;
        }
        final shopHist = hist.where((h) => h.shopId == o.shopId).map((h) => h.price).toList();
        if (shopHist.length < 2) continue;
        final avg = shopHist.reduce((a, b) => a + b) / shopHist.length;
        final drop = (1 - o.price! / avg) * 100;
        if (drop >= 5) {
          deals.add(_BasketDeal(p, o, '${drop.round()}% unter 30-Tage-Schnitt', drop));
        }
      }
    }
    deals.sort((a, b) => (b.percent ?? 0).compareTo(a.percent ?? 0));
    if (mounted) setState(() => _basketDeals = deals);
  }

  Future<void> _selectShop(String id, {bool force = false}) async {
    setState(() {
      _shopId = id;
      if (force) {
        _cache.remove(id);
        _errors.remove(id);
      }
    });
    if (_cache.containsKey(id) && !force) return;
    setState(() => _loadingShop = true);
    try {
      final hits = await _monitor.scraper.deals(shopById(id)!);
      _cache[id] = hits;
      if (hits.isEmpty) _errors[id] = 'Keine Aktionen erkannt.';
    } catch (e) {
      _errors[id] = e.toString();
    }
    if (mounted) setState(() => _loadingShop = false);
  }

  Future<void> _addHit(SearchHit h) async {
    setState(() => _adding.add(h.url));
    try {
      final id = await _monitor.addFromHit(h);
      final p = await _db.product(id);
      if (p != null) await _monitor.discoverOffers(p);
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('Zum Warenkorb hinzugefügt')));
      }
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('$e')));
      }
    }
    if (mounted) setState(() => _adding.remove(h.url));
  }

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    final shop = _shopId == null ? null : shopById(_shopId!);
    final hits = _shopId == null ? null : _cache[_shopId];
    return Scaffold(
      appBar: AppBar(title: const Text('Aktionen')),
      body: RefreshIndicator(
        onRefresh: () async {
          await _loadBasketDeals();
          if (_shopId != null) await _selectShop(_shopId!, force: true);
        },
        child: ListView(
          padding: const EdgeInsets.only(bottom: 24),
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 4),
              child: Text('In deinem Warenkorb', style: t.titleMedium),
            ),
            if (_basketDeals.isEmpty)
              const Padding(
                padding: EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                child: Text('Aktuell ist kein Artikel aus deinem Warenkorb reduziert.'),
              ),
            for (final d in _basketDeals)
              ListTile(
                leading: ProductImage(d.product.imageUrl, size: 44),
                title: Text(d.product.name, maxLines: 2, overflow: TextOverflow.ellipsis),
                subtitle: Row(children: [
                  ShopBadge(d.offer.shopId, dense: true),
                  const SizedBox(width: 6),
                  Expanded(child: Text(d.reason, overflow: TextOverflow.ellipsis)),
                ]),
                trailing: Text(chf.format(d.offer.price!),
                    style: const TextStyle(fontWeight: FontWeight.bold)),
                onTap: () => Navigator.of(context).push(MaterialPageRoute(
                    builder: (_) => ProductScreen(productId: d.product.id!))),
              ),
            const Divider(height: 32),
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
              child: Text('Aktionen der Shops', style: t.titleMedium),
            ),
            SizedBox(
              height: 48,
              child: ListView(
                scrollDirection: Axis.horizontal,
                padding: const EdgeInsets.symmetric(horizontal: 12),
                children: [
                  for (final s in _shops)
                    Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 4),
                      child: ChoiceChip(
                        label: Text(s.name),
                        selected: s.id == _shopId,
                        onSelected: (_) => _selectShop(s.id),
                      ),
                    ),
                ],
              ),
            ),
            if (shop != null)
              Align(
                alignment: Alignment.centerLeft,
                child: TextButton.icon(
                  onPressed: () => openUrl(context, shop.dealsUrl),
                  icon: const Icon(Icons.open_in_new, size: 18),
                  label: Text('Aktionsseite von ${shop.name} öffnen'),
                ),
              ),
            if (_loadingShop)
              const Padding(
                padding: EdgeInsets.all(24),
                child: Center(child: CircularProgressIndicator()),
              )
            else if (_shopId != null && _errors[_shopId] != null && (hits == null || hits.isEmpty))
              Padding(
                padding: const EdgeInsets.all(16),
                child: Text(
                  '${_errors[_shopId]}\n\nManche Shops schützen ihre Seiten vor automatischen '
                  'Abfragen. Über den Button oben kannst du die Aktionen direkt im Browser ansehen.',
                  style: t.bodySmall,
                ),
              )
            else if (hits != null)
              for (final h in hits)
                ListTile(
                  leading: ProductImage(h.imageUrl, size: 44),
                  title: Text(h.name ?? h.url, maxLines: 2, overflow: TextOverflow.ellipsis),
                  subtitle: h.price == null
                      ? null
                      : Row(children: [
                          Text(chf.format(h.price!),
                              style: const TextStyle(fontWeight: FontWeight.bold)),
                          if (h.regularPrice != null) ...[
                            const SizedBox(width: 8),
                            Text(chf.format(h.regularPrice!),
                                style: const TextStyle(decoration: TextDecoration.lineThrough)),
                          ],
                        ]),
                  onTap: () => openUrl(context, h.url),
                  trailing: _adding.contains(h.url)
                      ? const SizedBox(
                          width: 24, height: 24, child: CircularProgressIndicator(strokeWidth: 2))
                      : IconButton(
                          tooltip: 'Zum Warenkorb',
                          icon: const Icon(Icons.add_shopping_cart),
                          onPressed: () => _addHit(h),
                        ),
                ),
          ],
        ),
      ),
    );
  }
}
