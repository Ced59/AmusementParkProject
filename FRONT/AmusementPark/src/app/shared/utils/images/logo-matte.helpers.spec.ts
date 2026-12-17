import { logoNeedsDarkMatte } from './logo-matte.helpers';

function pixelsOf(entries: readonly (readonly [number, number, number, number])[]): Uint8ClampedArray {
  return new Uint8ClampedArray(entries.flatMap((entry) => [...entry]));
}

describe('logoNeedsDarkMatte', () => {
  it('darkens the matte for a transparent light-ink logo (white/yellow wordmark)', () => {
    const pixels: Uint8ClampedArray = pixelsOf([
      [0, 0, 0, 0],
      [0, 0, 0, 0],
      [255, 255, 255, 255],
      [250, 210, 0, 255]
    ]);

    expect(logoNeedsDarkMatte(pixels)).toBeTrue();
  });

  it('keeps the cream matte for a transparent dark-ink logo', () => {
    const pixels: Uint8ClampedArray = pixelsOf([
      [0, 0, 0, 0],
      [0, 0, 0, 0],
      [20, 30, 25, 255],
      [200, 0, 40, 255]
    ]);

    expect(logoNeedsDarkMatte(pixels)).toBeFalse();
  });

  it('never reclassifies an opaque logo, even a light one', () => {
    const pixels: Uint8ClampedArray = pixelsOf([
      [255, 255, 255, 255],
      [255, 255, 255, 255],
      [250, 210, 0, 255],
      [255, 255, 255, 255]
    ]);

    expect(logoNeedsDarkMatte(pixels)).toBeFalse();
  });

  it('keeps the cream matte for empty or fully transparent pixels', () => {
    expect(logoNeedsDarkMatte(new Uint8ClampedArray(0))).toBeFalse();
    expect(logoNeedsDarkMatte(pixelsOf([[0, 0, 0, 0]]))).toBeFalse();
  });
});
