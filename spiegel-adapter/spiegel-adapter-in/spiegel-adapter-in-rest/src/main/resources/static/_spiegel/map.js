// Spike: the map island of an HTML page (ADR 0027, decision 3). It reads the WKT that the server
// wrote into the page, so it needs no request of its own, and it shows the geometries in WGS84 on
// OpenStreetMap. Without JavaScript the page still lists the geometries as text.
(() => {
  "use strict";
  const island = document.querySelector("[data-map]");
  if (!island || !window.L) {
    return;
  }

  // "POLYGON((1 2, 3 4))" -> its type and nested arrays of [x, y]
  function parse(text) {
    const wkt = text.replace(/^\s*<[^>]*>\s*/, "");
    const match = /^\s*([A-Za-z]+)\s*(?:ZM|Z|M)?\s*(\(.*\))\s*$/s.exec(wkt);
    if (!match) {
      return null;
    }
    const stack = [[]];
    let number = "";
    const flush = () => {
      if (number.trim()) {
        stack[stack.length - 1].push(number.trim().split(/\s+/).slice(0, 2).map(Number));
      }
      number = "";
    };
    for (const character of match[2]) {
      if (character === "(") {
        stack.push([]);
      } else if (character === ")" || character === ",") {
        flush();
        if (character === ")") {
          const done = stack.pop();
          stack[stack.length - 1].push(done);
        }
      } else {
        number += character;
      }
    }
    return { type: match[1].toUpperCase(), parts: stack[0][0] };
  }

  const latLng = ([x, y]) => [y, x];
  const point = (p) => (Array.isArray(p[0]) ? p[0] : p);
  const style = { color: "#0055cc", weight: 3, fillOpacity: 0.2 };

  function layer(geometry) {
    const { type, parts } = geometry;
    switch (type) {
      case "POINT":
        return L.circleMarker(latLng(parts[0]), { ...style, radius: 7 });
      case "MULTIPOINT":
        return L.featureGroup(parts.map((p) => L.circleMarker(latLng(point(p)), { ...style, radius: 7 })));
      case "LINESTRING":
        return L.polyline(parts.map(latLng), style);
      case "MULTILINESTRING":
        return L.polyline(parts.map((line) => line.map(latLng)), style);
      case "POLYGON":
        return L.polygon(parts.map((ring) => ring.map(latLng)), style);
      case "MULTIPOLYGON":
        return L.polygon(parts.map((polygon) => polygon.map((ring) => ring.map(latLng))), style);
      default:
        return null;
    }
  }

  const layers = [];
  for (const element of island.querySelectorAll("[data-wkt]")) {
    const geometry = parse(element.dataset.wkt);
    const shown = geometry && layer(geometry);
    if (shown) {
      // A text node, so that a label from the data is never read as HTML
      const label = document.createElement("span");
      label.textContent = element.dataset.label;
      shown.bindTooltip(label);
      layers.push(shown);
    }
  }
  if (layers.length === 0) {
    return;
  }

  const container = island.querySelector(".map");
  container.hidden = false;
  const map = L.map(container, { scrollWheelZoom: false });
  L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
  }).addTo(map);
  const group = L.featureGroup(layers).addTo(map);
  map.fitBounds(group.getBounds(), { maxZoom: 16, padding: [24, 24] });
})();
