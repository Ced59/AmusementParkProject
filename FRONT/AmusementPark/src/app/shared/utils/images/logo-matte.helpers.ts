/**
 * Decides whether a transparent logo needs the dark matte instead of the
 * default cream one. Logos are authored either with dark ink (readable on
 * cream) or light ink (invisible on cream, e.g. white/yellow wordmarks).
 * Opaque logos cover the matte entirely and must never be reclassified:
 * their pixels are left exactly as authored.
 */
export function logoNeedsDarkMatte(pixels: Uint8ClampedArray): boolean {
  const pixelCount: number = Math.floor(pixels.length / 4);
  if (pixelCount === 0) {
    return false;
  }

  let transparentCount: number = 0;
  let inkWeight: number = 0;
  let inkLuminanceSum: number = 0;

  for (let index: number = 0; index < pixelCount; index += 1) {
    const offset: number = index * 4;
    const alpha: number = pixels[offset + 3] / 255;
    if (alpha < 0.05) {
      transparentCount += 1;
      continue;
    }

    const luminance: number =
      (0.2126 * pixels[offset] + 0.7152 * pixels[offset + 1] + 0.0722 * pixels[offset + 2]) / 255;
    inkWeight += alpha;
    inkLuminanceSum += alpha * luminance;
  }

  if (inkWeight === 0) {
    return false;
  }

  const transparentFraction: number = transparentCount / pixelCount;
  const inkLuminance: number = inkLuminanceSum / inkWeight;

  // Only a mostly transparent asset lets the matte show through, and only
  // light ink disappears on the cream matte.
  return transparentFraction > 0.25 && inkLuminance > 0.72;
}
