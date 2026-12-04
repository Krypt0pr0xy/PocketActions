/// Datenmodelle der App.
library;

/// Ein Artikel im (imaginären) Warenkorb.
class Product {
  final int? id;
  final String name;
  final String? imageUrl;
  final String? gtin; // EAN – wird für den Shop-übergreifenden Vergleich genutzt
  final double? targetPrice; // Wunschpreis -> Benachrichtigung
  final int quantity;
  final DateTime createdAt;

  const Product({
    this.id,
    required this.name,
    this.imageUrl,
    this.gtin,
    this.targetPrice,
    this.quantity = 1,
    required this.createdAt,
  });

  Product copyWith({
    int? id,
    String? name,
    String? imageUrl,
    String? gtin,
    double? targetPrice,
    bool clearTarget = false,
    int? quantity,
  }) =>
      Product(
        id: id ?? this.id,
        name: name ?? this.name,
        imageUrl: imageUrl ?? this.imageUrl,
        gtin: gtin ?? this.gtin,
        targetPrice: clearTarget ? null : (targetPrice ?? this.targetPrice),
        quantity: quantity ?? this.quantity,
        createdAt: createdAt,
      );

  Map<String, Object?> toMap() => {
        'id': id,
        'name': name,
        'image_url': imageUrl,
        'gtin': gtin,
        'target_price': targetPrice,
        'quantity': quantity,
        'created_at': createdAt.millisecondsSinceEpoch,
      };

  factory Product.fromMap(Map<String, Object?> m) => Product(
        id: m['id'] as int?,
        name: m['name'] as String,
        imageUrl: m['image_url'] as String?,
        gtin: m['gtin'] as String?,
        targetPrice: (m['target_price'] as num?)?.toDouble(),
        quantity: (m['quantity'] as int?) ?? 1,
        createdAt:
            DateTime.fromMillisecondsSinceEpoch(m['created_at'] as int),
      );
}

/// Das Angebot eines Shops für einen Artikel (aktueller Stand).
class Offer {
  final int? id;
  final int productId;
  final String shopId;
  final String url;
  final double? price;
  final double? regularPrice; // Streichpreis, falls der Shop eine Aktion ausweist
  final bool available;
  final DateTime? lastChecked;
  final String? error;

  const Offer({
    this.id,
    required this.productId,
    required this.shopId,
    required this.url,
    this.price,
    this.regularPrice,
    this.available = true,
    this.lastChecked,
    this.error,
  });

  bool get isOnSale =>
      price != null && regularPrice != null && regularPrice! > price! + 0.009;

  double? get discountPercent =>
      isOnSale ? (1 - price! / regularPrice!) * 100 : null;

  Map<String, Object?> toMap() => {
        'id': id,
        'product_id': productId,
        'shop_id': shopId,
        'url': url,
        'price': price,
        'regular_price': regularPrice,
        'available': available ? 1 : 0,
        'last_checked': lastChecked?.millisecondsSinceEpoch,
        'error': error,
      };

  factory Offer.fromMap(Map<String, Object?> m) => Offer(
        id: m['id'] as int?,
        productId: m['product_id'] as int,
        shopId: m['shop_id'] as String,
        url: m['url'] as String,
        price: (m['price'] as num?)?.toDouble(),
        regularPrice: (m['regular_price'] as num?)?.toDouble(),
        available: (m['available'] as int? ?? 1) == 1,
        lastChecked: m['last_checked'] == null
            ? null
            : DateTime.fromMillisecondsSinceEpoch(m['last_checked'] as int),
        error: m['error'] as String?,
      );
}

/// Ein Messpunkt der Preishistorie.
class PricePoint {
  final int productId;
  final String shopId;
  final double price;
  final DateTime time;

  const PricePoint({
    required this.productId,
    required this.shopId,
    required this.price,
    required this.time,
  });

  Map<String, Object?> toMap() => {
        'product_id': productId,
        'shop_id': shopId,
        'price': price,
        'ts': time.millisecondsSinceEpoch,
      };

  factory PricePoint.fromMap(Map<String, Object?> m) => PricePoint(
        productId: m['product_id'] as int,
        shopId: m['shop_id'] as String,
        price: (m['price'] as num).toDouble(),
        time: DateTime.fromMillisecondsSinceEpoch(m['ts'] as int),
      );
}

/// Ergebnis beim Auslesen einer Produktseite.
class ScrapedProduct {
  final String url;
  final String? name;
  final String? imageUrl;
  final String? gtin;
  final double? price;
  final double? regularPrice;
  final bool available;

  const ScrapedProduct({
    required this.url,
    this.name,
    this.imageUrl,
    this.gtin,
    this.price,
    this.regularPrice,
    this.available = true,
  });

  @override
  String toString() =>
      'ScrapedProduct(name: $name, gtin: $gtin, price: $price, regular: $regularPrice, available: $available)';
}

/// Treffer einer Shop-Suche oder einer Aktionsseite.
class SearchHit {
  final String shopId;
  final String url;
  final String? name;
  final String? imageUrl;
  final double? price;
  final double? regularPrice;

  const SearchHit({
    required this.shopId,
    required this.url,
    this.name,
    this.imageUrl,
    this.price,
    this.regularPrice,
  });
}
