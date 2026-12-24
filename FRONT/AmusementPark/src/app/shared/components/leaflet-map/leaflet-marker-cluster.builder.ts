import { MapMarker } from '@app/models/map/map-marker';

export interface MarkerClusterPoint {
  readonly marker: MapMarker;
  readonly x: number;
  readonly y: number;
}

export interface MarkerClusterOptions {
  readonly radiusPx: number;
  readonly selectedMarkerId: string | null;
}

export interface MarkerCluster {
  readonly id: string;
  readonly markers: MapMarker[];
  readonly latitude: number;
  readonly longitude: number;
  readonly count: number;
}

interface MutableMarkerCluster {
  readonly id: string;
  readonly markers: MapMarker[];
  latitudeTotal: number;
  longitudeTotal: number;
  xTotal: number;
  yTotal: number;
}

/**
 * Rendered cluster bubble diameters, mirroring ClusterMarkerSizes in
 * the marker icon factory: two neighbouring bubbles overlap — and hide
 * each other's count — whenever their centres are closer than the sum
 * of their radii.
 */
function clusterDiameterPx(count: number): number {
  if (count >= 100) {
    return 56;
  }

  return count >= 20 ? 48 : 40;
}

const ClusterMergeGapPx = 4;

export function buildMarkerClusters(points: MarkerClusterPoint[], options: MarkerClusterOptions): MarkerCluster[] {
  if (points.length === 0) {
    return [];
  }

  const radiusPx: number = Math.max(1, options.radiusPx);
  const buckets: Map<string, MutableMarkerCluster> = new Map<string, MutableMarkerCluster>();

  for (const point of points) {
    const bucketKey: string = point.marker.id === options.selectedMarkerId
      ? `selected:${point.marker.id}`
      : `${Math.floor(point.x / radiusPx)}:${Math.floor(point.y / radiusPx)}`;
    let bucket: MutableMarkerCluster | undefined = buckets.get(bucketKey);

    if (!bucket) {
      bucket = {
        id: bucketKey,
        markers: [],
        latitudeTotal: 0,
        longitudeTotal: 0,
        xTotal: 0,
        yTotal: 0
      };
      buckets.set(bucketKey, bucket);
    }

    bucket.markers.push(point.marker);
    bucket.latitudeTotal += point.marker.lat;
    bucket.longitudeTotal += point.marker.lng;
    bucket.xTotal += point.x;
    bucket.yTotal += point.y;
  }

  const clusters: MutableMarkerCluster[] = Array.from(buckets.values());
  mergeOverlappingClusters(clusters, options.selectedMarkerId);

  return clusters.map((cluster: MutableMarkerCluster): MarkerCluster => {
    const count: number = cluster.markers.length;

    return {
      id: cluster.id,
      markers: cluster.markers,
      latitude: cluster.latitudeTotal / count,
      longitude: cluster.longitudeTotal / count,
      count
    };
  });
}

/**
 * Grid cells are independent: two clusters from neighbouring cells can
 * sit a few pixels apart, so their bubbles overlap and the counts are
 * partially hidden. Merge, repeatedly, any pair of multi-marker
 * clusters whose bubbles would overlap. Single markers keep their own
 * bubble, and a cluster holding the selected marker is never merged, so
 * clustering density and the selection behaviour are unchanged apart
 * from removing the visual overlap.
 */
function mergeOverlappingClusters(clusters: MutableMarkerCluster[], selectedMarkerId: string | null): void {
  let mergedPair = true;

  while (mergedPair) {
    mergedPair = false;

    for (let firstIndex = 0; firstIndex < clusters.length && !mergedPair; firstIndex++) {
      const first: MutableMarkerCluster = clusters[firstIndex];

      if (!canMergeCluster(first, selectedMarkerId)) {
        continue;
      }

      for (let secondIndex = firstIndex + 1; secondIndex < clusters.length; secondIndex++) {
        const second: MutableMarkerCluster = clusters[secondIndex];

        if (!canMergeCluster(second, selectedMarkerId)) {
          continue;
        }

        if (!clustersOverlap(first, second)) {
          continue;
        }

        first.markers.push(...second.markers);
        first.latitudeTotal += second.latitudeTotal;
        first.longitudeTotal += second.longitudeTotal;
        first.xTotal += second.xTotal;
        first.yTotal += second.yTotal;
        clusters.splice(secondIndex, 1);
        mergedPair = true;
        break;
      }
    }
  }
}

function canMergeCluster(cluster: MutableMarkerCluster, selectedMarkerId: string | null): boolean {
  if (cluster.markers.length < 2) {
    return false;
  }

  return selectedMarkerId === null
    || !cluster.markers.some((marker: MapMarker): boolean => marker.id === selectedMarkerId);
}

function clustersOverlap(first: MutableMarkerCluster, second: MutableMarkerCluster): boolean {
  const firstCount: number = first.markers.length;
  const secondCount: number = second.markers.length;
  const deltaX: number = (first.xTotal / firstCount) - (second.xTotal / secondCount);
  const deltaY: number = (first.yTotal / firstCount) - (second.yTotal / secondCount);
  const distance: number = Math.hypot(deltaX, deltaY);
  const minimumDistance: number = (clusterDiameterPx(firstCount) + clusterDiameterPx(secondCount)) / 2 + ClusterMergeGapPx;

  return distance < minimumDistance;
}
