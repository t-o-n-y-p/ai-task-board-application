const MAX_COLUMNS = 8;

const boardId = decodeURIComponent(window.location.pathname.split("/").filter(Boolean).pop());
const boardNameEl = document.getElementById("board-name");
const statusEl = document.getElementById("status");
const columnsEl = document.getElementById("columns");
const addBtn = document.getElementById("add-column-btn");
const overlay = document.getElementById("modal-overlay");
const modalTitle = document.getElementById("modal-title");
const form = document.getElementById("column-form");
const nameInput = document.getElementById("column-name");
const submitBtn = document.getElementById("modal-submit");
const cancelBtn = document.getElementById("modal-cancel");
const connBanner = document.getElementById("conn-banner");

let editingColumnId = null;

async function api(path, options) {
  const response = await fetch(window.API_BASE_URL + path, {
    headers: { "Content-Type": "application/json" },
    credentials: "include",
    ...options,
  });
  if (response.status === 401) {
    // No active session: the user must log in (specs/navigation.md)
    window.location.href = "/login";
    throw new Error("Требуется вход в систему");
  }
  if (!response.ok) {
    let message = "Ошибка запроса (HTTP " + response.status + ")";
    try {
      const body = await response.json();
      if (body && body.message) {
        message = body.message;
      }
    } catch (parseError) {
      // Response has no JSON body; keep the default message.
    }
    throw new Error(message);
  }
  return response;
}

async function loadColumns() {
  statusEl.textContent = "";
  try {
    const response = await api("/api/boards/" + boardId + "/columns");
    const columns = await response.json();
    renderColumns(columns);
  } catch (error) {
    if (error.message.includes("not found")) {
      statusEl.textContent = "Доска не найдена. " + error.message;
      addBtn.disabled = true;
    } else {
      statusEl.textContent = "Не удалось загрузить колонки: " + error.message;
    }
  }
}

function renderColumns(columns) {
  columnsEl.innerHTML = "";
  if (columns.length === 0) {
    const empty = document.createElement("p");
    empty.className = "empty";
    empty.textContent = "На доске нет колонок. Добавьте первую колонку.";
    columnsEl.appendChild(empty);
  }
  for (const column of columns) {
    const section = document.createElement("section");
    section.className = "column";

    const header = document.createElement("div");
    header.className = "column-header";

    const title = document.createElement("h2");
    title.textContent = column.name;

    const renameBtn = document.createElement("button");
    renameBtn.type = "button";
    renameBtn.className = "icon-btn";
    renameBtn.title = "Переименовать";
    renameBtn.textContent = "✎";
    renameBtn.addEventListener("click", () => openModal(column));

    const deleteBtn = document.createElement("button");
    deleteBtn.type = "button";
    deleteBtn.className = "icon-btn danger";
    deleteBtn.title = "Удалить";
    deleteBtn.textContent = "✕";
    deleteBtn.addEventListener("click", () => deleteColumn(column));

    header.append(title, renameBtn, deleteBtn);

    // Card area: card functionality is out of scope for now.
    const body = document.createElement("div");
    body.className = "column-body";

    section.append(header, body);
    columnsEl.appendChild(section);
  }
  addBtn.disabled = columns.length >= MAX_COLUMNS;
  addBtn.title = addBtn.disabled ? "Максимум " + MAX_COLUMNS + " колонок на доске" : "";
}

async function loadBoardName() {
  try {
    const response = await api("/api/boards?page=0&size=100");
    const data = await response.json();
    const board = data.content.find((item) => item.id === boardId);
    if (board) {
      boardNameEl.textContent = board.name;
      document.title = board.name;
    }
  } catch (error) {
    // Keep the default heading if the board list cannot be loaded.
  }
}

function openModal(column) {
  editingColumnId = column ? column.id : null;
  modalTitle.textContent = column ? "Переименовать колонку" : "Новая колонка";
  nameInput.value = column ? column.name : "";
  overlay.classList.remove("hidden");
  nameInput.focus();
}

function closeModal() {
  overlay.classList.add("hidden");
  editingColumnId = null;
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  const name = nameInput.value.trim();
  if (!name) {
    return;
  }
  submitBtn.disabled = true;
  try {
    if (editingColumnId) {
      await api(
        "/api/boards/" + boardId + "/columns/" + editingColumnId,
        { method: "PUT", body: JSON.stringify({ name: name }) },
      );
    } else {
      await api("/api/boards/" + boardId + "/columns", {
        method: "POST",
        body: JSON.stringify({ name: name }),
      });
    }
    closeModal();
    await loadColumns();
  } catch (error) {
    statusEl.textContent = error.message;
  } finally {
    submitBtn.disabled = false;
  }
});

async function deleteColumn(column) {
  if (!window.confirm("Удалить колонку \"" + column.name + "\"?")) {
    return;
  }
  try {
    await api("/api/boards/" + boardId + "/columns/" + column.id, { method: "DELETE" });
    await loadColumns();
  } catch (error) {
    statusEl.textContent = error.message;
  }
}

// Real-time updates and connection status (specs/board.md "Синхронизация").
let restoredTimer = null;

function showConnectionLost() {
  if (restoredTimer !== null) {
    clearTimeout(restoredTimer);
    restoredTimer = null;
  }
  connBanner.textContent = "Нет соединения. Ожидание восстановления…";
  connBanner.className = "conn-banner lost";
}

function showConnectionRestored() {
  if (restoredTimer !== null) {
    clearTimeout(restoredTimer);
  }
  connBanner.textContent = "Соединение восстановлено";
  connBanner.className = "conn-banner restored";
  restoredTimer = setTimeout(() => {
    connBanner.className = "conn-banner hidden";
    restoredTimer = null;
  }, 5000);
}

function openEventStream() {
  const events = new EventSource(
    window.API_BASE_URL + "/api/boards/" + boardId + "/events",
    { withCredentials: true },
  );
  events.addEventListener("columns-changed", () => {
    loadColumns();
  });
  events.onopen = () => {
    // Announce recovery only when the "connection lost" banner is currently shown;
    // the very first successful connection stays silent.
    if (connBanner.classList.contains("lost")) {
      showConnectionRestored();
    }
  };
  events.onerror = () => {
    // An HTTP error (e.g. 401 after the session was invalidated by a backend restart)
    // fires onerror with readyState CLOSED: the browser will never reconnect on its own,
    // so close this stream and reconnect manually (specs/board.md "Синхронизация").
    if (events.readyState === EventSource.CLOSED) {
      events.close();
      reconnectEventStream();
      return;
    }
    // CONNECTING: EventSource reconnects automatically; the banner stays until it does.
    showConnectionLost();
  };
}

let reconnectTimer = null;

function reconnectEventStream() {
  if (reconnectTimer !== null) {
    return;
  }
  showConnectionLost();
  reconnectTimer = setInterval(async () => {
    // Probe the API to decide between retrying and asking the user to log in again.
    // A successful probe means the network is back; a 401 means the session is gone.
    let probe;
    try {
      probe = await api("/api/boards/" + boardId + "/columns");
    } catch (error) {
      // Still unreachable (or a redirect to /login is in flight): keep waiting.
      return;
    }
    if (probe.status === 401) {
      // Session was invalidated (e.g. backend restart): the user must log in again.
      window.location.href = "/login";
      return;
    }
    clearInterval(reconnectTimer);
    reconnectTimer = null;
    // Network recovered: re-establish the stream; onopen clears the banner.
    openEventStream();
  }, 3000);
}

const logoutBtn = document.getElementById("logout-btn");
logoutBtn.addEventListener("click", async () => {
  try {
    await api("/api/auth/logout", { method: "POST" });
  } catch (error) {
    // Redirect to the login page regardless of the logout result.
  }
  window.location.href = "/login";
});

addBtn.addEventListener("click", () => openModal(null));
cancelBtn.addEventListener("click", closeModal);
overlay.addEventListener("click", (event) => {
  if (event.target === overlay) {
    closeModal();
  }
});

loadBoardName();
loadColumns();
openEventStream();