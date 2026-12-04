import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../shops.dart';
import '../theme.dart';

class ProductImage extends StatelessWidget {
  const ProductImage(this.url, {super.key, this.size = 56});
  final String? url;
  final double size;

  @override
  Widget build(BuildContext context) {
    final placeholder = Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        color: Theme.of(context).colorScheme.surfaceContainerHighest,
        borderRadius: BorderRadius.circular(StyleSpec.of(context).radius.clamp(0, 8).toDouble()),
      ),
      child: Icon(Icons.inventory_2_outlined, size: size * 0.5),
    );
    if (url == null || url!.isEmpty) return placeholder;
    return ClipRRect(
      borderRadius: BorderRadius.circular(StyleSpec.of(context).radius.clamp(0, 8).toDouble()),
      child: Container(
        color: Colors.white,
        width: size,
        height: size,
        child: Image.network(
          url!,
          fit: BoxFit.contain,
          errorBuilder: (context, error, stack) => placeholder,
        ),
      ),
    );
  }
}

class ShopBadge extends StatelessWidget {
  const ShopBadge(this.shopId, {super.key, this.dense = false});
  final String shopId;
  final bool dense;

  @override
  Widget build(BuildContext context) {
    final shop = shopById(shopId);
    final name = shop?.name ?? shopId;
    final color = shop?.color ?? Colors.grey;
    final dark = Theme.of(context).brightness == Brightness.dark;
    final fg = dark ? Color.lerp(color, Colors.white, 0.55)! : color;
    final spec = StyleSpec.of(context);
    final fs = dense ? 11.0 : 12.0;
    final pad = EdgeInsets.symmetric(horizontal: dense ? 6 : 8, vertical: dense ? 2 : 3);
    switch (spec.tags) {
      case TagLook.solid:
        return Container(
          padding: pad,
          decoration: BoxDecoration(color: color, borderRadius: BorderRadius.circular(spec.radius)),
          child: Text(name.toUpperCase(),
              style: TextStyle(
                  fontSize: fs - 1, fontWeight: FontWeight.w900, letterSpacing: 0.4, color: Colors.white)),
        );
      case TagLook.text:
        return Padding(
          padding: const EdgeInsets.symmetric(vertical: 2),
          child: Text(name.toUpperCase(),
              style: TextStyle(
                  fontSize: fs - 1, fontWeight: FontWeight.bold, letterSpacing: 1.2, color: fg)),
        );
      case TagLook.bracket:
        return Text('[${name.toLowerCase()}]',
            style: TextStyle(fontSize: fs, fontFamily: 'monospace', color: fg));
      case TagLook.soft:
        return Container(
          padding: pad,
          decoration: BoxDecoration(
            color: color.withValues(alpha: 0.14),
            borderRadius: BorderRadius.circular(20),
          ),
          child: Text(name, style: TextStyle(fontSize: fs, fontWeight: FontWeight.w600, color: fg)),
        );
    }
  }
}

class SaleBadge extends StatelessWidget {
  const SaleBadge(this.text, {super.key});
  final String text;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
        decoration: BoxDecoration(
          color: const Color(0xFFE4002B),
          borderRadius: BorderRadius.circular(4),
        ),
        child: Text(text,
            style: const TextStyle(
                color: Colors.white, fontSize: 11, fontWeight: FontWeight.bold)),
      );
}

Future<void> openUrl(BuildContext context, String url) async {
  final ok = await launchUrl(Uri.parse(url), mode: LaunchMode.externalApplication);
  if (!ok && context.mounted) {
    ScaffoldMessenger.of(context)
        .showSnackBar(SnackBar(content: Text('Konnte $url nicht öffnen')));
  }
}

Color shopColor(String shopId) => shopById(shopId)?.color ?? Colors.grey;
