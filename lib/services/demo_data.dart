import 'dart:math';

import '../models.dart';
import '../shops.dart';
import 'database.dart';

/// Erzeugt Beispielartikel mit simulierter Preishistorie, damit die App auch
/// ohne Internetzugriff ausprobiert werden kann.
Future<void> loadDemoData(AppDatabase db) async {
  final rnd = Random(42);
  final now = DateTime.now();
  const demo = [
    ('Sony WH-1000XM5 Kopfhörer, Schwarz', 329.0, ['brack', 'galaxus', 'digitec', 'interdiscount', 'mediamarkt']),
    ('Apple AirPods Pro (2. Generation, USB-C)', 229.0, ['brack', 'galaxus', 'microspot', 'interdiscount', 'mediamarkt']),
    ('Nintendo Switch 2', 469.0, ['galaxus', 'digitec', 'microspot', 'mediamarkt']),
    ('Samsung Galaxy Tab S10 FE 128 GB', 449.0, ['brack', 'galaxus', 'interdiscount', 'microspot']),
  ];
  for (final (name, base, shops) in demo) {
    final id = await db.insertProduct(Product(name: name, createdAt: now));
    for (final shopId in shops) {
      var price = base * (0.95 + rnd.nextDouble() * 0.12);
      double? regular;
      for (var d = 180; d >= 0; d -= 1 + rnd.nextInt(3)) {
        // langsamer Preiszerfall + gelegentliche Aktionen
        if (rnd.nextDouble() < 0.18) {
          price = price * (0.985 + rnd.nextDouble() * 0.03);
        }
        var p = price;
        final sale = rnd.nextDouble() < 0.06;
        if (sale) p = price * (0.82 + rnd.nextDouble() * 0.08);
        p = (p * 20).round() / 20 - 0.05; // ,95-Preise
        await db.addPricePoint(PricePoint(
          productId: id,
          shopId: shopId,
          price: p,
          time: now.subtract(Duration(days: d, hours: rnd.nextInt(12))),
        ));
        regular = sale && d < 3 ? (price * 20).round() / 20 - 0.05 : null;
      }
      final last = await db.lastPricePoint(id, shopId);
      await db.upsertOffer(Offer(
        productId: id,
        shopId: shopId,
        url: shopById(shopId)!.searchUrl(name),
        price: last?.price,
        regularPrice: regular,
        lastChecked: now,
      ));
    }
  }
}
