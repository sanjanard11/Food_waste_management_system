(function () {
    const API_BASE = "http://localhost:8080/api";

    const STAGES = [
        { key: "DELIVERY_AGENT_ASSIGNED", label: "Assigned · Pickup Pending", step: 1 },
        { key: "FOOD_PICKED_UP", label: "Picked Up", step: 2 },
        { key: "ON_THE_WAY", label: "On the Way", step: 3 },
        { key: "REACHED_NGO_LOCATION", label: "Reached NGO", step: 4 },
        { key: "DELIVERED", label: "Delivered", step: 5 }
    ];

    function isDeliveredStatus(status) {
        return status === "DELIVERED" || status === "DELIVERY_COMPLETED";
    }

    let modalEl = null;
    let mapInstance = null;
    let agentMarker = null;
    let destMarker = null;
    let refreshTimer = null;
    let currentDeliveryId = null;
    let currentToken = null;
    let leafletPromise = null;

    function escapeHtml(value) {
        return String(value ?? "").replace(/[&<>"']/g, ch => ({
            "&": "&amp;",
            "<": "&lt;",
            ">": "&gt;",
            '"': "&quot;",
            "'": "&#39;"
        })[ch]);
    }

    function ensureStylesAndModal() {
        if (!document.getElementById("foodsync-tracker-styles")) {
            const style = document.createElement("style");
            style.id = "foodsync-tracker-styles";
            style.textContent = `
                .fs-tracker-backdrop {
                    display: none;
                    position: fixed;
                    inset: 0;
                    background: rgba(0, 0, 0, 0.55);
                    z-index: 2000;
                    justify-content: center;
                    align-items: center;
                    padding: 18px;
                }
                .fs-tracker-backdrop.open {
                    display: flex;
                }
                .fs-tracker-modal {
                    background: #ffffff;
                    width: 100%;
                    max-width: 720px;
                    max-height: 90vh;
                    overflow-y: auto;
                    border-radius: 14px;
                    padding: 24px;
                    box-shadow: 0 12px 35px rgba(0, 0, 0, 0.22);
                    color: #26332b;
                }
                .fs-tracker-header {
                    display: flex;
                    justify-content: space-between;
                    align-items: center;
                    gap: 12px;
                    margin-bottom: 16px;
                    border-bottom: 1px solid #e4ece6;
                    padding-bottom: 12px;
                }
                .fs-tracker-header h3 {
                    color: #167c45;
                    margin: 0;
                    font-size: 20px;
                }
                .fs-tracker-close {
                    border: none;
                    background: #edf3ee;
                    color: #26332b;
                    padding: 8px 14px;
                    border-radius: 7px;
                    cursor: pointer;
                    font-weight: bold;
                }
                .fs-tracker-meta {
                    display: grid;
                    grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
                    gap: 10px;
                    background: #f6faf7;
                    border: 1px solid #e1ede4;
                    border-radius: 10px;
                    padding: 14px;
                    margin-bottom: 16px;
                    font-size: 13px;
                    line-height: 1.5;
                }
                .fs-stepper {
                    display: grid;
                    grid-template-columns: repeat(5, 1fr);
                    gap: 8px;
                    margin: 16px 0;
                }
                .fs-step {
                    text-align: center;
                    padding: 10px 6px;
                    border-radius: 8px;
                    background: #f0f3f1;
                    color: #6a766d;
                    font-size: 11px;
                    font-weight: 600;
                    border: 1px solid #e0e6e1;
                }
                .fs-step.done {
                    background: #e1f5e7;
                    color: #167c45;
                    border-color: #9dd5b0;
                }
                .fs-step.active {
                    background: #167c45;
                    color: #ffffff;
                    border-color: #167c45;
                }
                .fs-step-num {
                    display: block;
                    font-size: 14px;
                    font-weight: 800;
                    margin-bottom: 4px;
                }
                .fs-eta-box {
                    padding: 12px 14px;
                    border-radius: 9px;
                    background: #eef8f1;
                    border-left: 4px solid #167c45;
                    margin-bottom: 14px;
                    font-size: 14px;
                    font-weight: 600;
                    color: #185130;
                }
                .fs-pin { font-size: 26px; line-height: 26px; text-align: center; filter: drop-shadow(0 2px 2px rgba(0,0,0,.35)); }
                .fs-pin.agent { animation: fsPulse 1.6s ease-in-out infinite; }
                @keyframes fsPulse { 0%,100% { transform: scale(1); } 50% { transform: scale(1.18); } }
                .fs-signal { margin: -4px 0 12px; font-size: 13.5px; font-weight: 600; color: #3d5546; }
                .fs-signal.warn { color: #99620a; }
                .fs-signal.bad { color: #b72f2f; }
                .fs-legend { display:flex; gap:14px; flex-wrap:wrap; font-size:12.5px; color:#5a6b60; margin-top:8px; }
                .fs-action-btn { margin-top: 10px; background:#167c45; color:#fff; border:none; padding:10px 14px; border-radius:8px; font-weight:700; cursor:pointer; }
                .fs-map-box {
                    width: 100%;
                    height: 340px;
                    border-radius: 10px;
                    border: 1px solid #dce6de;
                    background: #f4f7f5;
                    overflow: hidden;
                    display: flex;
                    align-items: center;
                    justify-content: center;
                    color: #68776c;
                    font-size: 14px;
                    text-align: center;
                    padding: 14px;
                }
                @media (max-width: 650px) {
                    .fs-stepper {
                        grid-template-columns: 1fr;
                    }
                }
            `;
            document.head.appendChild(style);
        }

        if (!modalEl) {
            modalEl = document.createElement("div");
            modalEl.className = "fs-tracker-backdrop";
            modalEl.id = "fsTrackerBackdrop";
            modalEl.innerHTML = `
                <div class="fs-tracker-modal" role="dialog" aria-modal="true">
                    <div class="fs-tracker-header">
                        <h3>Live Delivery Tracking</h3>
                        <button type="button" class="fs-tracker-close" id="fsTrackerCloseBtn">Close</button>
                    </div>
                    <div id="fsTrackerBody">Loading delivery details...</div>
                </div>
            `;
            document.body.appendChild(modalEl);

            modalEl.addEventListener("click", (e) => {
                if (e.target === modalEl) closeModal();
            });
            document.getElementById("fsTrackerCloseBtn").addEventListener("click", closeModal);
        }
    }

    function loadLeaflet() {
        if (window.L) return Promise.resolve(window.L);
        if (leafletPromise) return leafletPromise;

        leafletPromise = new Promise((resolve, reject) => {
            if (!document.getElementById("leaflet-css")) {
                const link = document.createElement("link");
                link.id = "leaflet-css";
                link.rel = "stylesheet";
                link.href = "https://unpkg.com/leaflet@1.9.4/dist/leaflet.css";
                document.head.appendChild(link);
            }
            const script = document.createElement("script");
            script.src = "https://unpkg.com/leaflet@1.9.4/dist/leaflet.js";
            script.onload = () => resolve(window.L);
            script.onerror = () => reject(new Error("Map library unavailable offline."));
            document.head.appendChild(script);
        });
        return leafletPromise;
    }

    function renderStageBar(currentStep) {
        return `<div class="fs-stepper">` + STAGES.map(stage => {
            let cls = "fs-step";
            if (stage.step < currentStep) cls += " done";
            else if (stage.step === currentStep) cls += " active";
            return `<div class="${cls}"><span class="fs-step-num">${stage.step}</span>${escapeHtml(stage.label)}</div>`;
        }).join("") + `</div>`;
    }

    // ------------------------------------------------------------------
    // Map state
    // ------------------------------------------------------------------
    let pickupMarker = null;
    let routeLine = null;
    let guideLine = null;
    let lastRouteKey = "";
    let lastRouteAt = 0;
    let lastPointsKey = "";
    let renderingMap = false;
    const geoMemory = {};

    function destroyMap() {
        if (mapInstance) {
            mapInstance.remove();
        }
        mapInstance = null;
        agentMarker = null;
        destMarker = null;
        pickupMarker = null;
        routeLine = null;
        guideLine = null;
        lastRouteKey = "";
        lastPointsKey = "";
    }

    function closeModal() {
        if (refreshTimer) {
            clearInterval(refreshTimer);
            refreshTimer = null;
        }
        currentDeliveryId = null;
        destroyMap();
        if (modalEl) {
            modalEl.classList.remove("open");
        }
    }

    function tokenRole(token) {
        try {
            const part = String(token).split(".")[0].replace(/-/g, "+").replace(/_/g, "/");
            return atob(part).split("|")[0];
        } catch (e) {
            return "";
        }
    }

    // Address text -> coordinates (OpenStreetMap Nominatim), cached in the browser
    async function geocode(text) {
        const q = (text || "").trim();
        if (!q) return null;
        if (q in geoMemory) return geoMemory[q];
        try {
            const cached = localStorage.getItem("fsGeo:" + q);
            if (cached) {
                geoMemory[q] = JSON.parse(cached);
                return geoMemory[q];
            }
        } catch (e) { /* ignore */ }

        try {
            const res = await fetch(
                "https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" + encodeURIComponent(q),
                { headers: { "Accept": "application/json" } });
            const list = res.ok ? await res.json() : [];
            const point = list.length ? { lat: parseFloat(list[0].lat), lng: parseFloat(list[0].lon) } : null;
            geoMemory[q] = point;
            if (point) {
                try { localStorage.setItem("fsGeo:" + q, JSON.stringify(point)); } catch (e) { /* ignore */ }
            }
            return point;
        } catch (e) {
            return null;
        }
    }

    function pin(L, emoji, cls) {
        return L.divIcon({
            className: "",
            html: `<div class="fs-pin ${cls || ""}">${emoji}</div>`,
            iconSize: [30, 30],
            iconAnchor: [15, 26],
            popupAnchor: [0, -24]
        });
    }

    async function fetchRoute(from, to) {
        const url = `https://router.project-osrm.org/route/v1/driving/${from.lng},${from.lat};${to.lng},${to.lat}?overview=full&geometries=geojson`;
        const res = await fetch(url);
        if (!res.ok) throw new Error("route http " + res.status);
        const data = await res.json();
        if (!data.routes || !data.routes.length) throw new Error("no route");
        return {
            latlngs: data.routes[0].geometry.coordinates.map(c => [c[1], c[0]]),
            km: data.routes[0].distance / 1000,
            minutes: Math.round(data.routes[0].duration / 60)
        };
    }

    function ageText(seconds) {
        if (seconds < 60) return seconds + " s ago";
        if (seconds < 3600) return Math.round(seconds / 60) + " min ago";
        return Math.round(seconds / 3600) + " h ago";
    }

    function signalInfo(d) {
        const completed = isDeliveredStatus(d.status);
        if (completed) return { cls: "", text: "✅ Delivered — live location sharing has stopped." };
        if (!d.trackingEnabled) return { cls: "warn", text: "⚪ The delivery agent has not started sharing live location yet." };
        if (d.currentLat == null || d.currentLng == null || !d.lastLocationUpdatedAt) {
            return { cls: "warn", text: "🟠 Sharing is on — waiting for the agent's first GPS signal..." };
        }
        const age = Math.max(0, Math.round((Date.now() - Date.parse(d.lastLocationUpdatedAt)) / 1000));
        const acc = d.locationAccuracyMeters != null ? " (±" + Math.round(d.locationAccuracyMeters) + " m)" : "";
        if (age > 90) return { cls: "bad", text: "🔴 GPS signal delayed — last update " + ageText(age) + acc };
        if (age > 30) return { cls: "warn", text: "🟠 Live — last update " + ageText(age) + acc };
        return { cls: "", text: "🟢 Live — updated " + ageText(age) + acc };
    }

    async function fetchAndRender() {
        if (!currentDeliveryId) return;
        const bodyEl = document.getElementById("fsTrackerBody");
        try {
            const response = await fetch(`${API_BASE}/deliveries/${currentDeliveryId}`, {
                headers: { "Authorization": `Bearer ${currentToken}` }
            });
            if (!response.ok) {
                const err = await response.json().catch(() => ({}));
                throw new Error(err.message || `HTTP ${response.status}`);
            }
            const d = await response.json();
            renderDeliveryDetails(d, bodyEl);
        } catch (error) {
            if (!document.getElementById("fsDeliveryMap")) {
                bodyEl.innerHTML = `<p style="color:#c62828;">Unable to load delivery tracking: ${escapeHtml(error.message)}</p>`;
            } else {
                const sig = document.getElementById("fsSignal");
                if (sig) {
                    sig.className = "fs-signal bad";
                    sig.textContent = "🔴 Network problem — retrying... (" + error.message + ")";
                }
            }
        }
    }

    function renderDeliveryDetails(d, bodyEl) {
        // Build the skeleton once per delivery so the map is not rebuilt every refresh
        if (!document.getElementById("fsDeliveryMap") || bodyEl.dataset.deliveryId !== String(d.id)) {
            destroyMap();
            bodyEl.dataset.deliveryId = String(d.id);
            bodyEl.innerHTML = `
                <div class="fs-tracker-meta" id="fsMeta"></div>
                <div id="fsStepWrap"></div>
                <div class="fs-eta-box" id="fsEtaBox"></div>
                <div class="fs-signal" id="fsSignal"></div>
                <div id="fsDeliveryMap" class="fs-map-box">Loading map...</div>
                <div class="fs-legend">
                    <span>🍱 Pickup (donor)</span><span>🛵 Delivery agent (live)</span><span>🏠 NGO drop-off</span>
                </div>
                <div id="fsMapActions"></div>
            `;
        }

        const completed = isDeliveredStatus(d.status);
        const updatedAt = d.lastLocationUpdatedAt ? new Date(d.lastLocationUpdatedAt).toLocaleString() : "Not updated yet";

        document.getElementById("fsMeta").innerHTML = `
            <div><strong>Food:</strong> ${escapeHtml(d.foodName || "Food Donation")} (${escapeHtml(d.approvedQuantity ?? "-")} units)</div>
            <div><strong>Delivery Status:</strong> ${escapeHtml(d.statusLabel)}</div>
            <div><strong>Delivery Agent:</strong> ${escapeHtml(d.agentName)} · ${escapeHtml(d.agentContactNumber)}</div>
            <div><strong>Pickup:</strong> ${escapeHtml(d.pickupLocation || "Not specified")}</div>
            <div><strong>NGO / Drop-off:</strong> ${escapeHtml(d.ngoName || "")} ${d.dropLocation ? "- " + escapeHtml(d.dropLocation) : ""}</div>
            <div><strong>Last GPS Update:</strong> ${escapeHtml(updatedAt)}</div>`;

        document.getElementById("fsStepWrap").innerHTML = renderStageBar(d.statusStep || 1);
        document.getElementById("fsEtaBox").textContent = d.etaMessage || "Tracking status loaded.";

        const sig = signalInfo(d);
        const sigEl = document.getElementById("fsSignal");
        sigEl.className = "fs-signal " + sig.cls;
        sigEl.textContent = sig.text;

        updateMap(d);
    }

    async function updateMap(d) {
        if (renderingMap) return;
        renderingMap = true;
        const mapBox = document.getElementById("fsDeliveryMap");
        const deliveryAtStart = currentDeliveryId;

        try {
            const completed = isDeliveredStatus(d.status);

            const pickup = d.pickupLat != null && d.pickupLng != null
                ? { lat: d.pickupLat, lng: d.pickupLng } : await geocode(d.pickupLocation);
            const dest = d.destinationLat != null && d.destinationLng != null
                ? { lat: d.destinationLat, lng: d.destinationLng } : await geocode(d.dropLocation);
            const agent = (!completed && d.trackingEnabled && d.currentLat != null && d.currentLng != null)
                ? { lat: d.currentLat, lng: d.currentLng } : null;

            if (deliveryAtStart !== currentDeliveryId || !document.getElementById("fsDeliveryMap")) return;

            // NGO can set the exact drop-off point from their own GPS
            const actions = document.getElementById("fsMapActions");
            actions.innerHTML = "";
            if (!(d.destinationLat != null) && !completed && tokenRole(currentToken) === "NGO") {
                const btn = document.createElement("button");
                btn.className = "fs-action-btn";
                btn.type = "button";
                btn.textContent = "📍 Set drop-off to my current location";
                btn.onclick = () => setDropOffFromGps(d.id, btn);
                actions.appendChild(btn);
            }

            if (!pickup && !dest && !agent) {
                destroyMap();
                mapBox.textContent = "No map points yet. The donor's pickup point and the NGO drop-off point are not available" +
                    (tokenRole(currentToken) === "NGO" ? " — use the button below to set the drop-off." : ".");
                return;
            }

            const L = await loadLeaflet();
            if (deliveryAtStart !== currentDeliveryId || !document.getElementById("fsDeliveryMap")) return;

            if (!mapInstance) {
                mapBox.textContent = "";
                mapInstance = L.map(mapBox);
                L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
                    maxZoom: 19,
                    attribution: "&copy; OpenStreetMap contributors"
                }).addTo(mapInstance);
                mapInstance.setView([(agent || pickup || dest).lat, (agent || pickup || dest).lng], 14);
            }

            // ---- markers ----
            if (pickup) {
                if (!pickupMarker) pickupMarker = L.marker([pickup.lat, pickup.lng], { icon: pin(L, "🍱") }).addTo(mapInstance);
                else pickupMarker.setLatLng([pickup.lat, pickup.lng]);
                pickupMarker.bindPopup(`<b>Pickup</b><br>${escapeHtml(d.pickupLocation || "Donor location")}`);
            }
            if (dest) {
                if (!destMarker) destMarker = L.marker([dest.lat, dest.lng], { icon: pin(L, "🏠") }).addTo(mapInstance);
                else destMarker.setLatLng([dest.lat, dest.lng]);
                destMarker.bindPopup(`<b>NGO drop-off</b><br>${escapeHtml(d.ngoName || "")}`);
            }
            if (agent) {
                if (!agentMarker) agentMarker = L.marker([agent.lat, agent.lng], { icon: pin(L, "🛵", "agent"), zIndexOffset: 1000 }).addTo(mapInstance);
                else agentMarker.setLatLng([agent.lat, agent.lng]);
                agentMarker.bindPopup(`<b>${escapeHtml(d.agentName)}</b><br>${escapeHtml(d.statusLabel)}`);
            } else if (agentMarker) {
                mapInstance.removeLayer(agentMarker);
                agentMarker = null;
            }

            // ---- route: agent -> pickup (before pickup) or agent -> NGO (after pickup) ----
            const beforePickup = (d.statusStep || 1) < 2;
            let from = null;
            let to = null;
            if (!completed) {
                if (agent && beforePickup && pickup) { from = agent; to = pickup; }
                else if (agent && dest) { from = agent; to = dest; }
                else if (pickup && dest) { from = pickup; to = dest; }
            } else if (pickup && dest) {
                from = pickup; to = dest;
            }

            if (from && to) {
                const key = [from.lat, from.lng, to.lat, to.lng].map(v => v.toFixed(4)).join(",");
                const now = Date.now();
                if (key !== lastRouteKey && (now - lastRouteAt > 15000 || !routeLine)) {
                    lastRouteKey = key;
                    lastRouteAt = now;
                    try {
                        const route = await fetchRoute(from, to);
                        if (routeLine) mapInstance.removeLayer(routeLine);
                        routeLine = L.polyline(route.latlngs, { color: "#167c45", weight: 5, opacity: 0.85 }).addTo(mapInstance);
                        routeLine.bindTooltip(route.km.toFixed(1) + " km · about " + route.minutes + " min by road");
                    } catch (e) {
                        if (routeLine) mapInstance.removeLayer(routeLine);
                        routeLine = L.polyline([[from.lat, from.lng], [to.lat, to.lng]],
                            { color: "#167c45", weight: 4, dashArray: "8 8", opacity: 0.8 }).addTo(mapInstance);
                        routeLine.bindTooltip("Approximate straight line (road route unavailable)");
                    }
                }
            } else if (routeLine) {
                mapInstance.removeLayer(routeLine);
                routeLine = null;
            }

            // faint guide pickup -> NGO while the agent is still heading to the pickup
            if (guideLine) { mapInstance.removeLayer(guideLine); guideLine = null; }
            if (!completed && agent && beforePickup && pickup && dest) {
                guideLine = L.polyline([[pickup.lat, pickup.lng], [dest.lat, dest.lng]],
                    { color: "#8a9a90", weight: 3, dashArray: "4 8", opacity: 0.7 }).addTo(mapInstance);
            }

            // ---- framing: fit when the set of points changes, otherwise only follow the agent ----
            const pointsKey = [!!pickup, !!dest, !!agent].join("");
            const pts = [pickup, dest, agent].filter(Boolean).map(p => [p.lat, p.lng]);
            if (pointsKey !== lastPointsKey) {
                lastPointsKey = pointsKey;
                if (pts.length > 1) mapInstance.fitBounds(L.latLngBounds(pts), { padding: [40, 40], maxZoom: 16 });
                else mapInstance.setView(pts[0], 15);
            } else if (agent && !mapInstance.getBounds().pad(-0.1).contains([agent.lat, agent.lng])) {
                mapInstance.panTo([agent.lat, agent.lng]);
            }

            if (completed) {
                mapBox.title = "Delivery completed";
            }
        } catch (e) {
            if (!mapInstance) {
                mapBox.textContent = "The map could not be loaded (" + (e && e.message ? e.message : "network error") +
                    "). Check your internet connection.";
            }
        } finally {
            renderingMap = false;
        }
    }

    function setDropOffFromGps(deliveryId, btn) {
        if (!("geolocation" in navigator)) {
            alert("This browser does not support GPS location.");
            return;
        }
        btn.disabled = true;
        btn.textContent = "Getting your location...";
        navigator.geolocation.getCurrentPosition(async pos => {
            try {
                const res = await fetch(`${API_BASE}/deliveries/${deliveryId}/destination`, {
                    method: "PUT",
                    headers: { "Content-Type": "application/json", "Authorization": `Bearer ${currentToken}` },
                    body: JSON.stringify({ destinationLat: pos.coords.latitude, destinationLng: pos.coords.longitude })
                });
                const data = await res.json().catch(() => ({}));
                if (!res.ok) throw new Error(data.message || "Could not save the drop-off point.");
                fetchAndRender();
            } catch (e) {
                alert(e.message);
                btn.disabled = false;
                btn.textContent = "📍 Set drop-off to my current location";
            }
        }, err => {
            alert(err.code === 1
                ? "Location permission was denied. Allow location access for this site and try again."
                : "Your GPS location is unavailable right now. Please try again.");
            btn.disabled = false;
            btn.textContent = "📍 Set drop-off to my current location";
        }, { enableHighAccuracy: true, timeout: 15000 });
    }

    function openModal(deliveryId, authToken) {
        if (!authToken) {
            alert("Please sign in again to access live delivery tracking.");
            return;
        }
        ensureStylesAndModal();
        currentDeliveryId = deliveryId;
        currentToken = authToken;
        const bodyEl = document.getElementById("fsTrackerBody");
        bodyEl.dataset.deliveryId = "";
        bodyEl.innerHTML = "Loading delivery details...";
        modalEl.classList.add("open");
        fetchAndRender();
        if (refreshTimer) clearInterval(refreshTimer);
        refreshTimer = setInterval(fetchAndRender, 5000);
    }

    window.FoodSyncDeliveryTracker = {
        openModal,
        closeModal,
        renderStageBar,
        STAGES
    };
})();
