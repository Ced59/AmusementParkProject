import { AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, EventEmitter, Inject, Input, NgZone, OnChanges, OnDestroy, Output, PLATFORM_ID, SimpleChanges, ViewChild, ViewEncapsulation } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { Router } from '@angular/router';
import { MapMarker } from '@app/models/map/map-marker';
import { createLeafletMarkerClusterIcon, createLeafletMarkerIcon, createLeafletPopupLayoutOptions } from '@ui/maps/leaflet';
import { MapMarkerPopupContentService } from '@shared/services/maps/map-marker-popup-content.service';
import { createLeafletMapDisposer } from '@shared/utils/maps/leaflet-map-disposer';
import type { LeafletEvent, LeafletMouseEvent, MapOptions, Marker as LeafletMarker, TileLayerOptions } from 'leaflet';
import { buildMarkerClusters, MarkerCluster, MarkerClusterPoint } from './leaflet-marker-cluster.builder';

type LeafletNamespace = typeof import('leaflet');
type LeafletModule = LeafletNamespace & { readonly default?: LeafletNamespace };
interface MapSizeRefreshOptions {
  readonly redrawTiles?: boolean;
  readonly updateViewport?: boolean;
}

@Component({
  selector: 'app-leaflet-map',
  templateUrl: './leaflet-map.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  encapsulation: ViewEncapsulation.None,
  styleUrls: ['./leaflet-map.component.scss']
})
export class LeafletMapComponent implements AfterViewInit, OnChanges, OnDestroy {

  private static readonly ClusterActivationMarkerCount = 80;
  private static readonly ClusterDisableZoom = 15;
  private static readonly ClusterFocusZoom = 14;
  private static readonly ViewportPaddingRatio = 0.35;
  private static readonly ReducedMobileTileMaxViewportWidth = 768;
  private static readonly SingleWorldZoomSnap = 0.25;
  private static readonly SingleWorldTileSizePx = 256;
  private static readonly SingleWorldMaxLatitude = 85.05112878;

  private resizeObserver: ResizeObserver | null = null;
  private viewportUpdateTimeoutId: number | null = null;
  private viewportStabilizationTimeoutId: number | null = null;
  private markerRefreshTimeoutId: number | null = null;
  private mapSizeRefreshTimeoutIds: number[] = [];
  private pendingPopupMarkerId: string | null = null;
  private destroyed = false;
  private disposeMap: (() => void) | null = null;

  @ViewChild('mapContainer', { static: true }) mapContainer!: ElementRef<HTMLDivElement>;

  /** Centre initial [lat, lng] */
  @Input() center: readonly [number, number] = [0, 0];

  /** Zoom initial */
  @Input() zoom = 2;

  /** Marqueurs à afficher */
  @Input() markers: readonly MapMarker[] = [];

  /** Centre automatiquement la carte sur l'ensemble des marqueurs. */
  @Input() fitBounds = false;

  /** Zoom maximal utilisé lorsqu'une carte est ajustée sur plusieurs marqueurs. */
  @Input() fitBoundsMaxZoom = 8;

  /** Zoom minimal conservé après ajustement sur plusieurs marqueurs. */
  @Input() fitBoundsMinZoom: number | null = null;

  /**
   * Stabilizes dense maps whose marker set changes while the map is visible.
   * This keeps viewport-dependent marker rendering in sync with programmatic bounds changes.
   */
  @Input() stabilizeDynamicMarkerViewport = false;

  /**
   * World-scale maps only: a single copy of the world, never repeated
   * horizontally, with a minimum zoom derived from the container width so
   * the world always covers the viewport. Local maps leave this off and
   * keep the default Leaflet behaviour untouched.
   */
  @Input() singleWorld = false;

  /** Marqueur à centrer et ouvrir, utile pour synchroniser une liste de résultats avec la carte. */
  @Input() selectedMarkerId: string | null = null;

  /**
   * Si true :
   *  - permet d’ajouter/déplacer un unique marker (0 ou 1)
   */
  @Input() editable = false;

  /** Emis lorsqu’une position est ajoutée/mise à jour via la carte */
  @Output() positionChange = new EventEmitter<{ lat: number; lng: number }>();

  /** Emis lorsqu’un marker est cliqué (utile pour d’autres écrans) */
  @Output() markerClick = new EventEmitter<MapMarker>();

  // Leaflet chargé dynamiquement
  private L: LeafletNamespace | null = null;
  private map: import('leaflet').Map | null = null;
  private tileLayer: import('leaflet').TileLayer | null = null;
  private markerLayer: import('leaflet').LayerGroup | null = null;
  private leafletMarkers: Map<string, import('leaflet').Marker> = new Map();

  private readonly isBrowser: boolean;
  private readonly viewportChangeListener = (): void => {
    this.refreshMapSize(this.shouldRedrawTilesAfterMapSizeChange());
  };

  constructor(
    @Inject(PLATFORM_ID) platformId: Object,
    private readonly router: Router,
    private readonly ngZone: NgZone,
    private readonly mapMarkerPopupContentService: MapMarkerPopupContentService
  ) {
    this.isBrowser = isPlatformBrowser(platformId);
  }

  async ngAfterViewInit(): Promise<void> {
    if (!this.isBrowser || this.destroyed) {
      return;
    }

    try {
      const leafletModule: LeafletModule = await import('leaflet') as LeafletModule;
      if (this.destroyed) {
        return;
      }
      this.L = this.resolveLeafletNamespace(leafletModule);

      await new Promise<void>((resolve: () => void): void => {
        window.setTimeout(resolve, 0);
      });

      if (this.destroyed) {
        return;
      }

      this.configureDefaultMarkerIcon();
      this.initMap();
      this.scheduleMapSizeStabilization();
    } catch (error: unknown) {
      console.error('Unable to initialize Leaflet map:', error);
    }
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!this.isBrowser || !this.L || !this.map) {
      return;
    }

    const markersChanged: boolean = Boolean(changes['markers']);
    const selectedMarkerChanged: boolean = Boolean(changes['selectedMarkerId']);
    const fitBoundsChanged: boolean = Boolean(changes['fitBounds']);
    const centerChanged: boolean = Boolean(changes['center'] && !changes['center'].firstChange);
    const zoomChanged: boolean = Boolean(changes['zoom'] && !changes['zoom'].firstChange);
    const shouldDelayMarkerRefresh: boolean = markersChanged && this.shouldDelayMarkerRefreshUntilViewport();

    if (markersChanged && shouldDelayMarkerRefresh) {
      this.clearRenderedMarkers();
    }

    if (markersChanged && !shouldDelayMarkerRefresh) {
      this.refreshMarkers();
    }

    if (markersChanged || selectedMarkerChanged || fitBoundsChanged) {
      this.scheduleViewportUpdate();
      return;
    }

    if (centerChanged || zoomChanged) {
      this.applyDefaultViewport();
      this.refreshMapSize();
    }
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.clearViewportUpdateTimers();
    this.clearMarkerRefreshTimer();
    this.clearMapSizeRefreshTimers();
    this.unbindViewportChangeListeners();

    if (this.resizeObserver) {
      this.resizeObserver.disconnect();
      this.resizeObserver = null;
    }

    if (this.map) {
      const map: import('leaflet').Map = this.map;
      this.map = null;
      if (this.disposeMap) {
        this.disposeMap();
      } else {
        map.remove();
      }
      this.disposeMap = null;
    }

    this.tileLayer = null;
  }

  public refreshMapSize(redrawTiles: boolean = false): void {
    if (!this.map) {
      return;
    }

    this.scheduleMapSizeRefresh(50, { redrawTiles });
  }

  private resolveLeafletNamespace(leafletModule: LeafletModule): LeafletNamespace {
    const resolvedNamespace: LeafletNamespace = leafletModule.default ?? leafletModule;

    if (typeof resolvedNamespace.icon !== 'function' || typeof resolvedNamespace.map !== 'function') {
      throw new Error('Leaflet browser namespace could not be resolved.');
    }

    return resolvedNamespace;
  }

  private configureDefaultMarkerIcon(): void {
    if (!this.L) {
      return;
    }

    const iconDefault: import('leaflet').Icon = this.L.icon({
      iconRetinaUrl: 'assets/leaflet/marker-icon-2x.png',
      iconUrl: 'assets/leaflet/marker-icon.png',
      shadowUrl: 'assets/leaflet/marker-shadow.png',
      iconSize: [25, 41],
      iconAnchor: [12, 41],
      shadowSize: [41, 41]
    });

    this.L.Marker.prototype.options.icon = iconDefault;
  }

  private scheduleMapSizeStabilization(): void {
    if (!this.map) {
      return;
    }

    const shouldRedrawTiles: boolean = this.shouldRedrawTilesAfterMapSizeChange();
    const stabilizationDelays: number[] = shouldRedrawTiles
      ? [50, 160, 360, 800, 1400]
      : [50, 250];

    for (const delayMs of stabilizationDelays) {
      this.scheduleMapSizeRefresh(delayMs, {
        redrawTiles: shouldRedrawTiles,
        updateViewport: true
      });
    }
  }

  private initMap(): void {
    if (!this.L || !this.mapContainer) {
      return;
    }

    this.map = this.L.map(this.mapContainer.nativeElement, this.buildMapOptions());
    this.disposeMap = createLeafletMapDisposer(this.map);

    this.tileLayer = this.L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', this.buildTileLayerOptions()).addTo(this.map);

    this.markerLayer = this.L.layerGroup().addTo(this.map);

    if (!this.shouldDelayMarkerRefreshUntilViewport()) {
      this.refreshMarkers();
    }

    this.scheduleViewportUpdate();
    this.bindViewportChangeListeners();

    if (typeof ResizeObserver !== 'undefined') {
      this.resizeObserver = new ResizeObserver((): void => {
        this.refreshMapSize(this.shouldRedrawTilesAfterMapSizeChange());
      });
      this.resizeObserver.observe(this.mapContainer.nativeElement);
    }

    this.ngZone.runOutsideAngular((): void => {
      this.map?.on('moveend zoomend', () => this.handleMapViewportChange());
      this.map?.on('popupopen', () => this.bindInternalPopupNavigationLinks());
      this.map?.on('popupclose', () => this.handlePopupClose());
    });

    if (this.editable) {
      this.map.on('click', (event: LeafletMouseEvent) => this.handleMapClick(event));
    }
  }

  private buildTileLayerOptions(): TileLayerOptions {
    const options: TileLayerOptions = {
      maxZoom: 19,
      attribution: '&copy; OpenStreetMap contributors',
      detectRetina: false,
      keepBuffer: this.resolveTileKeepBuffer(),
      updateWhenIdle: true,
      updateWhenZooming: false
    };

    if (this.shouldUseReducedMobileTileRequests()) {
      options.tileSize = 512;
      options.zoomOffset = -1;
    }

    if (this.singleWorld) {
      options.noWrap = true;
    }

    return options;
  }

  private buildMapOptions(): MapOptions {
    const options: MapOptions = {
      center: this.toMutableLatLng(this.center),
      zoom: this.zoom
    };

    if (this.singleWorld) {
      const minZoom: number = this.resolveSingleWorldMinZoom(this.mapContainer.nativeElement.clientWidth);
      options.minZoom = minZoom;
      options.zoom = Math.max(this.zoom, minZoom);
      options.zoomSnap = LeafletMapComponent.SingleWorldZoomSnap;
      options.maxBounds = [
        [-LeafletMapComponent.SingleWorldMaxLatitude, -180],
        [LeafletMapComponent.SingleWorldMaxLatitude, 180]
      ];
      options.maxBoundsViscosity = 1;
      options.worldCopyJump = false;
    }

    return options;
  }

  /**
   * Smallest snapped zoom whose world width (256 * 2^zoom px) still covers
   * the container, so no repeated copy and no empty band can appear.
   */
  private resolveSingleWorldMinZoom(containerWidthPx: number): number {
    if (!Number.isFinite(containerWidthPx) || containerWidthPx <= LeafletMapComponent.SingleWorldTileSizePx) {
      return 0;
    }

    const exactZoom: number = Math.log2(containerWidthPx / LeafletMapComponent.SingleWorldTileSizePx);
    return Math.ceil(exactZoom / LeafletMapComponent.SingleWorldZoomSnap) * LeafletMapComponent.SingleWorldZoomSnap;
  }

  private refreshSingleWorldMinZoom(): void {
    if (!this.singleWorld || !this.map) {
      return;
    }

    this.map.setMinZoom(this.resolveSingleWorldMinZoom(this.mapContainer.nativeElement.clientWidth));
  }

  private shouldUseReducedMobileTileRequests(): boolean {
    if (!this.isBrowser || typeof window === 'undefined') {
      return false;
    }

    return !this.stabilizeDynamicMarkerViewport
      && window.innerWidth <= LeafletMapComponent.ReducedMobileTileMaxViewportWidth;
  }

  private resolveTileKeepBuffer(): number {
    return this.stabilizeDynamicMarkerViewport ? 2 : 0;
  }

  private shouldRedrawTilesAfterMapSizeChange(): boolean {
    return this.stabilizeDynamicMarkerViewport || this.shouldUseReducedMobileTileRequests();
  }

  private shouldDelayMarkerRefreshUntilViewport(): boolean {
    return this.stabilizeDynamicMarkerViewport && this.fitBounds;
  }

  private scheduleViewportUpdate(): void {
    if (!this.map) {
      return;
    }

    this.clearViewportUpdateTimers();

    this.viewportUpdateTimeoutId = window.setTimeout((): void => {
      this.viewportUpdateTimeoutId = null;
      this.applyMarkerViewportUpdateCycle();

      this.viewportStabilizationTimeoutId = window.setTimeout((): void => {
        this.viewportStabilizationTimeoutId = null;
        this.applyMarkerViewportUpdateCycle();
      }, 120);
    }, 0);
  }

  private applyMarkerViewportUpdateCycle(): void {
    this.applyMarkerViewport();
    this.refreshMarkersAfterViewportUpdate();
    this.redrawTilesAfterViewportUpdate();
  }

  private refreshMarkersAfterViewportUpdate(): void {
    if (!this.stabilizeDynamicMarkerViewport) {
      return;
    }

    this.refreshMarkers();
  }

  private redrawTilesAfterViewportUpdate(): void {
    if (!this.stabilizeDynamicMarkerViewport) {
      return;
    }

    this.redrawTiles();
  }

  /**
   * Leaflet's GridLayer.redraw() adopts the raw map zoom as tile zoom, so at
   * a fractional zoom (single-world minimum, e.g. 2.5) it requests invalid
   * tiles such as /2.5/x/y.png and the background stays grey. The normal
   * viewreset/moveend path rounds the tile zoom correctly, so skipping the
   * redraw at fractional zooms keeps the valid tiles already loaded.
   */
  private redrawTiles(): void {
    if (!this.map || !this.tileLayer || !Number.isInteger(this.map.getZoom())) {
      return;
    }

    this.tileLayer.redraw();
  }

  private clearViewportUpdateTimers(): void {
    if (this.viewportUpdateTimeoutId !== null) {
      window.clearTimeout(this.viewportUpdateTimeoutId);
      this.viewportUpdateTimeoutId = null;
    }

    if (this.viewportStabilizationTimeoutId !== null) {
      window.clearTimeout(this.viewportStabilizationTimeoutId);
      this.viewportStabilizationTimeoutId = null;
    }
  }

  private scheduleMarkerRefresh(delayMs: number = 0): void {
    if (!this.map || !this.markerLayer) {
      return;
    }

    this.clearMarkerRefreshTimer();

    this.markerRefreshTimeoutId = window.setTimeout((): void => {
      this.markerRefreshTimeoutId = null;
      this.refreshMarkers();
    }, delayMs);
  }

  private clearMarkerRefreshTimer(): void {
    if (this.markerRefreshTimeoutId !== null) {
      window.clearTimeout(this.markerRefreshTimeoutId);
      this.markerRefreshTimeoutId = null;
    }
  }

  private scheduleMapSizeRefresh(delayMs: number, options: MapSizeRefreshOptions = {}): void {
    if (!this.map) {
      return;
    }

    const timeoutId: number = window.setTimeout((): void => {
      this.mapSizeRefreshTimeoutIds = this.mapSizeRefreshTimeoutIds.filter((candidateId: number): boolean => candidateId !== timeoutId);

      if (!this.map) {
        return;
      }

      this.map.invalidateSize({ pan: false, debounceMoveend: true });
      this.refreshSingleWorldMinZoom();

      if (options.updateViewport === true) {
        this.applyMarkerViewport();
        this.refreshMarkersAfterViewportUpdate();
      }

      if (options.redrawTiles === true) {
        this.redrawTiles();
      }

      this.refreshOpenPopupLayout();
    }, delayMs);

    this.mapSizeRefreshTimeoutIds.push(timeoutId);
  }

  private clearMapSizeRefreshTimers(): void {
    for (const timeoutId of this.mapSizeRefreshTimeoutIds) {
      window.clearTimeout(timeoutId);
    }

    this.mapSizeRefreshTimeoutIds = [];
  }

  private refreshOpenPopupLayout(): void {
    let updated: boolean = false;
    let focusedHref: string | null = null;
    for (const marker of this.leafletMarkers.values()) {
      const popup: import('leaflet').Popup | undefined = marker.getPopup();
      if (popup?.isOpen()) {
        if (!updated) {
          const activeElement: Element | null = this.mapContainer.nativeElement.ownerDocument.activeElement;
          if (activeElement instanceof HTMLAnchorElement
            && this.mapContainer.nativeElement.contains(activeElement)
            && activeElement.closest('.leaflet-popup-content')) {
            focusedHref = activeElement.getAttribute('href');
          }
        }
        popup.update();
        updated = true;
      }
    }
    if (updated) {
      this.bindInternalPopupNavigationLinks();
      if (focusedHref) {
        Array.from(this.mapContainer.nativeElement.querySelectorAll<HTMLAnchorElement>('.leaflet-popup-content a[href]'))
          .find((link: HTMLAnchorElement): boolean => link.getAttribute('href') === focusedHref)?.focus();
      }
    }
  }

  private bindViewportChangeListeners(): void {
    if (typeof window === 'undefined') {
      return;
    }

    window.addEventListener('resize', this.viewportChangeListener, { passive: true });
    window.addEventListener('orientationchange', this.viewportChangeListener, { passive: true });

    const visualViewport: VisualViewport | null = window.visualViewport ?? null;

    if (visualViewport) {
      visualViewport.addEventListener('resize', this.viewportChangeListener, { passive: true });
    }
  }

  private unbindViewportChangeListeners(): void {
    if (typeof window === 'undefined') {
      return;
    }

    window.removeEventListener('resize', this.viewportChangeListener);
    window.removeEventListener('orientationchange', this.viewportChangeListener);

    const visualViewport: VisualViewport | null = window.visualViewport ?? null;

    if (visualViewport) {
      visualViewport.removeEventListener('resize', this.viewportChangeListener);
    }
  }

  private applyMarkerViewport(): void {
    if (!this.map) {
      return;
    }

    this.map.invalidateSize();
    this.refreshSingleWorldMinZoom();

    if (this.focusSelectedMarker()) {
      return;
    }

    if (this.fitMapToMarkersIfNeeded()) {
      return;
    }

    this.applyDefaultViewport();
  }

  private applyDefaultViewport(): void {
    if (!this.map) {
      return;
    }

    if (this.fitBounds && this.hasAnyUsableMarker()) {
      this.scheduleViewportUpdate();
      return;
    }

    this.map.setView(this.toMutableLatLng(this.center), this.zoom);
  }

  private refreshMarkers(): void {
    if (!this.L || !this.map || !this.markerLayer) {
      return;
    }

    this.clearRenderedMarkers();

    const renderableMarkers: MapMarker[] = this.getRenderableMarkers();

    if (!this.shouldClusterMarkers()) {
      for (const marker of renderableMarkers) {
        this.addSingleMarker(marker);
      }

      this.openPendingSelectedMarkerPopup();
      return;
    }

    const clusters: MarkerCluster[] = buildMarkerClusters(this.toClusterPoints(renderableMarkers), {
      radiusPx: this.resolveClusterRadiusPx(),
      selectedMarkerId: this.selectedMarkerId
    });

    for (const cluster of clusters) {
      if (cluster.count === 1) {
        this.addSingleMarker(cluster.markers[0]);
        continue;
      }

      this.addClusterMarker(cluster);
    }

    this.openPendingSelectedMarkerPopup();
  }

  private clearRenderedMarkers(): void {
    this.markerLayer?.clearLayers();
    this.leafletMarkers.clear();
  }

  private handleMapViewportChange(): void {
    if (this.hasOpenMarkerPopup()) {
      // The marker rebuild stays suspended while a popup is open, but
      // the move that just ended (for example the animated setView of
      // a marker selection) may have left the popup extending past
      // the container edge, its top clipped. Reflow the open popup
      // through the public Leaflet update: it re-runs the auto-pan
      // with the existing layout padding so the whole popup — park
      // name and type line included — fits inside the map again,
      // without changing the zoom or the marker data.
      this.refreshOpenPopupLayout();
      return;
    }

    if (!this.shouldRefreshMarkersAfterMapViewportChange()) {
      return;
    }

    this.scheduleMarkerRefresh(40);
  }

  /**
   * Opening a popup auto-pans the map and selecting a marker animates a
   * setView; both end in a moveend whose marker rebuild would destroy the
   * popup that was just opened. While a popup is open the viewport rebuild
   * is suspended, and this close handler runs the deferred rebuild once no
   * popup remains open (a marker-to-marker click opens the next popup
   * first, which correctly cancels the catch-up).
   */
  private handlePopupClose(): void {
    if (!this.shouldRefreshMarkersAfterMapViewportChange()) {
      return;
    }

    this.scheduleMarkerRefreshAfterPopupClose();
  }

  private scheduleMarkerRefreshAfterPopupClose(): void {
    if (!this.map || !this.markerLayer) {
      return;
    }

    this.clearMarkerRefreshTimer();

    this.markerRefreshTimeoutId = window.setTimeout((): void => {
      this.markerRefreshTimeoutId = null;

      if (this.hasOpenMarkerPopup()) {
        return;
      }

      this.refreshMarkers();
    }, 40);
  }

  private hasOpenMarkerPopup(): boolean {
    for (const marker of this.leafletMarkers.values()) {
      if (marker.getPopup()?.isOpen()) {
        return true;
      }
    }

    return false;
  }

  private shouldRefreshMarkersAfterMapViewportChange(): boolean {
    return this.stabilizeDynamicMarkerViewport || this.shouldClusterMarkers();
  }

  private getRenderableMarkers(): MapMarker[] {
    if (!this.map || this.editable || !this.shouldClusterMarkers()) {
      return this.markers.filter((marker: MapMarker): boolean => this.hasUsableCoordinates(marker));
    }

    const paddedBounds: import('leaflet').LatLngBounds = this.map.getBounds().pad(LeafletMapComponent.ViewportPaddingRatio);
    const renderableMarkers: MapMarker[] = [];
    const selectedMarker: MapMarker | undefined = this.selectedMarkerId
      ? this.markers.find((marker: MapMarker): boolean => marker.id === this.selectedMarkerId)
      : undefined;

    for (const marker of this.markers) {
      if (!this.hasUsableCoordinates(marker)) {
        continue;
      }

      if (paddedBounds.contains([marker.lat, marker.lng])) {
        renderableMarkers.push(marker);
      }
    }

    if (selectedMarker && this.hasUsableCoordinates(selectedMarker) && !renderableMarkers.some((marker: MapMarker): boolean => marker.id === selectedMarker.id)) {
      renderableMarkers.push(selectedMarker);
    }

    return renderableMarkers;
  }

  private shouldClusterMarkers(): boolean {
    return !this.editable
      && this.markers.length >= LeafletMapComponent.ClusterActivationMarkerCount
      && this.getCurrentZoom() < LeafletMapComponent.ClusterDisableZoom;
  }

  private toClusterPoints(markers: MapMarker[]): MarkerClusterPoint[] {
    if (!this.map) {
      return [];
    }

    return markers.map((marker: MapMarker): MarkerClusterPoint => {
      const point: import('leaflet').Point = this.map!.latLngToLayerPoint([marker.lat, marker.lng]);

      return {
        marker,
        x: point.x,
        y: point.y
      };
    });
  }

  private resolveClusterRadiusPx(): number {
    const zoom: number = this.getCurrentZoom();

    if (zoom <= 3) {
      return 96;
    }

    if (zoom <= 5) {
      return 78;
    }

    if (zoom <= 8) {
      return 60;
    }

    if (zoom <= 11) {
      return 44;
    }

    return 30;
  }

  private addSingleMarker(markerModel: MapMarker): void {
    if (!this.L || !this.markerLayer) {
      return;
    }

    const marker: import('leaflet').Marker = this.L.marker([markerModel.lat, markerModel.lng], {
      draggable: this.editable && (this.markers.length <= 1),
      icon: createLeafletMarkerIcon(this.L, markerModel.iconKind)
    });

    const popupContent: string = this.mapMarkerPopupContentService.buildPopupContent(markerModel);

    if (popupContent.length > 0) {
      marker.bindPopup(popupContent, createLeafletPopupLayoutOptions());
      marker.on('popupopen', (): void => this.bindInternalPopupNavigationLinks());
    }

    marker.addTo(this.markerLayer);

    marker.on('click', () => {
      this.openMarkerPopup(marker);
      this.ngZone.run((): void => {
        this.markerClick.emit(markerModel);
      });
    });

    if (this.editable && this.markers.length <= 1) {
      marker.on('dragend', (event: LeafletEvent) => {
        const target = event.target as LeafletMarker;
        const pos = target.getLatLng();
        this.ngZone.run((): void => {
          this.positionChange.emit({ lat: pos.lat, lng: pos.lng });
        });
      });
    }

    this.leafletMarkers.set(markerModel.id, marker);
  }

  private openMarkerPopup(marker: import('leaflet').Marker): void {
    if (!marker.getPopup()) {
      return;
    }

    marker.openPopup();
  }

  private addClusterMarker(cluster: MarkerCluster): void {
    if (!this.L || !this.map || !this.markerLayer) {
      return;
    }

    const clusterMarker: import('leaflet').Marker = this.L.marker([cluster.latitude, cluster.longitude], {
      icon: createLeafletMarkerClusterIcon(this.L, cluster.count),
      keyboard: true,
      title: `${cluster.count} markers`
    });

    clusterMarker.addTo(this.markerLayer);
    clusterMarker.on('click', (): void => this.zoomIntoCluster(cluster));
  }

  private zoomIntoCluster(cluster: MarkerCluster): void {
    if (!this.L || !this.map) {
      return;
    }

    if (cluster.markers.length <= 1) {
      return;
    }

    const bounds: import('leaflet').LatLngBounds = this.L.latLngBounds(
      cluster.markers.map((marker: MapMarker): [number, number] => [marker.lat, marker.lng])
    );
    const nextZoom: number = Math.min(this.getCurrentZoom() + 2, LeafletMapComponent.ClusterDisableZoom);

    if (bounds.isValid()) {
      this.map.fitBounds(bounds, { padding: [36, 36], maxZoom: nextZoom });
      return;
    }

    this.map.setView([cluster.latitude, cluster.longitude], nextZoom);
  }

  private openPendingSelectedMarkerPopup(): void {
    if (!this.pendingPopupMarkerId) {
      return;
    }

    const marker: import('leaflet').Marker | undefined = this.leafletMarkers.get(this.pendingPopupMarkerId);

    if (!marker) {
      return;
    }

    marker.openPopup();
    this.pendingPopupMarkerId = null;
  }

  private hasUsableCoordinates(marker: MapMarker): boolean {
    return Number.isFinite(marker.lat)
      && Number.isFinite(marker.lng)
      && marker.lat >= -90
      && marker.lat <= 90
      && marker.lng >= -180
      && marker.lng <= 180;
  }

  private hasAnyUsableMarker(): boolean {
    return this.markers.some((marker: MapMarker): boolean => this.hasUsableCoordinates(marker));
  }

  private getCurrentZoom(): number {
    return this.map?.getZoom() ?? this.zoom;
  }

  private focusSelectedMarker(): boolean {
    if (!this.map) {
      return false;
    }

    if (!this.selectedMarkerId) {
      this.pendingPopupMarkerId = null;
      return false;
    }

    const marker: import('leaflet').Marker | undefined = this.leafletMarkers.get(this.selectedMarkerId);

    if (marker) {
      const position = marker.getLatLng();
      this.pendingPopupMarkerId = this.selectedMarkerId;
      this.map.setView(position, Math.max(this.map.getZoom(), LeafletMapComponent.ClusterFocusZoom), { animate: true });
      marker.openPopup();
      return true;
    }

    const markerModel: MapMarker | undefined = this.markers.find((candidate: MapMarker): boolean => candidate.id === this.selectedMarkerId);

    if (!markerModel || !this.hasUsableCoordinates(markerModel)) {
      this.pendingPopupMarkerId = null;
      return false;
    }

    this.pendingPopupMarkerId = markerModel.id;
    this.map.setView([markerModel.lat, markerModel.lng], Math.max(this.map.getZoom(), LeafletMapComponent.ClusterFocusZoom), { animate: true });
    this.scheduleMarkerRefresh(160);
    return true;
  }

  private fitMapToMarkersIfNeeded(): boolean {
    if (!this.fitBounds || !this.L || !this.map || this.markers.length === 0) {
      return false;
    }

    const fitMarkers: MapMarker[] = this.markers.filter((marker: MapMarker): boolean => this.hasUsableCoordinates(marker));

    if (fitMarkers.length === 0) {
      return false;
    }

    if (fitMarkers.length === 1) {
      const singleMarker: MapMarker = fitMarkers[0];
      this.map.setView([singleMarker.lat, singleMarker.lng], Math.max(this.zoom, 8));
      return true;
    }

    const bounds = this.L.latLngBounds(fitMarkers.map((marker: MapMarker) => [marker.lat, marker.lng]));
    this.map.fitBounds(bounds, { padding: this.resolveFitBoundsPadding(), maxZoom: this.fitBoundsMaxZoom });
    this.ensureFitBoundsMinimumZoom();
    return true;
  }

  private toMutableLatLng(position: readonly [number, number]): [number, number] {
    return [position[0], position[1]];
  }

  private resolveFitBoundsPadding(): [number, number] {
    return this.stabilizeDynamicMarkerViewport ? [72, 72] : [32, 32];
  }

  private ensureFitBoundsMinimumZoom(): void {
    if (!this.map || this.fitBoundsMinZoom === null || !Number.isFinite(this.fitBoundsMinZoom)) {
      return;
    }

    const currentZoom: number = this.map.getZoom();
    if (currentZoom < this.fitBoundsMinZoom) {
      this.map.setZoom(this.fitBoundsMinZoom);
    }
  }

  private bindInternalPopupNavigationLinks(): void {
    const links: NodeListOf<HTMLAnchorElement> = this.mapContainer.nativeElement
      .querySelectorAll<HTMLAnchorElement>('[data-app-map-popup-internal-link="true"]');

    links.forEach((link: HTMLAnchorElement): void => {
      if (link.dataset['appMapPopupNavigationBound'] === 'true') {
        return;
      }

      link.dataset['appMapPopupNavigationBound'] = 'true';
      link.addEventListener('click', (event: MouseEvent): void => this.handleInternalPopupNavigation(event));
    });
  }

  private handleInternalPopupNavigation(event: MouseEvent): void {
    event.preventDefault();

    const target: EventTarget | null = event.currentTarget;

    if (!(target instanceof HTMLAnchorElement)) {
      return;
    }

    const href: string = target.getAttribute('href') ?? '';

    if (!href) {
      return;
    }

    this.ngZone.run((): void => {
      void this.router.navigateByUrl(href);
    });
  }

  private handleMapClick(event: LeafletMouseEvent): void {
    if (!this.editable) {
      return;
    }

    if (this.markers.length === 0 || this.markers.length === 1) {
      const pos = event.latlng;
      this.ngZone.run((): void => {
        this.positionChange.emit({ lat: pos.lat, lng: pos.lng });
      });
    }
  }
}
