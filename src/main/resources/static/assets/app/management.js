import { api, state, escapeHtml, notify } from "./core.js";
import { loadDashboard } from "./dashboard.js";
import { renderFarmSelect } from "./farms.js";

let selectedDeviceId = null;
let selectedSensorId = null;
let selectedActorId = null;

export function renderManagement() {
  const farmList = document.querySelector("#farm-list");
  if (!farmList) return;

  farmList.innerHTML = state.farms.length
    ? state.farms
        .map(
          (farm) => `<article class="farm-card ${farm.farmId === state.farmId ? "is-selected" : ""}">
            <div class="farm-card-head">
              <span class="farm-mark" aria-hidden="true">⌂</span>
              <span class="small-status">${farm.farmId === state.farmId ? "ĐANG CHỌN" : "KHU VỰC"}</span>
            </div>
            <h3>${escapeHtml(farm.name)}</h3>
            <p>${escapeHtml(farm.location || "Chưa thêm vị trí")}<br>${escapeHtml(farm.description || "")}</p>
            <div class="farm-actions">
              <button type="button" data-farm-open="${farm.farmId}">Xem thiết bị</button>
              <button type="button" data-farm-edit="${farm.farmId}">Sửa</button>
              <button type="button" data-farm-delete="${farm.farmId}">Xóa</button>
            </div>
          </article>`,
        )
        .join("")
    : '<div class="empty-state">Bạn chưa tạo khu vực chuồng nào.</div>';

  const farm = state.farms.find((item) => item.farmId === state.farmId);
  const farmPanel = document.querySelector("#management-devices-panel");
  const devicePanel = document.querySelector("#management-device-detail");
  farmPanel.hidden = !farm;
  devicePanel.hidden = true;
  if (!farm) {
    selectedDeviceId = null;
    selectedSensorId = null;
    selectedActorId = null;
    return;
  }

  document.querySelector("#management-farm-title").textContent =
    `Thiết bị · ${farm.name}`;
  const devices = state.dashboard?.farm?.farmId === farm.farmId
    ? state.dashboard.devices || []
    : [];
  const deviceList = document.querySelector("#management-device-list");
  deviceList.innerHTML = devices.length
    ? `<div class="management-device-grid">${devices
        .map(
          (device) => `<article class="management-device-card ${device.deviceId === selectedDeviceId ? "is-selected" : ""}">
            <div>
              <strong>${escapeHtml(device.name)}</strong>
              <small>${escapeHtml(device.typeDevice)} · ${escapeHtml(device.deviceCode || "Chưa có mã")}</small>
              <p>${escapeHtml(device.note || "Không có ghi chú")}</p>
            </div>
            <div class="management-device-actions">
              <button class="secondary-button" type="button" data-device-open="${device.deviceId}">Chi tiết</button>
            </div>
          </article>`,
        )
        .join("")}</div>`
    : '<div class="empty-state">Chuồng này chưa có thiết bị đã ghép.</div>';

  const device = devices.find((item) => item.deviceId === selectedDeviceId);
  if (!device) {
    selectedDeviceId = null;
    selectedSensorId = null;
    selectedActorId = null;
    return;
  }
  devicePanel.hidden = false;
  document.querySelector("#management-device-title").textContent =
    `Chi tiết thiết bị · ${device.name}`;
  const deviceForm = document.querySelector("#management-device-form");
  deviceForm.dataset.deviceId = device.deviceId;
  deviceForm.elements.name.value = device.name || "";
  deviceForm.elements.typeDevice.value = device.typeDevice || "";
  deviceForm.elements.note.value = device.note || "";

  const sensors = (state.dashboard?.sensors || []).filter(
    (sensor) => sensor.deviceId === device.deviceId,
  );
  const actors = (state.dashboard?.actors || []).filter(
    (actor) => actor.deviceId === device.deviceId,
  );
  const selectedSensor = sensors.find((sensor) => sensor.sensorId === selectedSensorId);
  const selectedActor = actors.find((actor) => actor.actorId === selectedActorId);
  if (!selectedSensor) selectedSensorId = null;
  if (!selectedActor) selectedActorId = null;

  document.querySelector("#management-component-list").innerHTML =
    `<section class="management-component-group">
      <div class="panel-heading"><div><p class="eyebrow">CẢM BIẾN</p><h3>Cấu hình cảm biến</h3></div></div>
      ${sensors.length ? `${renderComponentPicker(sensors, "sensor", selectedSensorId)}${selectedSensor ? renderSensor(selectedSensor) : '<div class="empty-state">Chọn cảm biến để xem hoặc chỉnh sửa cấu hình.</div>'}` : '<div class="empty-state">Thiết bị chưa có cảm biến.</div>'}
    </section>
    <section class="management-component-group">
      <div class="panel-heading"><div><p class="eyebrow">THIẾT BỊ CHẤP HÀNH</p><h3>Cấu hình actor</h3></div></div>
      ${actors.length ? `${renderComponentPicker(actors, "actor", selectedActorId)}${selectedActor ? renderActor(selectedActor) : '<div class="empty-state">Chọn actor để xem hoặc chỉnh sửa cấu hình.</div>'}` : '<div class="empty-state">Thiết bị chưa có actor.</div>'}
    </section>`;
}

function renderComponentPicker(items, type, selectedId) {
  const isSensor = type === "sensor";
  const idField = isSensor ? "sensorId" : "actorId";
  const typeField = isSensor ? "typeSensor" : "typeActor";
  const title = isSensor ? "cảm biến" : "actor";
  return `<div class="data-form management-component-picker">
    <label>Chọn ${title}
      <select data-component-select="${type}">
        <option value="">Chọn ${title}...</option>
        ${items.map((item) => {
          const id = item[idField];
          const name = item.name || item[typeField];
          const detail = [item[typeField], item.externalCode].filter(Boolean).join(" · ");
          return `<option value="${id}" ${id === selectedId ? "selected" : ""}>${escapeHtml(name)} · ${escapeHtml(detail)}</option>`;
        }).join("")}
      </select>
    </label>
  </div>`;
}

function renderSensor(sensor) {
  const name = sensor.name || sensor.typeSensor;
  return `<article class="management-component-card">
    <div class="management-component-title">
      <div><strong>${escapeHtml(name)}</strong><small>${escapeHtml(sensor.typeSensor)} · ${escapeHtml(sensor.externalCode || "Chưa có mã")}</small></div>
    </div>
    <form class="data-form form-grid management-name-form" data-sensor-name="${sensor.sensorId}">
      <label>Tên hiển thị<input name="name" maxlength="100" required value="${escapeHtml(name)}"></label>
      <div class="form-actions"><button class="secondary-button" type="submit">Lưu tên</button></div>
    </form>
    <form class="data-form form-grid sensor-alert-form" data-sensor-alert="${sensor.sensorId}">
      <label>Ngưỡng thấp<input name="thresholdMin" type="number" step="any" required value="${sensor.thresholdMin ?? ""}"></label>
      <label>Phục hồi thấp<input name="normalMin" type="number" step="any" required value="${sensor.normalMin ?? ""}"></label>
      <label>Phục hồi cao<input name="normalMax" type="number" step="any" required value="${sensor.normalMax ?? ""}"></label>
      <label>Ngưỡng cao<input name="thresholdMax" type="number" step="any" required value="${sensor.thresholdMax ?? ""}"></label>
      <label>Nhắc lại sau (phút)<input name="alertCooldownMinutes" type="number" min="1" step="1" required value="${sensor.alertCooldownMinutes ?? 120}"></label>
      <div class="form-actions"><button class="primary-button" type="submit">Lưu ngưỡng</button></div>
    </form>
    <p class="panel-note">Ngưỡng hiện tại được điền sẵn để bạn tham chiếu và chỉnh sửa. Điều kiện: thấp &lt; phục hồi thấp ≤ phục hồi cao &lt; cao.</p>
  </article>`;
}

function renderActor(actor) {
  const name = actor.name || actor.typeActor;
  return `<article class="management-component-card management-actor-card">
    <div class="management-component-title">
      <div><strong>${escapeHtml(name)}</strong><small>${escapeHtml(actor.typeActor)} · ${escapeHtml(actor.externalCode || "Chưa có mã")}</small></div>
      <span class="small-status">${Number(actor.status) === 1 ? "ĐANG BẬT" : "ĐANG TẮT"}</span>
    </div>
    <form class="data-form form-grid management-name-form" data-actor-name="${actor.actorId}">
      <label>Tên hiển thị<input name="name" maxlength="100" required value="${escapeHtml(name)}"></label>
      <div class="form-actions"><button class="secondary-button" type="submit">Lưu tên</button></div>
    </form>
  </article>`;
}

function openFarmForm(farm = null) {
  state.editingFarmId = farm?.farmId || null;
  const form = document.querySelector("#farm-form");
  form.reset();
  if (farm) {
    form.elements.name.value = farm.name || "";
    form.elements.location.value = farm.location || "";
    form.elements.description.value = farm.description || "";
  }
  document.querySelector("#farm-form-title").textContent = farm
    ? "Cập nhật khu vực"
    : "Thêm khu vực chuồng";
  document.querySelector("#farm-form-panel").hidden = false;
  form.scrollIntoView({ behavior: "smooth", block: "nearest" });
}

async function refreshManagement() {
  await loadDashboard();
  renderManagement();
}

export function bindManagementEvents() {
  document.querySelector("#add-farm-button").addEventListener("click", () => openFarmForm());
  document.querySelector("#cancel-farm-button").addEventListener("click", () => {
    document.querySelector("#farm-form-panel").hidden = true;
  });
  document.querySelector("#farm-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const payload = Object.fromEntries(new FormData(form));
    const editingId = state.editingFarmId;
    try {
      const saved = await api(editingId ? `/api/farms/${editingId}` : "/api/farms", {
        method: editingId ? "PUT" : "POST",
        body: JSON.stringify(payload),
      });
      if (!editingId) state.farmId = saved.farmId;
      document.querySelector("#farm-form-panel").hidden = true;
      state.farms = await api("/api/farms");
      renderFarmSelect();
      await refreshManagement();
      notify(editingId ? "Đã cập nhật khu vực." : "Đã tạo khu vực mới.", true);
    } catch (error) {
      notify(error.message);
    }
  });
  document.querySelector("#farm-list").addEventListener("click", async (event) => {
    const open = event.target.closest("[data-farm-open]");
    const edit = event.target.closest("[data-farm-edit]");
    const remove = event.target.closest("[data-farm-delete]");
    if (open) {
      state.farmId = Number(open.dataset.farmOpen);
      selectedDeviceId = null;
      selectedSensorId = null;
      selectedActorId = null;
      renderFarmSelect();
      await refreshManagement();
    } else if (edit) {
      openFarmForm(state.farms.find((farm) => farm.farmId === Number(edit.dataset.farmEdit)));
    } else if (remove) {
      const farm = state.farms.find((item) => item.farmId === Number(remove.dataset.farmDelete));
      if (!farm || !window.confirm(`Xóa khu vực “${farm.name}” và dữ liệu thiết bị liên quan?`)) return;
      try {
        await api(`/api/farms/${farm.farmId}`, { method: "DELETE" });
        if (state.farmId === farm.farmId) state.farmId = null;
        selectedDeviceId = null;
        selectedSensorId = null;
        selectedActorId = null;
        state.farms = await api("/api/farms");
        renderFarmSelect();
        if (!state.farmId) state.farmId = state.farms[0]?.farmId || null;
        renderFarmSelect();
        await refreshManagement();
        notify("Đã xóa khu vực.", true);
      } catch (error) {
        notify(error.message);
      }
    }
  });

  document.querySelector("#management-device-list").addEventListener("click", (event) => {
    const open = event.target.closest("[data-device-open]");
    if (open) {
      const nextDeviceId = Number(open.dataset.deviceOpen);
      if (nextDeviceId !== selectedDeviceId) {
        selectedSensorId = null;
        selectedActorId = null;
      }
      selectedDeviceId = nextDeviceId;
      renderManagement();
      document.querySelector("#management-device-detail").scrollIntoView({
        behavior: "smooth",
        block: "start",
      });
    }
  });

  document.querySelector("#management-component-list").addEventListener("change", (event) => {
    const select = event.target.closest("[data-component-select]");
    if (!select) return;
    const id = Number(select.value) || null;
    if (select.dataset.componentSelect === "sensor") selectedSensorId = id;
    else selectedActorId = id;
    renderManagement();
  });

  document.querySelector("#management-device-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const payload = {
      farmId: state.farmId,
      name: form.elements.name.value,
      typeDevice: form.elements.typeDevice.value,
      note: form.elements.note.value,
    };
    try {
      await api(`/api/devices/${form.dataset.deviceId}`, {
        method: "PUT",
        body: JSON.stringify(payload),
      });
      await refreshManagement();
      notify("Đã cập nhật thông tin thiết bị.", true);
    } catch (error) {
      notify(error.message);
    }
  });

  document.querySelector("#management-component-list").addEventListener("submit", async (event) => {
    const form = event.target.closest("form");
    if (!form) return;
    event.preventDefault();
    try {
      if (form.matches("[data-sensor-name]")) {
        await api(`/api/sensors/${form.dataset.sensorName}/name`, {
          method: "PUT",
          body: JSON.stringify({ name: form.elements.name.value }),
        });
        await refreshManagement();
        notify("Đã đổi tên cảm biến.", true);
      } else if (form.matches("[data-actor-name]")) {
        await api(`/api/actors/${form.dataset.actorName}/name`, {
          method: "PUT",
          body: JSON.stringify({ name: form.elements.name.value }),
        });
        await refreshManagement();
        notify("Đã đổi tên actor.", true);
      } else if (form.matches("[data-sensor-alert]")) {
        const payload = Object.fromEntries(new FormData(form));
        for (const field of ["thresholdMin", "normalMin", "normalMax", "thresholdMax", "alertCooldownMinutes"]) {
          payload[field] = Number(payload[field]);
        }
        const saved = await api(`/api/sensors/${form.dataset.sensorAlert}/alert-config`, {
          method: "PUT",
          body: JSON.stringify(payload),
        });
        Object.assign(
          state.dashboard?.sensors.find((item) => item.sensorId === saved.sensorId) || {},
          saved,
        );
        renderManagement();
        notify("Đã lưu ngưỡng cảnh báo.", true);
      }
    } catch (error) {
      notify(error.message);
    }
  });

  document.querySelector("#claim-device-button").addEventListener("click", () => {
    document.querySelector("#claim-device-form [name=farmId]").value = state.farmId || "";
    document.querySelector("#claim-device-panel").hidden = false;
  });
  document.querySelector("#cancel-claim-button").addEventListener("click", () => {
    document.querySelector("#claim-device-panel").hidden = true;
  });
  document.querySelector("#claim-device-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const payload = Object.fromEntries(new FormData(form));
    payload.farmId = Number(payload.farmId);
    try {
      await api("/api/devices/claim", { method: "POST", body: JSON.stringify(payload) });
      form.reset();
      document.querySelector("#claim-device-panel").hidden = true;
      await refreshManagement();
      notify("Đã ghép thiết bị vào chuồng.", true);
    } catch (error) {
      notify(error.message);
    }
  });
}
