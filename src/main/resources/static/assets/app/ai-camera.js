const grid = document.querySelector("#camera-grid");
const liveNotice = document.createElement("div");
liveNotice.className = "panel-note";
liveNotice.hidden = true;
grid.before(liveNotice);

const formatTime = new Intl.DateTimeFormat("vi-VN", {
  timeZone: "Asia/Ho_Chi_Minh", dateStyle: "short", timeStyle: "medium",
});

window.addEventListener("camera-ai-alert", event => {
  const alert = event.detail;
  if (!Number.isSafeInteger(alert.deviceId) || !Number.isFinite(Date.parse(alert.timestamp))) return;
  const address = `/api/cameras/${alert.deviceId}/ai/view?at=${encodeURIComponent(alert.timestamp)}`;
  const link = document.createElement("a");
  link.className = "camera-ai-action";
  link.href = address;
  const kind = alert.event === "CROWDING" ? "Tụ tập" : "Bất động";
  link.textContent = kind + " · " + alert.deviceCode + " · " + formatTime.format(new Date(alert.timestamp));
  liveNotice.hidden = false;
  liveNotice.replaceChildren(link);
});
