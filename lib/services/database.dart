import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';

import '../models.dart';

/// Lokale SQLite-Datenbank: Warenkorb, Angebote je Shop und Preishistorie.
class AppDatabase {
  AppDatabase._();
  static final AppDatabase instance = AppDatabase._();

  Database? _db;

  Future<Database> get db async => _db ??= await _open();

  Future<Database> _open() async {
    final path = p.join(await getDatabasesPath(), 'pocket_actions.db');
    return openDatabase(
      path,
      version: 1,
      onConfigure: (db) => db.execute('PRAGMA foreign_keys = ON'),
      onCreate: (db, _) async {
        await db.execute('''
          CREATE TABLE products(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL,
            image_url TEXT,
            gtin TEXT,
            target_price REAL,
            quantity INTEGER NOT NULL DEFAULT 1,
            created_at INTEGER NOT NULL
          )''');
        await db.execute('''
          CREATE TABLE offers(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            product_id INTEGER NOT NULL REFERENCES products(id) ON DELETE CASCADE,
            shop_id TEXT NOT NULL,
            url TEXT NOT NULL,
            price REAL,
            regular_price REAL,
            available INTEGER NOT NULL DEFAULT 1,
            last_checked INTEGER,
            error TEXT,
            UNIQUE(product_id, shop_id)
          )''');
        await db.execute('''
          CREATE TABLE price_history(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            product_id INTEGER NOT NULL REFERENCES products(id) ON DELETE CASCADE,
            shop_id TEXT NOT NULL,
            price REAL NOT NULL,
            ts INTEGER NOT NULL
          )''');
        await db.execute(
            'CREATE INDEX idx_hist ON price_history(product_id, shop_id, ts)');
      },
    );
  }

  // ---- Produkte ----------------------------------------------------------

  Future<List<Product>> products() async {
    final rows = await (await db).query('products', orderBy: 'created_at DESC');
    return rows.map(Product.fromMap).toList();
  }

  Future<Product?> product(int id) async {
    final rows =
        await (await db).query('products', where: 'id = ?', whereArgs: [id]);
    return rows.isEmpty ? null : Product.fromMap(rows.first);
  }

  Future<Product?> productByGtin(String gtin) async {
    final rows = await (await db)
        .query('products', where: 'gtin = ?', whereArgs: [gtin], limit: 1);
    return rows.isEmpty ? null : Product.fromMap(rows.first);
  }

  Future<int> insertProduct(Product prod) async {
    final m = prod.toMap()..remove('id');
    return (await db).insert('products', m);
  }

  Future<void> updateProduct(Product prod) async {
    await (await db).update('products', prod.toMap(),
        where: 'id = ?', whereArgs: [prod.id]);
  }

  Future<void> deleteProduct(int id) async {
    final d = await db;
    await d.delete('price_history', where: 'product_id = ?', whereArgs: [id]);
    await d.delete('offers', where: 'product_id = ?', whereArgs: [id]);
    await d.delete('products', where: 'id = ?', whereArgs: [id]);
  }

  // ---- Angebote ----------------------------------------------------------

  Future<List<Offer>> offers({int? productId}) async {
    final rows = await (await db).query('offers',
        where: productId == null ? null : 'product_id = ?',
        whereArgs: productId == null ? null : [productId]);
    return rows.map(Offer.fromMap).toList();
  }

  Future<void> upsertOffer(Offer o) async {
    final m = o.toMap()..remove('id');
    await (await db)
        .insert('offers', m, conflictAlgorithm: ConflictAlgorithm.replace);
  }

  Future<void> deleteOffer(int productId, String shopId) async {
    await (await db).delete('offers',
        where: 'product_id = ? AND shop_id = ?', whereArgs: [productId, shopId]);
  }

  // ---- Preishistorie -----------------------------------------------------

  Future<void> addPricePoint(PricePoint pp) async {
    await (await db).insert('price_history', pp.toMap());
  }

  Future<PricePoint?> lastPricePoint(int productId, String shopId) async {
    final rows = await (await db).query('price_history',
        where: 'product_id = ? AND shop_id = ?',
        whereArgs: [productId, shopId],
        orderBy: 'ts DESC',
        limit: 1);
    return rows.isEmpty ? null : PricePoint.fromMap(rows.first);
  }

  Future<List<PricePoint>> history(int productId, {DateTime? since}) async {
    final rows = await (await db).query('price_history',
        where: since == null ? 'product_id = ?' : 'product_id = ? AND ts >= ?',
        whereArgs: since == null
            ? [productId]
            : [productId, since.millisecondsSinceEpoch],
        orderBy: 'ts ASC');
    return rows.map(PricePoint.fromMap).toList();
  }

  /// Tiefster je gemessener Preis (über alle Shops).
  Future<double?> lowestEver(int productId) async {
    final rows = await (await db).rawQuery(
        'SELECT MIN(price) AS p FROM price_history WHERE product_id = ?',
        [productId]);
    return (rows.first['p'] as num?)?.toDouble();
  }

  Future<void> clearAll() async {
    final d = await db;
    await d.delete('price_history');
    await d.delete('offers');
    await d.delete('products');
  }
}
