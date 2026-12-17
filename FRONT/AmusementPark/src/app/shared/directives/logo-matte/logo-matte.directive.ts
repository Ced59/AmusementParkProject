import { AfterViewInit, Directive, ElementRef, OnDestroy, Renderer2, inject } from '@angular/core';

import { logoNeedsDarkMatte } from '@shared/utils/images/logo-matte.helpers';

/**
 * Keeps transparent light-ink logos readable: once the logo image inside
 * the host has loaded, its pixels are sampled and the host switches to the
 * dark matte only when the ink would disappear on the default cream matte.
 * Dark-ink and opaque logos keep the cream matte, untouched.
 */
@Directive({
  selector: '[appLogoMatte]',
  standalone: true
})
export class LogoMatteDirective implements AfterViewInit, OnDestroy {
  private static readonly SampleSize: number = 48;
  private static readonly DarkMatteClass: string = 'logo-matte--dark';

  private readonly elementRef: ElementRef<HTMLElement> = inject(ElementRef<HTMLElement>);
  private readonly renderer: Renderer2 = inject(Renderer2);
  private observer: MutationObserver | null = null;
  private sampledImage: HTMLImageElement | null = null;

  ngAfterViewInit(): void {
    this.observeImages();
    this.sampleCurrentImage();
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
    this.observer = null;
  }

  private observeImages(): void {
    if (typeof MutationObserver === 'undefined') {
      return;
    }

    this.observer = new MutationObserver(() => this.sampleCurrentImage());
    this.observer.observe(this.elementRef.nativeElement, { childList: true, subtree: true });
  }

  private sampleCurrentImage(): void {
    const image: HTMLImageElement | null = this.elementRef.nativeElement.querySelector('img');
    if (!image || image === this.sampledImage) {
      return;
    }

    if (image.complete && image.naturalWidth > 0) {
      this.applyMatte(image);
      return;
    }

    image.addEventListener('load', () => this.applyMatte(image), { once: true });
  }

  private applyMatte(image: HTMLImageElement): void {
    this.sampledImage = image;
    const needsDarkMatte: boolean = this.readNeedsDarkMatte(image);
    if (needsDarkMatte) {
      this.renderer.addClass(this.elementRef.nativeElement, LogoMatteDirective.DarkMatteClass);
    } else {
      this.renderer.removeClass(this.elementRef.nativeElement, LogoMatteDirective.DarkMatteClass);
    }
  }

  private readNeedsDarkMatte(image: HTMLImageElement): boolean {
    try {
      const canvas: HTMLCanvasElement = document.createElement('canvas');
      canvas.width = LogoMatteDirective.SampleSize;
      canvas.height = LogoMatteDirective.SampleSize;
      const context: CanvasRenderingContext2D | null = canvas.getContext('2d', { willReadFrequently: true });
      if (!context) {
        return false;
      }

      context.clearRect(0, 0, canvas.width, canvas.height);
      context.drawImage(image, 0, 0, canvas.width, canvas.height);
      const pixels: Uint8ClampedArray = context.getImageData(0, 0, canvas.width, canvas.height).data;
      return logoNeedsDarkMatte(pixels);
    } catch {
      // Cross-origin or undecodable image: keep the default cream matte.
      return false;
    }
  }
}
