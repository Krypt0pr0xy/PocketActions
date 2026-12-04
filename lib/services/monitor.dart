import 'dart:async';

import 'package:intl/intl.dart';

import '../models.dart';
import '../shops.dart';
import 'database.dart';
import 'notifications.dart';
import 'scraper.dart';
import 'settings.dart';

final chf = NumberFormat.currency(locale: 'de_CH', symbol: 'CHF ', decimalDigits: 2);

class RefreshResult {
  int checked = 0;
  int failed = 0;
  int drops = 0;
}

/// Kernlogik: Artikel hinzufügen, Angebote anderer Shops finden, Preise prüfen
/// und die Preishistorie fortschreiben.
class PriceMonitor {
  PriceMonitor({Scraper? scraper, AppDatabase? db})
      : scraper = scraper ?? Scraper(),
        db = db ?? AppDatabase.instance;

  final Scraper scraper;
  final AppDatabase db;

  /// Fügt einen Artikel anhand eines Shop-Links hinzu und gibt seine ID zurück.
  Future<int> addFromUrl(String rawUrl) async {
    final url = extractUrl(rawUrl);
    if (url == null) throw ScrapeException('Kein gültiger Link gefunden');
    final shop = shopForUrl(url);
    if (shop == null) {
      throw ScrapeException(
          'Dieser Shop wird (noch) nicht unterstützt. Unterstützt: ${allShops.map((s) => s.name).join(', ')}');
    }
    final sp = await scraper.scrapeProduct(url);
    return _storeScraped(shop, sp);
  }

  /// Fügt einen Artikel aus einem Such- oder Aktionstreffer hinzu.
  Future<int> addFromHit(SearchHit hit) async {
    final shop = shopById(hit.shopId)!;
    ScrapedProduct sp;
    try {
      sp = await scraper.scrapeProduct(hit.url);
    } on ScrapeException {
      if (hit.name == null) rethrow;
      sp = ScrapedProduct(
          url: hit.url,
          name: hit.name,
          imageUrl: hit.imageUrl,
          price: hit.price,
          regularPrice: hit.regularPrice);
    }
    return _storeScraped(shop, sp);
  }

  Future<int> _storeScraped(Shop shop, ScrapedProduct sp) async {
    Product? existing;
    if (sp.gtin != null) existing = await db.productByGtin(sp.gtin!);
    final int productId = existing?.id ??
        await db.insertProduct(Product(
          name: sp.name ?? 'Unbekannter Artikel',
          imageUrl: sp.imageUrl,
          gtin: sp.gtin,
          createdAt: DateTime.now(),
        ));
    await _saveOffer(productId, shop.id, sp);
    return productId;
  }

  Future<void> _saveOffer(int productId, String shopId, ScrapedProduct sp) async {
    final now = DateTime.now();
    await db.upsertOffer(Offer(
      productId: productId,
      shopId: shopId,
      url: sp.url,
      price: sp.price,
      regularPrice: sp.regularPrice,
      available: sp.available,
      lastChecked: now,
    ));
    if (sp.price != null) {
      await db.addPricePoint(PricePoint(
          productId: productId, shopId: shopId, price: sp.price!, time: now));
    }
  }

  /// Sucht denselben Artikel in allen aktivierten Shops, in denen noch kein
  /// Angebot hinterlegt ist. Primär über die EAN, sonst über den Namen.
  Future<int> discoverOffers(Product product, {Set<String>? shopIds}) async {
    final settings = await AppSettings.load();
    final enabled = shopIds ?? settings.enabledShops;
    final have = (await db.offers(productId: product.id)).map((o) => o.shopId).toSet();
    final todo = allShops.where((s) => enabled.contains(s.id) && !have.contains(s.id));
    var found = 0;
    await Future.wait(todo.map((shop) async {
      try {
        final sp = await _findInShop(shop, product);
        if (sp != null) {
          await _saveOffer(product.id!, shop.id, sp);
          found++;
        }
      } catch (_) {
        // Shop nicht erreichbar oder Artikel nicht gefunden
      }
    }));
    return found;
  }

  Future<ScrapedProduct?> _findInShop(Shop shop, Product product) async {
    if (product.gtin != null) {
      final hits = await scraper.search(shop, product.gtin!, limit: 3);
      for (final h in hits.take(2)) {
        final sp = await scraper.scrapeProduct(h.url);
        if (sp.gtin != null && _sameGtin(sp.gtin!, product.gtin!)) return sp;
        // Viele Shops leiten bei exakter EAN-Suche direkt auf das Produkt um
        if (sp.gtin == null && hits.length == 1 && nameSimilarity(sp.name ?? '', product.name) > 0.5) {
          return sp;
        }
      }
    }
    final hits = await scraper.search(shop, product.name, limit: 6);
    hits.sort((a, b) => nameSimilarity(b.name ?? '', product.name)
        .compareTo(nameSimilarity(a.name ?? '', product.name)));
    for (final h in hits.take(2)) {
      if (h.name != null && nameSimilarity(h.name!, product.name) < 0.55) continue;
      final sp = await scraper.scrapeProduct(h.url);
      if (product.gtin != null && sp.gtin != null) {
        if (_sameGtin(sp.gtin!, product.gtin!)) return sp;
        continue;
      }
      if (nameSimilarity(sp.name ?? '', product.name) >= 0.6) return sp;
    }
    return null;
  }

  bool _sameGtin(String a, String b) =>
      a.replaceFirst(RegExp(r'^0+'), '') == b.replaceFirst(RegExp(r'^0+'), '');

  /// Prüft alle Angebote eines Artikels.
  Future<RefreshResult> refreshProduct(Product product, {AppSettings? settings}) async {
    settings ??= await AppSettings.load();
    final result = RefreshResult();
    final offers = await db.offers(productId: product.id);
    final before = _best(offers);
    for (final o in offers) {
      if (!settings.enabledShops.contains(o.shopId)) continue;
      result.checked++;
      try {
        final sp = await scraper.scrapeProduct(o.url);
        final last = await db.lastPricePoint(product.id!, o.shopId);
        final now = DateTime.now();
        await db.upsertOffer(Offer(
          productId: product.id!,
          shopId: o.shopId,
          url: o.url,
          price: sp.price ?? o.price,
          regularPrice: sp.regularPrice,
          available: sp.available,
          lastChecked: now,
        ));
        if (sp.price != null &&
            (last == null ||
                (last.price - sp.price!).abs() > 0.004 ||
                now.difference(last.time) > const Duration(hours: 20))) {
          await db.addPricePoint(PricePoint(
              productId: product.id!, shopId: o.shopId, price: sp.price!, time: now));
        }
        if (sp.price != null && last != null &&
            sp.price! < last.price * (1 - settings.notifyDropPercent / 100)) {
          result.drops++;
          if (settings.notifications) {
            final shop = shopById(o.shopId);
            await Notifier.instance.priceDrop(
              id: product.id! * 100 + allShops.indexWhere((s) => s.id == o.shopId),
              title: 'Preissenkung: ${product.name}',
              body: '${shop?.name ?? o.shopId}: ${chf.format(sp.price!)} (vorher ${chf.format(last.price)})',
            );
          }
        }
      } on ScrapeException catch (e) {
        result.failed++;
        await db.upsertOffer(Offer(
          productId: o.productId,
          shopId: o.shopId,
          url: o.url,
          price: o.price,
          regularPrice: o.regularPrice,
          available: o.available,
          lastChecked: o.lastChecked,
          error: e.message,
        ));
      }
    }
    // Wunschpreis erreicht?
    final after = _best(await db.offers(productId: product.id));
    final target = product.targetPrice;
    if (settings.notifications && target != null && after != null &&
        after.price! <= target && (before?.price == null || before!.price! > target)) {
      await Notifier.instance.priceDrop(
        id: product.id! * 100 + 99,
        title: 'Wunschpreis erreicht: ${product.name}',
        body: '${shopById(after.shopId)?.name}: ${chf.format(after.price!)} (Ziel ${chf.format(target)})',
      );
    }
    return result;
  }

  /// Prüft den gesamten Warenkorb (Vordergrund oder Hintergrund-Job).
  Future<RefreshResult> refreshAll() async {
    final settings = await AppSettings.load();
    final total = RefreshResult();
    for (final p in await db.products()) {
      final r = await refreshProduct(p, settings: settings);
      total
        ..checked += r.checked
        ..failed += r.failed
        ..drops += r.drops;
    }
    return total;
  }

  static Offer? _best(List<Offer> offers) {
    final valid = offers.where((o) => o.price != null && o.available).toList()
      ..sort((a, b) => a.price!.compareTo(b.price!));
    return valid.isEmpty ? null : valid.first;
  }

  static Offer? bestOffer(List<Offer> offers) => _best(offers);
}

/// Holt die erste URL aus einem geteilten Text ("Schau mal: https://...").
String? extractUrl(String text) {
  final m = RegExp(r'https?://[^\s<>"]+').firstMatch(text);
  return m?.group(0);
}

/// Einfache Ähnlichkeit zweier Produktnamen (Überlappung der Wörter, 0..1).
double nameSimilarity(String a, String b) {
  Set<String> tokens(String s) => s
      .toLowerCase()
      .replaceAll(RegExp(r'[^a-z0-9äöüéèà]+'), ' ')
      .split(' ')
      .where((t) => t.length > 1)
      .toSet();
  final ta = tokens(a), tb = tokens(b);
  if (ta.isEmpty || tb.isEmpty) return 0;
  final inter = ta.intersection(tb).length;
  final small = ta.length < tb.length ? ta.length : tb.length;
  final jaccard = inter / ta.union(tb).length;
  final overlap = inter / small;
  return (jaccard + overlap) / 2;
}
