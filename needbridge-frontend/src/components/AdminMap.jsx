import { useEffect, useRef } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';

const toPoint = (location) => {
  if (!location) return null;
  const coords = Array.isArray(location.coordinates)
    ? location.coordinates
    : Array.isArray(location)
      ? location
      : null;
  if (!coords || coords.length < 2) return null;
  const lng = Number(coords[0]);
  const lat = Number(coords[1]);
  if (!Number.isFinite(lng) || !Number.isFinite(lat)) return null;
  return [lat, lng];
};

const markerColor = (type) => (type === 'request' ? '#dc2626' : '#2563eb');

/**
 * Leaflet map of emergency requests and available resources.
 * Requests are red markers, resources are blue markers.
 */
export const AdminMap = ({ requests = [], resources = [], height = 460 }) => {
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const layerRef = useRef(null);

  useEffect(() => {
    if (!containerRef.current || mapRef.current) return undefined;

    const map = L.map(containerRef.current, {
      center: [12.7409, 77.8253],
      zoom: 7,
      scrollWheelZoom: false,
    });

    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors',
      maxZoom: 19,
    }).addTo(map);

    mapRef.current = map;
    layerRef.current = L.layerGroup().addTo(map);

    return () => {
      map.remove();
      mapRef.current = null;
      layerRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const layer = layerRef.current;
    if (!map || !layer) return;

    layer.clearLayers();
    const points = [];

    const addMarker = (point, type, title, detail) => {
      L.circleMarker(point, {
        radius: 8,
        color: '#ffffff',
        weight: 2,
        fillColor: markerColor(type),
        fillOpacity: 0.9,
      })
        .bindPopup(`<strong>${title}</strong><br/>${detail}`)
        .addTo(layer);
      points.push(point);
    };

    requests.forEach((request) => {
      const point = toPoint(request.location);
      if (!point) return;
      addMarker(
        point,
        'request',
        request.title || 'Request',
        `${request.category || ''} &middot; ${request.priority || ''}`
      );
    });

    resources.forEach((resource) => {
      const point = toPoint(resource.location);
      if (!point) return;
      addMarker(
        point,
        'resource',
        resource.itemName || 'Resource',
        `${resource.availableQuantity ?? 0} ${resource.unit || ''} available`
      );
    });

    if (points.length === 1) {
      map.setView(points[0], 11);
    } else if (points.length > 1) {
      map.fitBounds(L.latLngBounds(points), { padding: [40, 40], maxZoom: 12 });
    }
  }, [requests, resources]);

  return (
    <div
      ref={containerRef}
      className="w-full rounded-xl overflow-hidden border border-slate-200 relative z-0"
      style={{ height }}
      role="application"
      aria-label="Emergency map"
    />
  );
};
