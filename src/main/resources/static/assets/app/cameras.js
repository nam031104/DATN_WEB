import "./ai-camera.js";

export function bindCameraEvents() {
  const dialog = document.querySelector("#camera-dialog");
  document.querySelector("#camera-grid").addEventListener("click", event => {
    const placeholder = event.target.closest("[data-camera]");
    if (!placeholder) return;
    dialog.querySelector("#camera-dialog-title").textContent =
      `Camera ${placeholder.dataset.camera.padStart(2, "0")}`;
    const stage = dialog.querySelector(".video-stage");
    stage.textContent = "Camera chưa được ghép thiết bị. Hãy cấp mã camera trong Quản lý khu vực.";
    dialog.showModal();
  });
  dialog.addEventListener("click", event => {
    if (event.target === dialog) dialog.close();
  });
}
