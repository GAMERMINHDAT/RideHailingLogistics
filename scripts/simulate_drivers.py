import asyncio
import json
import random
import time
import websockets

WS_URL = "ws://localhost:8080/ws/driver"   # Đổi thành wss://domain/ws/driver khi deploy VPS
NUM_DRIVERS = 100
CENTER_LAT, CENTER_LNG = 21.0285, 105.8542


async def driver_task(driver_id: int, lat: float, lng: float):
    status = "ONLINE"
    while True:
        try:
            url = f"{WS_URL}?driverId={driver_id}"
            async with websockets.connect(url) as ws:
                print(f"[Driver {driver_id}] connected to {url}")
                while True:
                    lat += random.uniform(-0.0004, 0.0004)
                    lng += random.uniform(-0.0004, 0.0004)

                    msg = {
                        "type": "LOCATION",
                        "driverId": driver_id,
                        "lat": round(lat, 6),
                        "lng": round(lng, 6),
                        "status": status,
                        "ts": int(time.time() * 1000)
                    }
                    await ws.send(json.dumps(msg))

                    try:
                        while True:
                            incoming = await asyncio.wait_for(ws.recv(), timeout=0.05)
                            data = json.loads(incoming)
                            if data.get("type") == "RIDE_OFFER":
                                trip_id = data.get("tripId")
                                print(f"[Driver {driver_id}] <- RIDE_OFFER {trip_id}, accepting...")
                                status = "BUSY"
                                await ws.send(json.dumps({"type": "ACCEPT_TRIP", "tripId": trip_id}))
                            elif data.get("type") == "TRIP_ACCEPTED":
                                print(f"[Driver {driver_id}] <- TRIP_ACCEPTED {data.get('tripId')}")
                    except asyncio.TimeoutError:
                        pass

                    await asyncio.sleep(random.uniform(3, 5))
        except Exception as e:
            print(f"[Driver {driver_id}] connection error: {e}; reconnecting in 2s...")
            await asyncio.sleep(2)


async def main():
    tasks = []
    for i in range(1, NUM_DRIVERS + 1):
        lat = CENTER_LAT + random.uniform(-0.015, 0.015)
        lng = CENTER_LNG + random.uniform(-0.015, 0.015)
        tasks.append(asyncio.create_task(driver_task(i, lat, lng)))

    await asyncio.gather(*tasks)


if __name__ == "__main__":
    asyncio.run(main())
