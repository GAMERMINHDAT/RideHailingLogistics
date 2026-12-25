/**
 * Node.js 100-driver realtime GPS & RIDE_OFFER simulator.
 * Usage (Node 18+ or with `npm install ws`):
 *   node scripts/simulate_drivers.js
 */
const WebSocket = require("ws");

const WS_BASE = process.env.WS_URL || "ws://localhost:8080/ws/driver";
const NUM_DRIVERS = Number(process.env.NUM_DRIVERS || 100);
const CENTER_LAT = 21.0285;
const CENTER_LNG = 105.8542;

function startDriver(driverId) {
  let lat = CENTER_LAT + (Math.random() - 0.5) * 0.03;
  let lng = CENTER_LNG + (Math.random() - 0.5) * 0.03;
  let status = "ONLINE";
  let timer = null;

  const connect = () => {
    const url = `${WS_BASE}?driverId=${driverId}`;
    const ws = new WebSocket(url);

    ws.on("open", () => {
      if (driverId <= 5) console.log(`[Driver ${driverId}] connected`);
      const sendGps = () => {
        if (ws.readyState !== WebSocket.OPEN) return;
        lat += (Math.random() - 0.5) * 0.0008;
        lng += (Math.random() - 0.5) * 0.0008;
        ws.send(JSON.stringify({
          type: "LOCATION",
          driverId,
          lat: Number(lat.toFixed(6)),
          lng: Number(lng.toFixed(6)),
          status,
          ts: Date.now()
        }));
      };
      sendGps();
      timer = setInterval(sendGps, 3000 + Math.random() * 2000);
    });

    ws.on("message", (raw) => {
      try {
        const msg = JSON.parse(raw.toString());
        if (msg.type === "RIDE_OFFER") {
          console.log(`[Driver ${driverId}] Received RIDE_OFFER for ${msg.tripId} -> ACCEPTING`);
          status = "BUSY";
          ws.send(JSON.stringify({ type: "ACCEPT_TRIP", tripId: msg.tripId }));
        } else if (msg.type === "TRIP_ACCEPTED") {
          console.log(`[Driver ${driverId}] Confirmed ACCEPTED ${msg.tripId}`);
        }
      } catch (_) {}
    });

    ws.on("close", () => {
      if (timer) clearInterval(timer);
      setTimeout(connect, 2000);
    });

    ws.on("error", () => {});
  };

  connect();
}

console.log(`Starting ${NUM_DRIVERS} simulated drivers -> ${WS_BASE}`);
for (let i = 1; i <= NUM_DRIVERS; i++) {
  startDriver(i);
}
