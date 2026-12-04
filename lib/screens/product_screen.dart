import 'dart:math' as math;

import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../models.dart';
import '../services/database.dart';
import '../services/monitor.dart';
import '../shops.dart';
import '../theme.dart';
import 'widgets.dart';

class ProductScreen extends StatefulWidget {
  const ProductScreen({super.key, required this.productId});
  final int productId;

  @override
  State<ProductScreen> createState() => _ProductScreenState();
}

enum _Range {
  week('7T', 7),
  month('30T', 30),
  quarter('90T', 90),
  year('1J', 365),
  all('Alle', null);

  const _Range(this.label, this.days);
  final String label;
  final int? days;
}

class _ProductScreenState extends State<ProductScreen> {
  final _db = AppDatabase.instance;
  final _monitor = PriceMonitor();
  Product? _product;
  List<Offer> _offers = [];
  List<PricePoint> _history = [];
  double? _lowest;
  _Range _range = _Range.quarter;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final p = await _db.product(widget.productId);
    if (p == null) {
      if (mounted) Navigator.of(context).pop();
      return;
    }
    final offers = await _db.offers(productId: p.id)
      ..sort((a, b) => (a.price ?? 1e12).compareTo(b.price ?? 1e12));
    final history = await _db.history(p.id!);
    final lowest = await _db.lowestEver(p.id!);
    if (!mounted) return;
    setState(() {
      _product = p;
      _offers = offers;
      _history = history;
      _lowest = lowest;
    });
  }

  Future<void> _withBusy(Future<void> Function() fn) async {
    setState(() => _busy = true);
    try {
      await fn();
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('$e')));
      }
    }
    await _load();
    if (mounted) setState(() => _busy = false);
  }

  Future<void> _refresh() => _withBusy(() async {
        final r = await _monitor.refreshProduct(_product!);
        if (mounted && r.failed > 0) {
          ScaffoldMessenger.of(context).showSnackBar(SnackBar(
              content: Text('${r.failed} von ${r.checked} Shops nicht erreichbar')));
        }
      });

  Future<void> _discover() => _withBusy(() async {
        final n = await _monitor.discoverOffers(_product!);
        if (mounted) {
          ScaffoldMessenger.of(context).showSnackBar(SnackBar(
              content: Text(n == 0
                  ? 'Keine weiteren Angebote gefunden'
                  : '$n weitere(s) Angebot(e) gefunden')));
        }
      });

  Future<void> _editTarget() async {
    final ctrl = TextEditingController(
        text: _product!.targetPrice?.toStringAsFixed(2) ?? '');
    final qtyCtrl = TextEditingController(text: '${_product!.quantity}');
    final res = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Wunschpreis & Menge'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(
            autofocus: true,
            controller: ctrl,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: const InputDecoration(
                labelText: 'Wunschpreis (CHF)',
                helperText: 'Meldung, sobald ein Shop darunter liegt',
                helperMaxLines: 2),
          ),
          TextField(
            controller: qtyCtrl,
            keyboardType: TextInputType.number,
            decoration: const InputDecoration(labelText: 'Menge'),
          ),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Abbrechen')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Speichern')),
        ],
      ),
    );
    if (res != true) return;
    final target = double.tryParse(ctrl.text.replaceAll(',', '.'));
    final qty = int.tryParse(qtyCtrl.text) ?? 1;
    await _db.updateProduct(_product!.copyWith(
        targetPrice: target, clearTarget: target == null, quantity: qty < 1 ? 1 : qty));
    _load();
  }

  Future<void> _delete() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Artikel entfernen?'),
        content: const Text('Der Artikel und seine Preishistorie werden gelöscht.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Abbrechen')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Entfernen')),
        ],
      ),
    );
    if (ok == true) {
      await _db.deleteProduct(widget.productId);
      if (mounted) Navigator.of(context).pop();
    }
  }

  @override
  Widget build(BuildContext context) {
    final p = _product;
    if (p == null) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    final best = PriceMonitor.bestOffer(_offers);
    final t = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Artikel'),
        actions: [
          IconButton(
              tooltip: 'Wunschpreis', onPressed: _editTarget, icon: const Icon(Icons.flag_outlined)),
          IconButton(
              tooltip: 'Entfernen', onPressed: _delete, icon: const Icon(Icons.delete_outline)),
        ],
        bottom: _busy
            ? const PreferredSize(
                preferredSize: Size.fromHeight(3), child: LinearProgressIndicator())
            : null,
      ),
      body: RefreshIndicator(
        onRefresh: _refresh,
        child: ListView(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 32),
          children: [
            Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
              ProductImage(p.imageUrl, size: 96),
              const SizedBox(width: 16),
              Expanded(
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(p.name, style: t.titleMedium),
                  if (p.gtin != null) Text('EAN ${p.gtin}', style: t.bodySmall),
                  const SizedBox(height: 8),
                  if (best != null) ...[
                    Text(chf.format(best.price!),
                        style: t.headlineSmall?.copyWith(fontWeight: FontWeight.bold)),
                    Row(children: [
                      const Text('bei '),
                      ShopBadge(best.shopId, dense: true),
                    ]),
                  ],
                ]),
              ),
            ]),
            const SizedBox(height: 12),
            Wrap(spacing: 8, runSpacing: 8, children: [
              if (_lowest != null) _stat('Tiefstpreis', chf.format(_lowest!)),
              if (p.targetPrice != null) _stat('Wunschpreis', chf.format(p.targetPrice!)),
              _stat('Messpunkte', '${_history.length}'),
            ]),
            const SizedBox(height: 20),
            Row(children: [
              Text('Preisverlauf', style: t.titleMedium),
              const Spacer(),
            ]),
            const SizedBox(height: 8),
            SegmentedButton<_Range>(
              showSelectedIcon: false,
              segments: [
                for (final r in _Range.values) ButtonSegment(value: r, label: Text(r.label)),
              ],
              selected: {_range},
              onSelectionChanged: (s) => setState(() => _range = s.first),
            ),
            const SizedBox(height: 12),
            SizedBox(height: 240, child: _chart()),
            const SizedBox(height: 8),
            _legend(),
            const SizedBox(height: 24),
            Row(children: [
              Text('Preisvergleich', style: t.titleMedium),
              const Spacer(),
              TextButton.icon(
                  onPressed: _busy ? null : _discover,
                  icon: const Icon(Icons.travel_explore, size: 18),
                  label: const Text('Mehr Shops')),
              IconButton(
                  tooltip: 'Jetzt prüfen',
                  onPressed: _busy ? null : _refresh,
                  icon: const Icon(Icons.refresh)),
            ]),
            for (final o in _offers) _offerTile(o, best),
            if (_offers.isEmpty) const Text('Noch keine Angebote.'),
          ],
        ),
      ),
    );
  }

  Widget _stat(String label, String value) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        decoration: BoxDecoration(
          color: Theme.of(context).colorScheme.surfaceContainerHighest,
          borderRadius: BorderRadius.circular(StyleSpec.of(context).radius.clamp(0, 12).toDouble()),
        ),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(label, style: Theme.of(context).textTheme.labelSmall),
          Text(value, style: const TextStyle(fontWeight: FontWeight.w600)),
        ]),
      );

  List<PricePoint> get _visibleHistory {
    final days = _range.days;
    if (days == null) return _history;
    final since = DateTime.now().subtract(Duration(days: days));
    // letzten Punkt vor dem Zeitraum mitnehmen, damit die Linie am Rand beginnt
    final result = <PricePoint>[];
    final before = <String, PricePoint>{};
    for (final h in _history) {
      if (h.time.isBefore(since)) {
        before[h.shopId] = h;
      } else {
        result.add(h);
      }
    }
    for (final b in before.values) {
      result.insert(0, PricePoint(productId: b.productId, shopId: b.shopId, price: b.price, time: since));
    }
    return result;
  }

  Widget _chart() {
    final dark = Theme.of(context).brightness == Brightness.dark;
    final scheme = Theme.of(context).colorScheme;
    final hist = _visibleHistory;
    if (hist.isEmpty) {
      return Center(
          child: Text('Noch keine Preisdaten – die Historie wächst mit jeder Prüfung.',
              textAlign: TextAlign.center, style: Theme.of(context).textTheme.bodySmall));
    }
    final byShop = <String, List<PricePoint>>{};
    for (final h in hist) {
      byShop.putIfAbsent(h.shopId, () => []).add(h);
    }
    final now = DateTime.now();
    final shopIds = allShops.map((s) => s.id).where(byShop.containsKey).toList();
    final bars = <LineChartBarData>[];
    for (final id in shopIds) {
      final pts = byShop[id]!..sort((a, b) => a.time.compareTo(b.time));
      final spots = [
        for (final pp in pts) FlSpot(pp.time.millisecondsSinceEpoch.toDouble(), pp.price),
      ];
      // aktuellen Preis bis "heute" weiterzeichnen
      final last = pts.last;
      if (now.difference(last.time).inMinutes > 1) {
        spots.add(FlSpot(now.millisecondsSinceEpoch.toDouble(), last.price));
      }
      bars.add(LineChartBarData(
        spots: spots,
        isStepLineChart: true,
        color: seriesColor(id, dark: dark),
        barWidth: 2,
        dotData: FlDotData(show: pts.length <= 2),
      ));
    }
    final target = _product?.targetPrice;
    final prices = [...hist.map((h) => h.price), if (target != null) target];
    var minY = prices.reduce((a, b) => a < b ? a : b);
    var maxY = prices.reduce((a, b) => a > b ? a : b);
    final pad = [(maxY - minY) * 0.12, maxY * 0.05, 1.0].reduce((a, b) => a > b ? a : b);
    final yInterval = _niceStep((maxY - minY + 2 * pad) / 3);
    minY = ((minY - pad) / yInterval).floorToDouble() * yInterval;
    if (minY < 0) minY = 0;
    maxY = ((maxY + pad) / yInterval).ceilToDouble() * yInterval;
    final maxX = now.millisecondsSinceEpoch.toDouble();
    var minX = hist.map((h) => h.time.millisecondsSinceEpoch).reduce((a, b) => a < b ? a : b).toDouble();
    if (maxX - minX < 3600000) minX = maxX - 86400000; // mind. 1 Tag anzeigen
    final spanDays = (maxX - minX) / 86400000;
    final dateFmt = DateFormat(
        spanDays > 200 ? 'MMM yy' : (spanDays < 2.5 ? 'HH:mm' : 'd.M.'), 'de_CH');
    final axisStyle = TextStyle(fontSize: 10, color: scheme.onSurfaceVariant);
    final xInterval = ((maxX - minX) / 4).clamp(3600000.0, double.infinity).toDouble();

    return LineChart(
      LineChartData(
        minX: minX,
        maxX: maxX,
        minY: minY,
        maxY: maxY,
        lineBarsData: bars,
        extraLinesData: ExtraLinesData(horizontalLines: [
          if (target != null)
            HorizontalLine(
              y: target,
              color: scheme.primary,
              strokeWidth: 1.5,
              dashArray: [6, 4],
              label: HorizontalLineLabel(
                show: true,
                alignment: Alignment.topLeft,
                style: TextStyle(fontSize: 10, color: scheme.primary),
                labelResolver: (_) => 'Wunschpreis',
              ),
            ),
        ]),
        borderData: FlBorderData(show: false),
        gridData: FlGridData(
          drawVerticalLine: false,
          horizontalInterval: yInterval,
          getDrawingHorizontalLine: (_) =>
              FlLine(color: scheme.outlineVariant.withValues(alpha: 0.5), strokeWidth: 1),
        ),
        titlesData: FlTitlesData(
          topTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
          rightTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
          leftTitles: AxisTitles(
            sideTitles: SideTitles(
              showTitles: true,
              reservedSize: 48,
              interval: yInterval,
              getTitlesWidget: (v, meta) {
                if (v == meta.min || v == meta.max) return const SizedBox.shrink();
                return Text(v.toStringAsFixed(yInterval >= 1 ? 0 : 2), style: axisStyle);
              },
            ),
          ),
          bottomTitles: AxisTitles(
            sideTitles: SideTitles(
              showTitles: true,
              reservedSize: 24,
              interval: xInterval,
              getTitlesWidget: (v, meta) {
                if (v == meta.max) return const SizedBox.shrink();
                return Padding(
                  padding: const EdgeInsets.only(top: 4),
                  child: Text(
                      dateFmt.format(DateTime.fromMillisecondsSinceEpoch(v.toInt())),
                      style: axisStyle),
                );
              },
            ),
          ),
        ),
        lineTouchData: LineTouchData(
          touchTooltipData: LineTouchTooltipData(
            getTooltipColor: (_) => scheme.inverseSurface,
            fitInsideHorizontally: true,
            fitInsideVertically: true,
            getTooltipItems: (spots) {
              final sorted = [...spots]..sort((a, b) => a.y.compareTo(b.y));
              return spots.map((s) {
                final first = identical(s, spots.first);
                final shop = shopById(shopIds[s.barIndex])?.name ?? '';
                final date = DateFormat('d. MMM yyyy', 'de_CH')
                    .format(DateTime.fromMillisecondsSinceEpoch(s.x.toInt()));
                final rank = sorted.indexOf(s);
                return LineTooltipItem(
                  '${first ? '$date\n' : ''}$shop  ${chf.format(s.y)}',
                  TextStyle(
                    color: scheme.onInverseSurface,
                    fontSize: 12,
                    fontWeight: rank == 0 ? FontWeight.bold : FontWeight.normal,
                  ),
                );
              }).toList();
            },
          ),
        ),
      ),
    );
  }

  Widget _legend() {
    final dark = Theme.of(context).brightness == Brightness.dark;
    final ids = _offers.map((o) => o.shopId).toSet();
    if (ids.length < 2) return const SizedBox.shrink();
    return Wrap(
      spacing: 14,
      runSpacing: 6,
      children: [
        for (final s in allShops.where((s) => ids.contains(s.id)))
          Row(mainAxisSize: MainAxisSize.min, children: [
            Container(
              width: 12,
              height: 3,
              decoration: BoxDecoration(
                  color: seriesColor(s.id, dark: dark),
                  borderRadius: BorderRadius.circular(2)),
            ),
            const SizedBox(width: 6),
            Text(s.name, style: Theme.of(context).textTheme.bodySmall),
          ]),
      ],
    );
  }

  Widget _offerTile(Offer o, Offer? best) {
    final t = Theme.of(context).textTheme;
    final isBest = best != null && o.shopId == best.shopId;
    final diff = (best?.price != null && o.price != null) ? o.price! - best!.price! : null;
    final checked = o.lastChecked == null
        ? 'nie geprüft'
        : 'geprüft ${DateFormat('d.M. HH:mm', 'de_CH').format(o.lastChecked!)}';
    return Card(
      margin: const EdgeInsets.symmetric(vertical: 4),
      shape: isBest
          ? RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(StyleSpec.of(context).radius),
              side: BorderSide(color: Theme.of(context).colorScheme.primary, width: 1.5))
          : null,
      child: ListTile(
        onTap: () => openUrl(context, o.url),
        title: Row(children: [
          ShopBadge(o.shopId),
          const SizedBox(width: 8),
          if (o.isOnSale) SaleBadge('-${o.discountPercent!.round()}%'),
          if (!o.available) ...[
            const SizedBox(width: 6),
            Text('nicht lieferbar', style: t.bodySmall?.copyWith(color: Colors.orange)),
          ],
        ]),
        subtitle: Text(o.error != null ? '⚠ ${o.error}' : checked, style: t.bodySmall),
        trailing: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          crossAxisAlignment: CrossAxisAlignment.end,
          children: [
            Text(o.price == null ? '–' : chf.format(o.price!),
                style: t.titleSmall?.copyWith(fontWeight: FontWeight.bold)),
            if (o.isOnSale)
              Text(chf.format(o.regularPrice!),
                  style: t.bodySmall?.copyWith(decoration: TextDecoration.lineThrough)),
            if (!isBest && diff != null && diff > 0.005)
              Text('+${chf.format(diff)}', style: t.bodySmall),
          ],
        ),
        onLongPress: () async {
          final ok = await showDialog<bool>(
            context: context,
            builder: (ctx) => AlertDialog(
              title: Text('${shopById(o.shopId)?.name} entfernen?'),
              content: const Text('Falscher Artikel gefunden? Das Angebot wird nicht mehr überwacht.'),
              actions: [
                TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Abbrechen')),
                FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Entfernen')),
              ],
            ),
          );
          if (ok == true) {
            await _db.deleteOffer(o.productId, o.shopId);
            _load();
          }
        },
      ),
    );
  }
}

/// "Schöne" Achsenschritte: 1, 2, 5 × 10^n.
double _niceStep(double raw) {
  if (raw <= 0) return 1;
  final exp = (math.log(raw) / math.ln10).floorToDouble();
  final base = math.pow(10, exp).toDouble();
  final f = raw / base;
  final nice = f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10;
  return nice * base;
}
