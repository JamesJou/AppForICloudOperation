// Photo library page: shows the library 10 photos at a time, with Previous / Next,
// and lets the user open, download, upload and delete photos.

const API = "/api/library/photos";
const PAGE_SIZE = 10;

const $ = (id) => document.getElementById(id);
const grid = $("photos");
const pagers = [...document.querySelectorAll(".pager")];

let page = 1;   // 1-based
let total = 0;

// ---------- small helpers ----------

// Builds an element; string children are inserted as text, never as HTML.
function el(tag, className, ...children) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  for (const child of children) {
    if (child !== null && child !== undefined && child !== "") node.append(child);
  }
  return node;
}

function showMessage(text, isError) {
  const box = $("message");
  box.textContent = text;
  box.className = "message " + (isError ? "error" : "ok");
}

function hideMessage() {
  $("message").className = "message hidden";
}

function formatSize(bytes) {
  if (bytes < 1024) return bytes + " B";
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(0) + " KB";
  if (bytes < 1024 * 1024 * 1024) return (bytes / 1024 / 1024).toFixed(1) + " MB";
  return (bytes / 1024 / 1024 / 1024).toFixed(2) + " GB";
}

function formatDate(value) {
  const date = new Date(value);
  return isNaN(date) ? value : date.toLocaleString(undefined, { dateStyle: "medium", timeStyle: "short" });
}

function contentUrl(photo, download) {
  return API + "/" + encodeURIComponent(photo.id) + "/content" + (download ? "?download=true" : "");
}

async function errorText(response) {
  try {
    const body = await response.json();
    if (body.message) return body.message;
  } catch {
    // not JSON
  }
  return "The server answered " + response.status + ".";
}

function pageCount() {
  return Math.max(1, Math.ceil(total / PAGE_SIZE));
}

// ---------- rendering ----------

function renderPreview(photo) {
  const preview = el("div", "preview");
  const url = contentUrl(photo, false);

  if (photo.previewable && photo.kind === "video") {
    const video = document.createElement("video");
    video.src = url;
    video.controls = true;
    video.preload = "metadata";
    video.setAttribute("aria-label", photo.name);
    video.addEventListener("error", () =>
      preview.replaceChildren(el("div", "note", el("div", "badge", "Video"), el("div", null, "This browser can't play it. Use Download."))));
    preview.append(video);
  } else if (photo.previewable) {
    const img = document.createElement("img");
    img.src = url;
    img.alt = photo.name;
    img.loading = "lazy";
    img.decoding = "async";
    img.addEventListener("error", () =>
      preview.replaceChildren(el("div", "note", "The picture could not be loaded.")));
    preview.append(img);
  } else {
    // For example HEIC: most browsers on Windows cannot show it.
    const type = photo.name.includes(".") ? photo.name.split(".").pop().toUpperCase() : "File";
    preview.append(el("div", "note", el("div", "badge", type), el("div", null, "No preview in this browser. Use Download.")));
  }
  return preview;
}

function renderPhoto(photo) {
  const meta = formatDate(photo.lastModified) + " · " + formatSize(photo.sizeBytes);

  const open = el("a", "button small", "Open");
  open.href = contentUrl(photo, false);
  open.target = "_blank";
  open.rel = "noopener";

  const download = el("a", "button small", "Download");
  download.href = contentUrl(photo, true);

  const remove = el("button", "small danger", "Delete");
  remove.type = "button";
  remove.addEventListener("click", () => deletePhoto(photo, remove));

  return el(
    "article",
    "photo",
    renderPreview(photo),
    el("div", "info",
      el("p", "name", photo.name),
      el("p", "meta", meta),
      photo.folder ? el("p", "meta", "Folder: " + photo.folder) : null),
    el("div", "buttons", open, download, remove)
  );
}

function updatePagers() {
  const first = total === 0 ? 0 : (page - 1) * PAGE_SIZE + 1;
  const last = Math.min(page * PAGE_SIZE, total);
  const info = "Page " + page + " of " + pageCount() + " · showing " + first + "–" + last + " of " + total;
  for (const pager of pagers) {
    pager.classList.toggle("hidden", total <= PAGE_SIZE);
    pager.querySelector(".page-info").textContent = info;
    pager.querySelector(".prev-button").disabled = page <= 1;
    pager.querySelector(".next-button").disabled = page >= pageCount();
  }
}

// ---------- loading ----------

async function loadPage() {
  $("summary").textContent = "Loading…";
  grid.replaceChildren();

  try {
    const response = await fetch(API + "?offset=" + (page - 1) * PAGE_SIZE + "&limit=" + PAGE_SIZE);
    if (response.status === 503) {
      // The iCloud Photos folder is missing: send the user to the Connect page.
      location.href = "index.html";
      return;
    }
    if (!response.ok) throw new Error(await errorText(response));
    const result = await response.json();
    total = result.total;

    // A page that no longer exists (photos were deleted): go to the last page.
    if (result.items.length === 0 && total > 0 && page > pageCount()) {
      page = pageCount();
      return loadPage();
    }

    $("summary").textContent = total === 0
      ? "Your library is empty."
      : total + (total === 1 ? " photo or video" : " photos and videos");
    if (total === 0) {
      grid.append(el("p", "empty", "No photos yet. Upload some, or wait for iCloud for Windows to finish syncing."));
    } else {
      grid.append(...result.items.map(renderPhoto));
    }
  } catch (e) {
    total = 0;
    $("summary").textContent = "";
    showMessage("Could not load your photos. " + e.message, true);
  }

  updatePagers();
  history.replaceState(null, "", page > 1 ? "?page=" + page : location.pathname);
}

function goToPage(newPage) {
  if (newPage < 1 || newPage > pageCount() || newPage === page) return;
  page = newPage;
  hideMessage();
  loadPage().then(() => window.scrollTo({ top: 0, behavior: "smooth" }));
}

for (const pager of pagers) {
  pager.querySelector(".prev-button").addEventListener("click", () => goToPage(page - 1));
  pager.querySelector(".next-button").addEventListener("click", () => goToPage(page + 1));
}

$("refresh-button").addEventListener("click", () => {
  hideMessage();
  loadPage();
});

// ---------- deleting ----------

async function deletePhoto(photo, button) {
  const ok = window.confirm(
    "Delete \"" + photo.name + "\"?\n\n" +
    "It will also be deleted from iCloud Photos on all your devices once iCloud for Windows syncs.");
  if (!ok) return;

  button.disabled = true;
  try {
    const response = await fetch(API + "/" + encodeURIComponent(photo.id), { method: "DELETE" });
    if (!response.ok && response.status !== 404) throw new Error(await errorText(response));
    await loadPage();
    showMessage("Deleted \"" + photo.name + "\".", false);
  } catch (e) {
    button.disabled = false;
    showMessage("Could not delete \"" + photo.name + "\". " + e.message, true);
  }
}

// ---------- uploading ----------

$("upload-button").addEventListener("click", () => $("file-input").click());

$("file-input").addEventListener("change", async () => {
  const files = [...$("file-input").files];
  $("file-input").value = "";
  if (files.length === 0) return;

  const form = new FormData();
  files.forEach((file) => form.append("files", file));

  const button = $("upload-button");
  button.disabled = true;
  showMessage("Uploading " + files.length + (files.length === 1 ? " file…" : " files…"), false);
  try {
    const response = await fetch(API, { method: "POST", body: form });
    if (!response.ok) throw new Error(await errorText(response));
    const saved = await response.json();
    page = 1;
    await loadPage();
    showMessage(
      "Added " + saved.length + (saved.length === 1 ? " file" : " files") +
      ". iCloud for Windows will upload " + (saved.length === 1 ? "it" : "them") + " to iCloud.",
      false);
  } catch (e) {
    showMessage("Upload failed. " + e.message, true);
  } finally {
    button.disabled = false;
  }
});

// ---------- start ----------

const startPage = Number(new URLSearchParams(location.search).get("page"));
page = Number.isInteger(startPage) && startPage >= 1 ? startPage : 1;
loadPage();
