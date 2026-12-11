const PAGE_SIZE = 10;

let currentPage = 0;
let totalPages = 0;
let editingBoardId = null;

const boardList = document.getElementById("board-list");
const pageInfo = document.getElementById("page-info");
const statusEl = document.getElementById("status");
const prevBtn = document.getElementById("prev-page");
const nextBtn = document.getElementById("next-page");
const addBtn = document.getElementById("add-board-btn");
const overlay = document.getElementById("modal-overlay");
const modalTitle = document.getElementById("modal-title");
const form = document.getElementById("board-form");
const nameInput = document.getElementById("board-name");
const submitBtn = document.getElementById("modal-submit");
const cancelBtn = document.getElementById("modal-cancel");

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

async function loadBoards() {
  statusEl.textContent = "";
  try {
    const response = await api("/api/boards?page=" + currentPage + "&size=" + PAGE_SIZE);
    const data = await response.json();
    totalPages = data.totalPages;
    if (currentPage > 0 && currentPage >= totalPages) {
      currentPage = Math.max(totalPages - 1, 0);
      return loadBoards();
    }
    renderBoards(data.content);
    renderPagination();
  } catch (error) {
    statusEl.textContent = "Не удалось загрузить список досок: " + error.message;
  }
}

function renderBoards(boards) {
  boardList.innerHTML = "";
  if (boards.length === 0) {
    const li = document.createElement("li");
    li.className = "empty";
    li.textContent = "Нет ни одной доски";
    boardList.appendChild(li);
    return;
  }
  for (const board of boards) {
    const li = document.createElement("li");
    li.className = "board-item";

    const link = document.createElement("a");
    link.href = "/board/" + board.id;
    link.className = "board-name";
    link.textContent = board.name;

    const renameBtn = document.createElement("button");
    renameBtn.type = "button";
    renameBtn.textContent = "Переименовать";
    renameBtn.addEventListener("click", () => openModal(board));

    const deleteBtn = document.createElement("button");
    deleteBtn.type = "button";
    deleteBtn.className = "danger";
    deleteBtn.textContent = "Удалить";
    deleteBtn.addEventListener("click", () => deleteBoard(board));

    li.append(link, renameBtn, deleteBtn);
    boardList.appendChild(li);
  }
}

function renderPagination() {
  pageInfo.textContent = totalPages === 0 ? "Нет досок" : (currentPage + 1) + " / " + totalPages;
  prevBtn.disabled = currentPage <= 0;
  nextBtn.disabled = currentPage >= totalPages - 1;
}

function openModal(board) {
  editingBoardId = board ? board.id : null;
  modalTitle.textContent = board ? "Переименовать доску" : "Новая доска";
  nameInput.value = board ? board.name : "";
  overlay.classList.remove("hidden");
  nameInput.focus();
}

function closeModal() {
  overlay.classList.add("hidden");
  editingBoardId = null;
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  const name = nameInput.value.trim();
  if (!name) {
    return;
  }
  submitBtn.disabled = true;
  try {
    if (editingBoardId) {
      await api("/api/boards/" + editingBoardId, {
        method: "PUT",
        body: JSON.stringify({ name: name }),
      });
    } else {
      await api("/api/boards", {
        method: "POST",
        body: JSON.stringify({ name: name }),
      });
    }
    closeModal();
    await loadBoards();
  } catch (error) {
    statusEl.textContent = error.message;
  } finally {
    submitBtn.disabled = false;
  }
});

async function deleteBoard(board) {
  if (!window.confirm("Удалить доску \"" + board.name + "\"?")) {
    return;
  }
  try {
    await api("/api/boards/" + board.id, { method: "DELETE" });
    if (boardList.querySelectorAll(".board-item").length === 1 && currentPage > 0) {
      currentPage--;
    }
    await loadBoards();
  } catch (error) {
    statusEl.textContent = error.message;
  }
}

addBtn.addEventListener("click", () => openModal(null));
cancelBtn.addEventListener("click", closeModal);

const logoutBtn = document.getElementById("logout-btn");
logoutBtn.addEventListener("click", async () => {
  try {
    await api("/api/auth/logout", { method: "POST" });
  } catch (error) {
    // Redirect to the login page regardless of the logout result.
  }
  window.location.href = "/login";
});
overlay.addEventListener("click", (event) => {
  if (event.target === overlay) {
    closeModal();
  }
});
prevBtn.addEventListener("click", () => {
  if (currentPage > 0) {
    currentPage--;
    loadBoards();
  }
});
nextBtn.addEventListener("click", () => {
  if (currentPage < totalPages - 1) {
    currentPage++;
    loadBoards();
  }
});

loadBoards();