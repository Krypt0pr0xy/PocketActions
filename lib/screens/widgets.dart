import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../shops.dart';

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
        borderRadius: BorderRadius.circular(8),
      ),
      child: Icon(Icons.inventory_2_outlined, size: size * 0.5),
    );
    if (url == null || url!.isEmpty) return placeholder;
    return ClipRRect(
      borderRadius: BorderRadius.circular(8),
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
    final color = shop?.color ?? Colors.grey;
    return Container(
      padding: EdgeInsets.symmetric(horizontal: dense ? 6 : 8, vertical: dense ? 2 : 3),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: color.withValues(alpha: 0.5)),
      ),
      child: Text(
        shop?.name ?? shopId,
        style: TextStyle(
          fontSize: dense ? 11 : 12,
          fontWeight: FontWeight.w600,
          color: Theme.of(context).brightness == Brightness.dark
              ? Color.lerp(color, Colors.white, 0.55)
              : color,
        ),
      ),
    );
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
