import 'dart:async';
import 'dart:convert';

import 'package:html/dom.dart' as dom;
import 'package:html/parser.dart' as html_parser;
import 'package:http/http.dart' as http;

import '../models.dart';
import '../shops.dart';

class ScrapeException implements Exception {
  final String message;
  final bool blocked;
  ScrapeException(this.message, {this.blocked = false});
  @override
  String toString() => message;
}

/// Liest Preise direkt auf dem Gerät aus den Shop-Webseiten aus.
///
/// Die meisten Schweizer Shops liefern strukturierte Produktdaten
/// (schema.org JSON-LD: Name, Bild, EAN/GTIN, Preis, Verfügbarkeit). Diese
/// werden bevorzugt verwendet, mit Meta-Tags als Fallback.
class Scraper {
  Scraper({http.Client? client}) : _client = client ?? http.Client();

  final http.Client _client;

  static const _headers = {
    'User-Agent':
        'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36',
    'Accept':
        'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8',
    'Accept-Language': 'de-CH,de;q=0.9,en;q=0.6',
  };

  Future<String> fetch(String url) async {
    final http.Response res;
    try {
      res = await _client
          .get(Uri.parse(url), headers: _headers)
          .timeout(const Duration(seconds: 25));
    } on TimeoutException {
      throw ScrapeException('Zeitüberschreitung');
    } catch (e) {
      throw ScrapeException('Netzwerkfehler: $e');
    }
    final body = utf8.decode(res.bodyBytes, allowMalformed: true);
    if (res.statusCode == 403 || res.statusCode == 429 || res.statusCode == 503) {
      throw ScrapeException('Shop blockiert die Anfrage (HTTP ${res.statusCode})',
          blocked: true);
    }
    if (res.statusCode >= 400) {
      throw ScrapeException('HTTP ${res.statusCode}');
    }
    return body;
  }

  /// Produktseite auslesen.
  Future<ScrapedProduct> scrapeProduct(String url) async {
    final body = await fetch(url);
    final p = parseProductPage(body, url);
    if (p.price == null && p.name == null) {
      throw ScrapeException('Keine Produktdaten gefunden');
    }
    return p;
  }

  /// Sucht in einem Shop (z. B. nach EAN oder Name) und liefert Produkt-Links.
  Future<List<SearchHit>> search(Shop shop, String query, {int limit = 8}) async {
    final body = await fetch(shop.searchUrl(query));
    return parseListingPage(body, shop, limit: limit);
  }

  /// Aktionsseite eines Shops auslesen.
  Future<List<SearchHit>> deals(Shop shop, {int limit = 30}) async {
    final body = await fetch(shop.dealsUrl);
    return parseListingPage(body, shop, limit: limit);
  }

  void close() => _client.close();
}

// ---------------------------------------------------------------------------
// Parser (rein funktional -> gut testbar)
// ---------------------------------------------------------------------------

/// Wandelt Preisangaben wie `749`, `"1'299.90"`, `"CHF 1 299.–"` oder
/// `"12,50"` in eine Zahl um.
double? parsePrice(Object? v) {
  if (v == null) return null;
  if (v is num) return v > 0 ? v.toDouble() : null;
  var s = v.toString().trim();
  if (s.isEmpty) return null;
  s = s
      .replaceAll(RegExp(r'[A-Za-z\s   ]'), '')
      .replaceAll("'", '')
      .replaceAll('’', '')
      .replaceAll(RegExp(r'[.,][-–—]+$'), '')
      .replaceAll(RegExp(r'[-–—]+$'), '');
  // "1.299,90" -> "1299.90"; "12,50" -> "12.50"
  if (s.contains(',') && s.contains('.')) {
    if (s.lastIndexOf(',') > s.lastIndexOf('.')) {
      s = s.replaceAll('.', '').replaceAll(',', '.');
    } else {
      s = s.replaceAll(',', '');
    }
  } else if (s.contains(',')) {
    s = s.replaceAll(',', '.');
  }
  final m = RegExp(r'\d+(\.\d+)?').firstMatch(s);
  if (m == null) return null;
  final d = double.tryParse(m.group(0)!);
  return (d != null && d > 0) ? d : null;
}

List<Object?> _jsonLdBlocks(dom.Document doc) {
  final out = <Object?>[];
  for (final el in doc.querySelectorAll('script[type="application/ld+json"]')) {
    try {
      out.add(jsonDecode(el.text.trim()));
    } catch (_) {
      // fehlerhaftes JSON ignorieren
    }
  }
  return out;
}

bool _hasType(Map m, Set<String> types) {
  final t = m['@type'];
  if (t is String) return types.contains(t);
  if (t is List) return t.any((e) => types.contains(e));
  return false;
}

/// Findet den ersten Product/ProductGroup-Knoten (Breitensuche, auch in
/// `@graph`, `mainEntity` oder `BuyAction.object`).
Map? findProductNode(Object? root) {
  final queue = <Object?>[root];
  var guard = 0;
  while (queue.isNotEmpty && guard++ < 5000) {
    final n = queue.removeAt(0);
    if (n is Map) {
      if (_hasType(n, const {'Product', 'ProductGroup', 'IndividualProduct'})) {
        return n;
      }
      for (final e in n.entries) {
        // Varianten/Zusatzleistungen nicht durchsuchen, bevor der Hauptknoten gefunden ist
        if (e.key == 'review' || e.key == 'addOn') continue;
        if (e.value is Map || e.value is List) queue.add(e.value);
      }
    } else if (n is List) {
      queue.addAll(n);
    }
  }
  return null;
}

String? _str(Object? v) {
  if (v == null) return null;
  if (v is String) return v.trim().isEmpty ? null : v.trim();
  if (v is num) return v.toString();
  if (v is List && v.isNotEmpty) return _str(v.first);
  if (v is Map) return _str(v['url'] ?? v['contentUrl'] ?? v['name'] ?? v['@id']);
  return null;
}

class _OfferInfo {
  double? price;
  double? regular;
  bool available = true;
}

_OfferInfo _readOffers(Object? offers) {
  final info = _OfferInfo();
  Map? o;
  if (offers is List && offers.isNotEmpty) {
    // günstigstes Angebot nehmen
    final maps = offers.whereType<Map>().toList();
    maps.sort((a, b) => (parsePrice(a['price']) ?? 1e12)
        .compareTo(parsePrice(b['price']) ?? 1e12));
    o = maps.isEmpty ? null : maps.first;
  } else if (offers is Map) {
    o = offers;
  }
  if (o == null) return info;
  info.price = parsePrice(o['price']) ?? parsePrice(o['lowPrice']);
  final spec = o['priceSpecification'];
  final specs = spec is List ? spec : (spec is Map ? [spec] : const []);
  for (final s in specs.whereType<Map>()) {
    final type = (s['priceType'] ?? '').toString();
    final p = parsePrice(s['price']);
    if (p == null) continue;
    if (type.contains('Strikethrough') || type.contains('ListPrice') || type.contains('MSRP')) {
      info.regular = p;
    } else {
      info.price ??= p;
    }
  }
  final avail = (o['availability'] ?? '').toString();
  if (avail.contains('OutOfStock') || avail.contains('Discontinued') || avail.contains('SoldOut')) {
    info.available = false;
  }
  if (info.regular != null && info.price != null && info.regular! <= info.price!) {
    info.regular = null;
  }
  return info;
}

String? _meta(dom.Document doc, List<String> keys) {
  for (final k in keys) {
    final el = doc.querySelector('meta[property="$k"]') ??
        doc.querySelector('meta[name="$k"]') ??
        doc.querySelector('meta[itemprop="$k"]');
    final c = el?.attributes['content'];
    if (c != null && c.trim().isNotEmpty) return c.trim();
  }
  return null;
}

String _cleanTitle(String t) =>
    t.replaceAll(RegExp(r'\s*[|–-]\s*(MediaMarkt|Brack\.ch|BRACK\.CH|Galaxus|Digitec|Interdiscount|microspot\.ch|Microspot).*$', caseSensitive: false), '').trim();

/// Liest eine Produktseite aus.
ScrapedProduct parseProductPage(String body, String url) {
  final doc = html_parser.parse(body);
  String? name, image, gtin;
  double? price, regular;
  var available = true;

  for (final block in _jsonLdBlocks(doc)) {
    final p = findProductNode(block);
    if (p == null) continue;
    name ??= _str(p['name']);
    image ??= _str(p['image']);
    gtin ??= _str(p['gtin13'] ?? p['gtin'] ?? p['gtin14'] ?? p['gtin12'] ?? p['gtin8'] ?? p['ean']);
    var info = _readOffers(p['offers']);
    if (info.price == null && p['hasVariant'] is List) {
      // ProductGroup ohne eigenen Preis: Variante mit passender URL oder erste nehmen
      final variants = (p['hasVariant'] as List).whereType<Map>().toList();
      final match = variants.firstWhere(
          (v) => _str(v['url']) == url,
          orElse: () => variants.isEmpty ? {} : variants.first);
      info = _readOffers(match['offers']);
      gtin ??= _str(match['gtin13'] ?? match['gtin']);
    }
    price ??= info.price;
    regular ??= info.regular;
    if (!info.available) available = false;
    if (price != null) break;
  }

  name ??= _meta(doc, ['og:title', 'twitter:title']);
  name ??= doc.querySelector('h1')?.text.trim();
  image ??= _meta(doc, ['og:image', 'twitter:image']);
  price ??= parsePrice(_meta(doc, ['product:price:amount', 'og:price:amount', 'price']));
  if (price == null) {
    final el = doc.querySelector('[itemprop="price"]');
    price = parsePrice(el?.attributes['content'] ?? el?.text);
  }
  if (name != null) name = _cleanTitle(name);
  if (gtin != null) gtin = gtin.replaceAll(RegExp(r'\D'), '');
  if (gtin != null && gtin.isEmpty) gtin = null;

  return ScrapedProduct(
    url: url,
    name: name,
    imageUrl: image == null ? null : _absolute(image, url),
    gtin: gtin,
    price: price,
    regularPrice: regular,
    available: available,
  );
}

String _absolute(String href, String base) {
  try {
    return Uri.parse(base).resolve(href).toString();
  } catch (_) {
    return href;
  }
}

/// Liest Such- oder Aktionsseiten aus: zuerst JSON-LD ItemList, danach alle
/// Links, die wie Produkt-Links des Shops aussehen.
List<SearchHit> parseListingPage(String body, Shop shop, {int limit = 30}) {
  final doc = html_parser.parse(body);
  final hits = <String, SearchHit>{};

  // 1) strukturierte Liste
  for (final block in _jsonLdBlocks(doc)) {
    final lists = <Map>[];
    void collect(Object? n) {
      if (n is Map) {
        if (_hasType(n, const {'ItemList'})) lists.add(n);
        n.values.forEach(collect);
      } else if (n is List) {
        n.forEach(collect);
      }
    }

    collect(block);
    for (final l in lists) {
      final items = l['itemListElement'];
      if (items is! List) continue;
      for (final it in items.whereType<Map>()) {
        final item = it['item'] is Map ? it['item'] as Map : it;
        final url = _str(item['url'] ?? it['url']);
        if (url == null) continue;
        final abs = _absolute(url, shop.baseUrl);
        final info = _readOffers(item['offers']);
        hits[_key(abs)] = SearchHit(
          shopId: shop.id,
          url: abs,
          name: _str(item['name']),
          imageUrl: _str(item['image']),
          price: info.price,
          regularPrice: info.regular,
        );
      }
    }
  }

  // 2) Links im HTML
  for (final a in doc.querySelectorAll('a[href]')) {
    if (hits.length >= limit) break;
    final href = a.attributes['href']!;
    final abs = _absolute(href, shop.baseUrl);
    final uri = Uri.tryParse(abs);
    if (uri == null || !shop.matchesUrl(uri)) continue;
    if (!shop.productLink.hasMatch(uri.path)) continue;
    final key = _key(abs);
    final img = a.querySelector('img');
    final title = (a.attributes['title'] ??
            a.attributes['aria-label'] ??
            img?.attributes['alt'] ??
            a.text)
        .replaceAll(RegExp(r'\s+'), ' ')
        .trim();
    final existing = hits[key];
    if (existing != null) {
      if ((existing.name == null || existing.name!.isEmpty) && title.isNotEmpty) {
        hits[key] = SearchHit(
            shopId: shop.id,
            url: existing.url,
            name: title,
            imageUrl: existing.imageUrl ?? img?.attributes['src'],
            price: existing.price,
            regularPrice: existing.regularPrice);
      }
      continue;
    }
    hits[key] = SearchHit(
      shopId: shop.id,
      url: '${uri.scheme}://${uri.host}${uri.path}',
      name: title.isEmpty ? null : title,
      imageUrl: img?.attributes['src'] ?? img?.attributes['data-src'],
    );
  }
  return hits.values.take(limit).toList();
}

String _key(String url) {
  final u = Uri.tryParse(url);
  return u == null ? url : '${u.host}${u.path}'.toLowerCase();
}
