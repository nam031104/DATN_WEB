import { api, state, escapeHtml, notify } from "./core.js";

function isFeedActor(actorType) {
  return String(actorType || "").trim().toUpperCase() === "FEED";
}

function renderActorOptions() {
  const actors = state.dashboard?.actors || [];
  return actors.length
    ? actors
        .map(
          (actor) =>
            `<option value="${actor.actorId}">${escapeHtml(actor.name || actor.typeActor)} · ${escapeHtml(actor.deviceName)}</option>`,
        )
        .join("")
    : '<option value="">Chưa có thiết bị chấp hành</option>';
}

function localDateValue(date = new Date()) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function syncScheduleFields(form) {
  const once = form.elements.repeatType.value === "ONCE";
  const dateField = form.querySelector("[data-schedule-date-field]");
  const dateInput = dateField.querySelector("input");
  const timeInput = form.elements.executionTime;
  const earliest = new Date();
  earliest.setSeconds(0, 0);
  earliest.setMinutes(earliest.getMinutes() + 1);
  const earliestDate = localDateValue(earliest);
  dateField.hidden = !once;
  dateInput.required = once;
  dateInput.min = earliestDate;
  if (once && dateInput.value === earliestDate) {
    timeInput.min = `${String(earliest.getHours()).padStart(2, "0")}:${String(earliest.getMinutes()).padStart(2, "0")}`;
  } else {
    timeInput.removeAttribute("min");
  }

  const actor = (state.dashboard?.actors || []).find(
    (item) => item.actorId === Number(form.elements.actorId.value),
  );
  const feed = isFeedActor(actor?.typeActor);
  const statusField = form.querySelector("[data-schedule-status-field]");
  const amountField = form.querySelector("[data-schedule-feed-amount-field]");
  statusField.hidden = feed;
  statusField.querySelector("select").required = !feed;
  amountField.hidden = !feed;
  amountField.querySelector("input").required = feed;
}

function formatExecutionDate(date) {
  if (!date) return "";
  const [year, month, day] = date.split("-");
  return `${day}/${month}/${year}`;
}

function renderScheduleRow(item) {
  const once = item.repeatType === "ONCE";
  const action = isFeedActor(item.actorType)
    ? `Cho ăn · ${item.feedAmount == null ? "Chưa có lượng" : `${escapeHtml(item.feedAmount)} kg`}`
    : item.status === 1
      ? "Bật"
      : "Tắt";
  const when = once
    ? `${formatExecutionDate(item.executionDate)} · ${escapeHtml(item.executionTime)}`
    : escapeHtml(item.executionTime);
  const repeat = once
    ? `1 lần${item.isExecuted ? " · Đã gửi" : ""}`
    : "Hằng ngày";
  return `<tr>
    <td>${escapeHtml(item.actorName || item.actorType)} · ${escapeHtml(item.deviceName)}</td>
    <td>${when}</td>
    <td>${repeat}</td>
    <td>${action}</td>
    <td>${escapeHtml(item.note || "")}</td>
    <td><button class="table-action" type="button" data-schedule-delete="${item.scheduleId}">Xóa</button></td>
  </tr>`;
}

export async function renderSchedules() {
  const target = document.querySelector("#schedule-list");
  const form = document.querySelector("#schedule-form");
  form.elements.actorId.innerHTML = renderActorOptions();
  syncScheduleFields(form);
  try {
    const schedules = await api("/api/schedules");
    target.innerHTML = schedules.length
      ? `<table class="data-table"><thead><tr><th>THIẾT BỊ</th><th>THỜI ĐIỂM</th><th>NHẮC LẠI</th><th>HÀNH ĐỘNG</th><th>GHI CHÚ</th><th></th></tr></thead><tbody>${schedules.map(renderScheduleRow).join("")}</tbody></table>`
      : '<div class="empty-state">Chưa có lịch điều khiển nào.</div>';
  } catch (error) {
    target.innerHTML = `<div class="empty-state">${escapeHtml(error.message)}</div>`;
  }
}

export function bindScheduleEvents() {
  document.querySelector("#add-schedule-button").addEventListener("click", () => {
    const form = document.querySelector("#schedule-form");
    form.reset();
    form.elements.actorId.innerHTML = renderActorOptions();
    syncScheduleFields(form);
    document.querySelector("#schedule-form-panel").hidden = false;
    document
      .querySelector("#schedule-form-panel")
      .scrollIntoView({ behavior: "smooth", block: "nearest" });
  });
  document
    .querySelector("#schedule-form [name=actorId]")
    .addEventListener("change", (event) => {
      syncScheduleFields(event.currentTarget.form);
    });
  document
    .querySelector("#schedule-form [name=repeatType]")
    .addEventListener("change", (event) => {
      syncScheduleFields(event.currentTarget.form);
    });
  document
    .querySelector("#schedule-form [name=executionDate]")
    .addEventListener("change", (event) => {
      syncScheduleFields(event.currentTarget.form);
    });
  document
    .querySelector("#cancel-schedule-button")
    .addEventListener("click", () => {
      document.querySelector("#schedule-form-panel").hidden = true;
    });
  document
    .querySelector("#schedule-form")
    .addEventListener("submit", async (event) => {
      event.preventDefault();
      const form = event.currentTarget;
      const values = Object.fromEntries(new FormData(form));
      const actor = (state.dashboard?.actors || []).find(
        (item) => item.actorId === Number(values.actorId),
      );
      const payload = {
        actorId: Number(values.actorId),
        executionTime: values.executionTime,
        repeatType: values.repeatType,
        note: values.note || null,
      };
      if (payload.repeatType === "ONCE") payload.executionDate = values.executionDate;
      if (isFeedActor(actor?.typeActor)) {
        payload.feedAmount = Number(values.feedAmount);
      } else {
        payload.status = Number(values.status);
      }
      try {
        await api("/api/schedules", {
          method: "POST",
          body: JSON.stringify(payload),
        });
        form.reset();
        syncScheduleFields(form);
        document.querySelector("#schedule-form-panel").hidden = true;
        await renderSchedules();
        notify(payload.repeatType === "ONCE"
          ? "Đã tạo lịch chạy một lần."
          : "Đã tạo lịch điều khiển hằng ngày.", true);
      } catch (error) {
        notify(error.message);
      }
    });
  document
    .querySelector("#schedule-list")
    .addEventListener("click", async (event) => {
      const button = event.target.closest("[data-schedule-delete]");
      if (!button || !window.confirm("Xóa lịch điều khiển này?")) return;
      try {
        await api(`/api/schedules/${button.dataset.scheduleDelete}`, {
          method: "DELETE",
        });
        await renderSchedules();
        notify("Đã xóa lịch.", true);
      } catch (error) {
        notify(error.message);
      }
    });
}
