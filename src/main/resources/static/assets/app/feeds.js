import { api, state, escapeHtml, notify } from "./core.js";

let feedPeriod = "week";

export async function renderFeedHistory() {
  const deviceFilter = document.querySelector("#feed-device-filter");
  if (!deviceFilter) return;
  const devices = state.dashboard?.devices || [];
  const actors = (state.dashboard?.actors || []).filter(
    (actor) => String(actor.typeActor || "").trim().toUpperCase() === "FEED",
  );
  const selectedDevice = deviceFilter.value;
  deviceFilter.innerHTML =
    '<option value="">Tất cả thiết bị trong khu vực</option>' +
    devices
      .map(
        (device) =>
          `<option value="${device.deviceId}">${escapeHtml(device.name)}</option>`,
      )
      .join("");
  if (devices.some((device) => String(device.deviceId) === selectedDevice)) {
    deviceFilter.value = selectedDevice;
  }
  const actorSelect = document.querySelector('#feed-command-form select[name="actorId"]');
  actorSelect.innerHTML = actors.length
    ? actors
        .map(
          (actor) =>
            `<option value="${actor.actorId}">${escapeHtml(actor.name || actor.typeActor)} · ${escapeHtml(actor.deviceName)}</option>`,
        )
        .join("")
    : '<option value="">Chưa có bộ cấp thức ăn</option>';
  document.querySelector('#feed-command-form button[type="submit"]').disabled =
    actors.length === 0;
  await loadFeedHistory();
}

async function loadFeedHistory() {
  const summary = document.querySelector("#feed-device-summary");
  const records = document.querySelector("#feed-record-list");
  if (!summary || !records) return;
  summary.innerHTML = '<div class="empty-state">Đang tải thống kê...</div>';
  records.innerHTML = '<div class="empty-state">Đang tải lịch sử...</div>';
  const params = new URLSearchParams({ period: feedPeriod });
  if (state.farmId) params.set("farmId", String(state.farmId));
  const deviceId = document.querySelector("#feed-device-filter").value;
  if (deviceId) params.set("deviceId", deviceId);
  try {
    const result = await api(`/api/feeds?${params}`);
    document.querySelector("#feed-total-amount").textContent =
      `${Number(result.totalAmount || 0).toLocaleString("vi-VN")} kg`;
    document.querySelector("#feed-total-count").textContent = String(
      result.feedCount || 0,
    );
    summary.innerHTML = result.byDevice.length
      ? result.byDevice
          .map(
            (item) => `<article class="feed-device-item">
              <strong>${escapeHtml(item.deviceName)}</strong>
              <span>${Number(item.totalAmount || 0).toLocaleString("vi-VN")} kg</span>
              <small>${Number(item.feedCount || 0)} lần cấp</small>
            </article>`,
          )
          .join("")
      : '<div class="empty-state">Chưa có dữ liệu cấp thức ăn trong khoảng này.</div>';
    records.innerHTML = result.records.length
      ? `<table class="data-table"><thead><tr><th>THỜI GIAN</th><th>THIẾT BỊ</th><th>BỘ CẤP</th><th>LƯỢNG</th></tr></thead><tbody>${result.records
          .map(
            (item) => `<tr>
              <td>${new Date(item.createdAt).toLocaleString("vi-VN")}</td>
              <td>${escapeHtml(item.deviceName)}</td>
              <td>${escapeHtml(item.actorName)}</td>
              <td>${Number(item.amount).toLocaleString("vi-VN")} kg</td>
            </tr>`,
          )
          .join("")}</tbody></table>`
      : '<div class="empty-state">Chưa có lần cấp thức ăn nào trong khoảng này.</div>';
  } catch (error) {
    summary.innerHTML = `<div class="empty-state">${escapeHtml(error.message)}</div>`;
    records.innerHTML = "";
  }
}

export function bindFeedEvents() {
  window.addEventListener("feed-updated", loadFeedHistory);
  document.querySelectorAll(".feed-period-button").forEach((button) =>
    button.addEventListener("click", async () => {
      feedPeriod = button.dataset.period;
      document
        .querySelectorAll(".feed-period-button")
        .forEach((item) => item.classList.toggle("is-active", item === button));
      await loadFeedHistory();
    }),
  );
  document
    .querySelector("#feed-device-filter")
    .addEventListener("change", loadFeedHistory);
  document
    .querySelector("#feed-command-form")
    .addEventListener("submit", async (event) => {
      event.preventDefault();
      const form = event.currentTarget;
      try {
        const result = await api("/api/feeds/command", {
          method: "POST",
          body: JSON.stringify({
            actorId: Number(form.elements.actorId.value),
            load: Number(form.elements.load.value),
          }),
        });
        form.reset();
        notify(result.message, true);
      } catch (error) {
        notify(error.message);
      }
    });
}
