import 'package:flutter_test/flutter_test.dart';
import 'package:pocket_actions/services/monitor.dart';
import 'package:pocket_actions/services/scraper.dart';
import 'package:pocket_actions/shops.dart';

void main() {
  test('parsePrice', () {
    expect(parsePrice(749), 749);
    expect(parsePrice("1'299.90"), 1299.90);
    expect(parsePrice('CHF 1 299.–'), 1299);
    expect(parsePrice('12,50'), 12.5);
    expect(parsePrice('1.299,90'), 1299.9);
    expect(parsePrice(null), null);
    expect(parsePrice('gratis'), null);
  });

  test('JSON-LD in BuyAction/ProductGroup (MediaMarkt-Struktur)', () {
    const html = '''
<html><head><script type="application/ld+json">
{"@context":"https://schema.org/","@type":"BuyAction","object":{"@type":"ProductGroup",
"name":"APPLE iPhone 16 128 GB Black","gtin13":"0195949821899","image":["https://x/img.png"],
"offers":{"@type":"Offer","priceCurrency":"CHF","price":749,"availability":"https://schema.org/InStock",
"addOn":[{"@type":"Offer","price":49.95}],
"priceSpecification":[{"@type":"UnitPriceSpecification","priceType":"https://schema.org/StrikethroughPrice","price":829}]}}}
</script></head><body></body></html>''';
    final p = parseProductPage(html, 'https://www.mediamarkt.ch/de/product/_x-1.html');
    expect(p.name, 'APPLE iPhone 16 128 GB Black');
    expect(p.gtin, '0195949821899');
    expect(p.price, 749);
    expect(p.regularPrice, 829);
    expect(p.available, isTrue);
  });

  test('Meta-Fallback', () {
    const html = '<meta property="og:title" content="Kopfhörer | Galaxus">'
        '<meta property="product:price:amount" content="199.00">';
    final p = parseProductPage(html, 'https://www.galaxus.ch/de/s1/product/x-1');
    expect(p.name, 'Kopfhörer');
    expect(p.price, 199);
  });

  test('Produkt-Links auf Suchseiten erkennen', () {
    final mm = shopById('mediamarkt')!;
    const html = '<a href="/de/product/_apple-iphone-16-128-gb-black-dual-sim-2271188.html">'
        '<img alt="APPLE iPhone 16" src="/i.png"></a><a href="/de/category/x.html">x</a>';
    final hits = parseListingPage(html, mm);
    expect(hits.length, 1);
    expect(hits.first.name, 'APPLE iPhone 16');
  });

  test('Shop-Erkennung & URL aus geteiltem Text', () {
    expect(shopForUrl('https://www.brack.ch/apple-iphone-16-1797393')?.id, 'brack');
    expect(extractUrl('Schau mal: https://www.galaxus.ch/de/s1/product/x-123 cool'),
        'https://www.galaxus.ch/de/s1/product/x-123');
    expect(nameSimilarity('APPLE iPhone 16 128 GB Black', 'Apple iPhone 16 (128 GB, Black)'),
        greaterThan(0.8));
  });
}
