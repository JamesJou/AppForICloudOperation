// Start page: asks the server whether the iCloud Photos folder is there.

const $ = (id) => document.getElementById(id);

async function checkStatus() {
  $("status-text").textContent = "Checking…";
  $("status-dot").className = "dot";
  $("message").className = "message hidden";
  $("check-again").disabled = true;

  try {
    const response = await fetch("/api/library/status");
    if (!response.ok) throw new Error("The server answered " + response.status + ".");
    const status = await response.json();

    $("folder").textContent = status.folder;
    if (status.connected) {
      const n = status.photoCount;
      $("status-dot").className = "dot ok";
      $("status-text").textContent =
        "Connected · " + n + (n === 1 ? " photo or video" : " photos and videos");
      $("open-library").classList.remove("hidden");
      $("setup").classList.add("hidden");
    } else {
      $("status-dot").className = "dot bad";
      $("status-text").textContent = "iCloud Photos folder not found";
      $("open-library").classList.add("hidden");
      $("setup").classList.remove("hidden");
    }
  } catch (e) {
    $("status-dot").className = "dot bad";
    $("status-text").textContent = "Could not check";
    const box = $("message");
    box.textContent = "Could not reach the app's server. " + e.message;
    box.className = "message error";
  } finally {
    $("check-again").disabled = false;
  }
}

$("check-again").addEventListener("click", checkStatus);
checkStatus();
