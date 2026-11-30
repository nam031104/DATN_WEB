import { state } from "./core.js";
import { loadDashboard } from "./dashboard.js";

let liveSocket = null;

export function connectLiveUpdates() {
  const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
  liveSocket = new WebSocket(`${protocol}//${window.location.host}/ws/live`);
  liveSocket.addEventListener("open", () => {
    document.querySelector("#connection-label").textContent =
      "Realtime đã kết nối";
  });
  liveSocket.addEventListener("message", async (event) => {
    try {
      const message = JSON.parse(event.data);
      if (message.type === "camera-alert") {
        window.dispatchEvent(new CustomEvent("camera-ai-alert", { detail: message }));
      }
      if (
        message.farmId === state.farmId &&
        ["telemetry", "ackactor", "ackthreshold", "response"].includes(message.type)
      ) {
        await loadDashboard();
      }
      if (
        message.farmId === state.farmId &&
        message.type === "feed" &&
        !document.querySelector('[data-view="feeds"]').hidden
      ) {
        window.dispatchEvent(new Event("feed-updated"));
      }
    } catch (error) {
      console.warn("Không đọc được bản tin realtime", error);
    }
  });
  liveSocket.addEventListener("close", () => {
    document.querySelector("#connection-label").textContent =
      "Realtime ngắt kết nối";
    window.setTimeout(() => {
      if (state.user?.authenticated) connectLiveUpdates();
    }, 10000);
  });
}
