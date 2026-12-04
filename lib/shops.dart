import 'package:flutter/material.dart';

/// Definition eines Distributors / Online-Shops.
///
/// Neue Shops können hier einfach ergänzt werden: Host, Such-URL, Aktionsseite
/// und ein Regex, der Produkt-Links auf Such-/Aktionsseiten erkennt.
class Shop {
  final String id;
  final String name;
  final Color color;
  final List<String> hosts;
  final String Function(String query) searchUrl;
  final String dealsUrl;
  final RegExp productLink;

  const Shop({
    required this.id,
    required this.name,
    required this.color,
    required this.hosts,
    required this.searchUrl,
    required this.dealsUrl,
    required this.productLink,
  });

  String get baseUrl => 'https://${hosts.first}';

  bool matchesUrl(Uri uri) =>
      hosts.contains(uri.host.toLowerCase());
}

String _q(String s) => Uri.encodeQueryComponent(s);

final List<Shop> allShops = [
  Shop(
    id: 'brack',
    name: 'Brack',
    color: const Color(0xFFE30613),
    hosts: const ['www.brack.ch', 'brack.ch'],
    searchUrl: (q) => 'https://www.brack.ch/search?query=${_q(q)}',
    dealsUrl: 'https://www.brack.ch/aktionen',
    productLink: RegExp(r'^/(?!search|aktionen|marken|c/)[a-z0-9\-]+-\d{5,}$'),
  ),
  Shop(
    id: 'galaxus',
    name: 'Galaxus',
    color: const Color(0xFF1F2A44),
    hosts: const ['www.galaxus.ch', 'galaxus.ch'],
    searchUrl: (q) => 'https://www.galaxus.ch/de/search?q=${_q(q)}',
    dealsUrl: 'https://www.galaxus.ch/de/daily-deal',
    productLink: RegExp(r'^/(de|fr|it|en)/s\d+/product/[^?#]+-\d+$'),
  ),
  Shop(
    id: 'digitec',
    name: 'Digitec',
    color: const Color(0xFF005598),
    hosts: const ['www.digitec.ch', 'digitec.ch'],
    searchUrl: (q) => 'https://www.digitec.ch/de/search?q=${_q(q)}',
    dealsUrl: 'https://www.digitec.ch/de/daily-deal',
    productLink: RegExp(r'^/(de|fr|it|en)/s\d+/product/[^?#]+-\d+$'),
  ),
  Shop(
    id: 'interdiscount',
    name: 'Interdiscount',
    color: const Color(0xFFD5001C),
    hosts: const ['www.interdiscount.ch', 'interdiscount.ch'],
    searchUrl: (q) => 'https://www.interdiscount.ch/de/search?search=${_q(q)}',
    dealsUrl: 'https://www.interdiscount.ch/de/aktionen',
    productLink: RegExp(r'^/(de|fr|it)/product/[^?#]+$'),
  ),
  Shop(
    id: 'microspot',
    name: 'Microspot',
    color: const Color(0xFF00A0DF),
    hosts: const ['www.microspot.ch', 'microspot.ch'],
    searchUrl: (q) => 'https://www.microspot.ch/de/search?search=${_q(q)}',
    dealsUrl: 'https://www.microspot.ch/de/aktionen',
    productLink: RegExp(r'^/(de|fr|it)/[^?#]+--p\d+$'),
  ),
  Shop(
    id: 'mediamarkt',
    name: 'MediaMarkt',
    color: const Color(0xFFDF0000),
    hosts: const ['www.mediamarkt.ch', 'mediamarkt.ch'],
    searchUrl: (q) => 'https://www.mediamarkt.ch/de/search.html?query=${_q(q)}',
    dealsUrl: 'https://www.mediamarkt.ch/de/promo-list/show_all?query=show_all',
    productLink: RegExp(r'^/(de|fr|it)/product/_[^?#]+\.html$'),
  ),
];

Shop? shopById(String id) {
  for (final s in allShops) {
    if (s.id == id) return s;
  }
  return null;
}

Shop? shopForUrl(String url) {
  final uri = Uri.tryParse(url.trim());
  if (uri == null || uri.host.isEmpty) return null;
  for (final s in allShops) {
    if (s.matchesUrl(uri)) return s;
  }
  return null;
}

// Diagrammfarben: feste, farbenblind-geprüfte Reihenfolge je Shop (nicht die
// Markenfarben – Brack, Interdiscount und MediaMarkt wären alle rot).
const _seriesLight = [
  Color(0xFF257DE0), Color(0xFFF47230), Color(0xFF00B894),
  Color(0xFFF2A600), Color(0xFFEE7FAC), Color(0xFF008A17),
  Color(0xFF6A4CE2), Color(0xFFEC4647),
];
const _seriesDark = [
  Color(0xFF338CED), Color(0xFFE76624), Color(0xFF00A888),
  Color(0xFFD28E05), Color(0xFFE24D8B), Color(0xFF0AAC23),
  Color(0xFF9887EF), Color(0xFFEB6263),
];

Color seriesColor(String shopId, {required bool dark}) {
  final i = allShops.indexWhere((s) => s.id == shopId);
  final list = dark ? _seriesDark : _seriesLight;
  return list[(i < 0 ? list.length - 1 : i) % list.length];
}
