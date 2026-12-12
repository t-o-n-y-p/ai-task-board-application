const MAX_COLUMNS = 8;
// specs/entities.md: a card can be placed on at most 2 boards; the attach button hides at the cap.
const MAX_BOARDS = 2;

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

// Card modal elements
const cardOverlay = document.getElementById("card-modal-overlay");
const cardForm = document.getElementById("card-form");
const cardNameInput = document.getElementById("card-name-input");
const cardDescInput = document.getElementById("card-desc");
const cardAssigneeInput = document.getElementById("card-assignee");
const assigneeSuggestions = document.getElementById("assignee-suggestions");
const cardLabelInput = document.getElementById("card-label-input");
const labelSuggestions = document.getElementById("label-suggestions");
const labelChipsEl = document.getElementById("label-chips");
const cardSubmitBtn = document.getElementById("card-submit");
const cardCancelBtn = document.getElementById("card-cancel");
const cardModalTitle = document.getElementById("card-modal-title");

let editingColumnId = null;
let creatingCardForColumnId = null;
let editingCardId = null; // Card being edited in the modal (null = create mode)
let draggedCardId = null; // Card currently dragged over the board (specs/board.md)
let selectedLabels = []; // Array of label name strings chosen for the card

// Full (unfiltered) card order per column id, rebuilt on every render. Used to translate a
// drop slot among the visible cards into a server position while a filter hides some cards.
const fullColumnCards = new Map();

// Live indicator showing where the dragged card will land inside a column.
const dropIndicator = document.createElement("div");
dropIndicator.className = "card-drop-indicator";

// Active filter (specs/board.md «Фильтры»): an assignee name and/or a list of labels.
// The board keeps no local state — it is only applied to the server-rendered cards.
let activeFilter = null;
// Draft filter state while the filter window is open.
let filterLabels = [];

// Filter window elements
const filterBtn = document.getElementById("filter-btn");
const filterOverlay = document.getElementById("filter-modal-overlay");
const filterForm = document.getElementById("filter-form");
const filterAssigneeInput = document.getElementById("filter-assignee");
const filterAssigneeSuggestions = document.getElementById("filter-assignee-suggestions");
const filterLabelInput = document.getElementById("filter-label-input");
const filterLabelSuggestions = document.getElementById("filter-label-suggestions");
const filterLabelChipsEl = document.getElementById("filter-label-chips");
const filterResetBtn = document.getElementById("filter-reset");
const filterCancelBtn = document.getElementById("filter-cancel");

function clearDropIndicator() {
  dropIndicator.remove();
  for (const body of columnsEl.querySelectorAll(".column-body.drag-over")) {
    body.classList.remove("drag-over");
  }
}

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

async function loadBoard() {
  statusEl.textContent = "";
  try {
    const [colRes, cardRes] = await Promise.all([
      api("/api/boards/" + boardId + "/columns"),
      api("/api/boards/" + boardId + "/cards"),
    ]);
    const columns = await colRes.json();
    const cards = await cardRes.json();
    renderColumns(columns, cards);
  } catch (error) {
    if (error.message.includes("not found")) {
      statusEl.textContent = "Доска не найдена. " + error.message;
      addBtn.disabled = true;
    } else {
      statusEl.textContent = "Не удалось загрузить доску: " + error.message;
    }
  }
}

function renderColumns(columns, cards) {
  columnsEl.innerHTML = "";
  fullColumnCards.clear();
  if (columns.length === 0) {
    const empty = document.createElement("p");
    empty.className = "empty";
    empty.textContent = "На доске нет колонок. Добавьте первую колонку.";
    columnsEl.appendChild(empty);
  }
  // Group cards by columnId for efficient lookup
  const cardsByColumn = {};
  for (const card of cards) {
    if (!cardsByColumn[card.columnId]) {
      cardsByColumn[card.columnId] = [];
    }
    cardsByColumn[card.columnId].push(card);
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

    // Card area (also acts as a drop zone for moving cards, specs/board.md)
    const body = document.createElement("div");
    body.className = "column-body";
    body.dataset.columnId = column.id;
    body.addEventListener("dragover", (event) => {
      if (!draggedCardId) return;
      event.preventDefault();
      event.dataTransfer.dropEffect = "move";
      body.classList.add("drag-over");
      // Show exactly where the card will land: between the two cards around the cursor.
      const position = getInsertionIndex(body, event.clientY);
      const cards = [...body.querySelectorAll(".card:not(.dragging)")];
      const nextCard = cards[position] || null;
      if (dropIndicator.parentElement !== body || dropIndicator.nextSibling !== nextCard) {
        body.insertBefore(dropIndicator, nextCard);
      }
    });
    body.addEventListener("dragleave", (event) => {
      if (!body.contains(event.relatedTarget)) {
        body.classList.remove("drag-over");
        if (dropIndicator.parentElement === body) {
          dropIndicator.remove();
        }
      }
    });
    body.addEventListener("drop", async (event) => {
      event.preventDefault();
      clearDropIndicator();
      const cardId = draggedCardId || event.dataTransfer.getData("text/plain");
      if (!cardId) return;
      const visibleIndex = getInsertionIndex(body, event.clientY);
      const position = toServerPosition(column.id, cardId, visibleIndex);
      draggedCardId = null;
      try {
        await api("/api/boards/" + boardId + "/cards/" + cardId + "/move", {
          method: "PUT",
          body: JSON.stringify({ columnId: column.id, position: position }),
        });
        await loadBoard();
      } catch (error) {
        statusEl.textContent = error.message;
      }
    });
    const columnCards = cardsByColumn[column.id] || [];
    fullColumnCards.set(column.id, columnCards);
    let visibleCount = 0;
    for (const card of columnCards) {
      if (activeFilter && !cardMatchesFilter(card)) {
        continue;
      }
      body.appendChild(renderCard(card));
      visibleCount++;
    }
    if (activeFilter) {
      const hiddenCount = columnCards.length - visibleCount;
      if (hiddenCount > 0) {
        const hint = document.createElement("p");
        hint.className = "filter-hint";
        hint.textContent = "Скрыто по фильтру: " + hiddenCount;
        body.appendChild(hint);
      }
    }

    const addCardBtn = document.createElement("button");
    addCardBtn.type = "button";
    addCardBtn.className = "add-card-btn";
    addCardBtn.textContent = "+ Добавить карточку";
    addCardBtn.addEventListener("click", () => openCardModal(column));

    section.append(header, addCardBtn, body);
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

function renderCard(card) {
  const el = document.createElement("div");
  el.className = "card";
  el.title = "Подробнее";
  // Clicking a card shows the details modal (specs/board.md); editing starts from there.
  el.addEventListener("click", () => openCardDetailsModal(card));

  // Drag & drop to move the card between or within columns (specs/board.md). Works with an
  // active filter too: the drop slot among the visible cards is translated into a position
  // against the column's full order (see toServerPosition).
  el.draggable = true;
  el.addEventListener("dragstart", (event) => {
    draggedCardId = card.id;
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", card.id);
    el.classList.add("dragging");
  });
  el.addEventListener("dragend", () => {
    draggedCardId = null;
    el.classList.remove("dragging");
    // The drop may have happened outside any column: never leave the indicator behind.
    clearDropIndicator();
  });

  // Delete button (specs/board.md: delete a card with confirmation). stopPropagation keeps
  // the click from opening the details modal underneath.
  const deleteBtn = document.createElement("button");
  deleteBtn.type = "button";
  deleteBtn.className = "card-delete-btn";
  deleteBtn.title = "Удалить";
  deleteBtn.textContent = "✕";
  deleteBtn.addEventListener("click", (event) => {
    event.stopPropagation();
    deleteCard(card);
  });
  el.appendChild(deleteBtn);

  const nameEl = document.createElement("p");
  nameEl.className = "card-name";
  nameEl.textContent = card.name;
  el.appendChild(nameEl);

  const meta = document.createElement("div");
  meta.className = "card-meta";

  if (card.assigneeName) {
    const assigneeEl = document.createElement("span");
    assigneeEl.className = "card-assignee";
    assigneeEl.textContent = "👤 " + card.assigneeName;
    meta.appendChild(assigneeEl);
  }

  if (card.labels && card.labels.length > 0) {
    const maxVisible = 5;
    const visible = card.labels.slice(0, maxVisible);
    const extra = card.labels.length - maxVisible;
    for (const label of visible) {
      const labelEl = document.createElement("span");
      labelEl.className = "card-label";
      labelEl.textContent = label;
      meta.appendChild(labelEl);
    }
    if (extra > 0) {
      const extraEl = document.createElement("span");
      extraEl.className = "card-label card-label-extra";
      extraEl.textContent = "+" + extra;
      meta.appendChild(extraEl);
    }
  }

  el.appendChild(meta);
  return el;
}

/** Deletes the card after confirmation, then refetches the board (specs/board.md). */
async function deleteCard(card) {
  if (!window.confirm("Удалить карточку \"" + card.name + "\"?")) {
    return;
  }
  try {
    await api("/api/boards/" + boardId + "/cards/" + card.id, { method: "DELETE" });
    await loadBoard();
  } catch (error) {
    statusEl.textContent = error.message;
  }
}

/**
 * Returns the index the dragged card would occupy if dropped at the given viewport Y coordinate,
 * computed against the visible cards of the column (excluding the dragged one).
 */
function getInsertionIndex(body, y) {
  const cards = [...body.querySelectorAll(".card:not(.dragging)")];
  for (let i = 0; i < cards.length; i++) {
    const rect = cards[i].getBoundingClientRect();
    if (y < rect.top + rect.height / 2) {
      return i;
    }
  }
  return cards.length;
}

/**
 * Translates a drop slot among the visible cards of a column into a position in the column's
 * full (unfiltered) order, so cards can be moved while a filter hides some of them. The card
 * lands right before the visible card under the drop point, or at the end of the column when
 * dropped past the last visible one; hidden cards keep their slots. Without an active filter
 * this is exactly the visible index.
 */
function toServerPosition(columnId, draggedCardId_, visibleIndex) {
  const full = (fullColumnCards.get(columnId) || []).filter((c) => c.id !== draggedCardId_);
  const visible = full.filter((card) => cardMatchesFilter(card));
  if (visible.length === 0) {
    return 0;
  }
  if (visibleIndex >= visible.length) {
    return full.length;
  }
  const boundary = visible[visibleIndex];
  return full.findIndex((c) => c.id === boundary.id);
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
    await loadBoard();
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
    await loadBoard();
  } catch (error) {
    statusEl.textContent = error.message;
  }
}

// --- Card details modal (specs/board.md: click shows detailed info) ---

const cardDetailsOverlay = document.getElementById("card-details-overlay");
const cardDetailsTitle = document.getElementById("card-details-title");
const cardDetailsName = document.getElementById("card-details-name");
const cardDetailsDescription = document.getElementById("card-details-description");
const cardDetailsAssignee = document.getElementById("card-details-assignee");
const cardDetailsLabels = document.getElementById("card-details-labels");
const cardDetailsEditBtn = document.getElementById("card-details-edit");
const cardDetailsPlaceBtn = document.getElementById("card-details-place");
const cardDetailsCloseBtn = document.getElementById("card-details-close");

let detailsCard = null; // The card currently shown in the details modal

/**
 * Opens the read-only details modal with the card's full information (name, description,
 * assignee, all labels). The edit form opens only from the "Редактировать" button.
 */
function openCardDetailsModal(card) {
  detailsCard = card;
  cardDetailsTitle.textContent = "Карточка";
  cardDetailsName.textContent = card.name;
  cardDetailsDescription.textContent = card.description && card.description.trim() ? card.description : "—";
  cardDetailsDescription.classList.toggle("empty", !card.description || !card.description.trim());
  cardDetailsAssignee.textContent = card.assigneeName || "—";
  cardDetailsAssignee.classList.toggle("empty", !card.assigneeName);
  cardDetailsLabels.innerHTML = "";
  // The attach button is only offered while the card is below the maximum number of boards
  // (specs/board.md «Карточка на нескольких досках»); the backend rejects attaching anyway.
  cardDetailsPlaceBtn.classList.toggle("hidden", card.boardCount >= MAX_BOARDS);
  if (card.labels && card.labels.length > 0) {
    // All labels are shown here, unlike on the card itself which caps them at 5.
    for (const label of card.labels) {
      const labelEl = document.createElement("span");
      labelEl.className = "card-label";
      labelEl.textContent = label;
      cardDetailsLabels.appendChild(labelEl);
    }
  } else {
    cardDetailsLabels.textContent = "—";
  }
  cardDetailsLabels.classList.toggle("empty", !card.labels || card.labels.length === 0);
  cardDetailsOverlay.classList.remove("hidden");
}

function closeCardDetailsModal() {
  cardDetailsOverlay.classList.add("hidden");
  detailsCard = null;
}

cardDetailsCloseBtn.addEventListener("click", closeCardDetailsModal);
cardDetailsOverlay.addEventListener("click", (event) => {
  if (event.target === cardDetailsOverlay) {
    closeCardDetailsModal();
  }
});
cardDetailsEditBtn.addEventListener("click", () => {
  const card = detailsCard;
  closeCardDetailsModal();
  if (card) {
    openCardModal(null, card);
  }
});

// --- Attach a card to another board (specs/board.md «Карточка на нескольких досках») ---

const placeOverlay = document.getElementById("place-modal-overlay");
const placeForm = document.getElementById("place-form");
const placeBoardInput = document.getElementById("place-board-input");
const placeBoardSuggestions = document.getElementById("place-board-suggestions");
const placeColumnSelect = document.getElementById("place-column-select");
const placeSubmitBtn = document.getElementById("place-submit");
const placeCancelBtn = document.getElementById("place-cancel");

let placeCard = null; // The card being attached to another board
let placeBoardId = null; // Board selected in the modal (null until a suggestion is picked)

/**
 * Opens the attach modal for the given card. The board field is an autocomplete: typing sends
 * a prefix query, the list never shows more than 5 boards (backend limit) and excludes the
 * current one. After a board is picked its columns load into the dropdown in position order.
 */
function openPlaceModal(card) {
  placeCard = card;
  placeBoardId = null;
  placeBoardInput.value = "";
  placeColumnSelect.innerHTML = "";
  placeColumnSelect.disabled = true;
  hideSuggestions(placeBoardSuggestions);
  placeOverlay.classList.remove("hidden");
  placeBoardInput.focus();
}

function closePlaceModal() {
  placeOverlay.classList.add("hidden");
  placeCard = null;
  placeBoardId = null;
}

cardDetailsPlaceBtn.addEventListener("click", () => {
  const card = detailsCard;
  if (!card) return;
  closeCardDetailsModal();
  openPlaceModal(card);
});
placeCancelBtn.addEventListener("click", closePlaceModal);
placeOverlay.addEventListener("click", (event) => {
  if (event.target === placeOverlay) {
    closePlaceModal();
  }
});

// Board name autocomplete for the attach modal: prefix suggestions, current board excluded
// (the backend does not allow attaching a card to a board it is already placed on anyway).
let placeBoardDebounce = null;
placeBoardInput.addEventListener("input", () => {
  placeBoardId = null; // Any edit invalidates the previously picked board and its columns
  placeColumnSelect.innerHTML = "";
  placeColumnSelect.disabled = true;
  clearTimeout(placeBoardDebounce);
  const prefix = placeBoardInput.value.trim();
  if (!prefix) {
    hideSuggestions(placeBoardSuggestions);
    return;
  }
  placeBoardDebounce = setTimeout(async () => {
    try {
      const res = await api(
        "/api/boards/suggestions?prefix=" +
          encodeURIComponent(prefix) +
          "&excludeBoardId=" +
          encodeURIComponent(boardId),
      );
      const boards = await res.json();
      showSuggestions(
        placeBoardSuggestions,
        boards.map((b) => ({ text: b.name, value: b.id })),
        (id) => {
          const board = boards.find((b) => b.id === id);
          placeBoardInput.value = board ? board.name : "";
          placeBoardId = id;
          hideSuggestions(placeBoardSuggestions);
          loadPlaceColumns(id);
        },
      );
    } catch (error) {
      hideSuggestions(placeBoardSuggestions);
    }
  }, 200);
});
placeBoardInput.addEventListener("blur", () => {
  setTimeout(() => hideSuggestions(placeBoardSuggestions), 150);
});

/** Loads the columns of the picked board into the dropdown, in position order. */
async function loadPlaceColumns(targetBoardId) {
  try {
    const res = await api("/api/boards/" + targetBoardId + "/columns");
    const columns = await res.json();
    placeColumnSelect.innerHTML = "";
    for (const column of columns) {
      const option = document.createElement("option");
      option.value = column.id;
      option.textContent = column.name;
      placeColumnSelect.appendChild(option);
    }
    placeColumnSelect.disabled = columns.length === 0;
  } catch (error) {
    statusEl.textContent = error.message;
  }
}

placeForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (!placeCard || !placeBoardId) {
    return;
  }
  const columnId = placeColumnSelect.value;
  if (!columnId) {
    return;
  }
  placeSubmitBtn.disabled = true;
  try {
    await api("/api/boards/" + boardId + "/cards/" + placeCard.id + "/place", {
      method: "POST",
      body: JSON.stringify({ targetBoardId: placeBoardId, targetColumnId: columnId }),
    });
    closePlaceModal();
    await loadBoard();
  } catch (error) {
    statusEl.textContent = error.message;
  } finally {
    placeSubmitBtn.disabled = false;
  }
});

// --- Card creation/editing modal ---

/**
 * Opens the card modal. With a column: create mode for that column.
 * With a card (and column = null): edit mode, prefilled from the card (specs/board.md).
 */
function openCardModal(column, card) {
  editingCardId = card ? card.id : null;
  creatingCardForColumnId = card ? null : column.id;
  selectedLabels = card && card.labels ? [...card.labels] : [];
  cardNameInput.value = card ? card.name : "";
  cardDescInput.value = card && card.description ? card.description : "";
  cardAssigneeInput.value = card && card.assigneeName ? card.assigneeName : "";
  cardLabelInput.value = "";
  cardModalTitle.textContent = card ? "Редактирование карточки" : "Новая карточка";
  cardSubmitBtn.textContent = card ? "Сохранить" : "Создать";
  renderLabelChips();
  hideSuggestions(assigneeSuggestions);
  hideSuggestions(labelSuggestions);
  cardOverlay.classList.remove("hidden");
  cardNameInput.focus();
}

function closeCardModal() {
  cardOverlay.classList.add("hidden");
  creatingCardForColumnId = null;
  editingCardId = null;
  selectedLabels = [];
}

cardCancelBtn.addEventListener("click", closeCardModal);
cardOverlay.addEventListener("click", (event) => {
  if (event.target === cardOverlay) {
    closeCardModal();
  }
});

cardForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const name = cardNameInput.value.trim();
  if (!name) return;
  cardSubmitBtn.disabled = true;
  const payload = JSON.stringify({
    name: name,
    description: cardDescInput.value.trim() || null,
    assigneeName: cardAssigneeInput.value.trim() || null,
    // Always send the full label list: on update it replaces the card's labels (empty clears them).
    labelNames: selectedLabels,
  });
  try {
    if (editingCardId) {
      await api("/api/boards/" + boardId + "/cards/" + editingCardId, {
        method: "PUT",
        body: payload,
      });
    } else {
      await api("/api/boards/" + boardId + "/columns/" + creatingCardForColumnId + "/cards", {
        method: "POST",
        body: payload,
      });
    }
    closeCardModal();
    await loadBoard();
  } catch (error) {
    statusEl.textContent = error.message;
  } finally {
    cardSubmitBtn.disabled = false;
  }
});

// --- Label chips ---

function renderLabelChips() {
  labelChipsEl.innerHTML = "";
  for (const label of selectedLabels) {
    const chip = document.createElement("span");
    chip.className = "label-chip";
    chip.textContent = label;
    const removeBtn = document.createElement("button");
    removeBtn.type = "button";
    removeBtn.className = "label-chip-remove";
    removeBtn.textContent = "×";
    removeBtn.addEventListener("click", () => {
      selectedLabels = selectedLabels.filter((l) => l !== label);
      renderLabelChips();
    });
    chip.appendChild(removeBtn);
    labelChipsEl.appendChild(chip);
  }
}

function addLabel(labelName) {
  const trimmed = labelName.trim();
  if (trimmed && !selectedLabels.includes(trimmed)) {
    selectedLabels.push(trimmed);
    renderLabelChips();
  }
  cardLabelInput.value = "";
  hideSuggestions(labelSuggestions);
}

// --- Autocomplete suggestions ---

function hideSuggestions(list) {
  list.classList.add("hidden");
  list.innerHTML = "";
}

function showSuggestions(list, items, onSelect) {
  list.innerHTML = "";
  if (items.length === 0) {
    hideSuggestions(list);
    return;
  }
  for (const item of items) {
    const li = document.createElement("li");
    li.textContent = item.text || item;
    if (item.className) li.className = item.className;
    li.addEventListener("mousedown", (e) => {
      e.preventDefault();
      onSelect(item.value || item);
    });
    list.appendChild(li);
  }
  list.classList.remove("hidden");
}

let assigneeDebounce = null;
cardAssigneeInput.addEventListener("input", () => {
  clearTimeout(assigneeDebounce);
  const prefix = cardAssigneeInput.value.trim();
  if (!prefix) {
    hideSuggestions(assigneeSuggestions);
    return;
  }
  assigneeDebounce = setTimeout(async () => {
    try {
      const res = await api("/api/users/suggestions?prefix=" + encodeURIComponent(prefix));
      const users = await res.json();
      showSuggestions(
        assigneeSuggestions,
        users.map((u) => u.name),
        (name) => {
          cardAssigneeInput.value = name;
          hideSuggestions(assigneeSuggestions);
        },
      );
    } catch (error) {
      hideSuggestions(assigneeSuggestions);
    }
  }, 200);
});

cardAssigneeInput.addEventListener("blur", () => {
  setTimeout(() => hideSuggestions(assigneeSuggestions), 150);
});

let labelDebounce = null;
cardLabelInput.addEventListener("input", () => {
  clearTimeout(labelDebounce);
  const prefix = cardLabelInput.value.trim();
  if (!prefix) {
    hideSuggestions(labelSuggestions);
    return;
  }
  labelDebounce = setTimeout(async () => {
    try {
      const res = await api("/api/labels/suggestions?prefix=" + encodeURIComponent(prefix));
      const labels = await res.json();
      const items = labels.map((l) => ({ text: l.name, value: l.name }));
      // Place the "create new label" option above the suggestions (specs/board.md)
      // when the typed text doesn't match an existing label exactly.
      const exactMatch = labels.some((l) => l.name.toLowerCase() === prefix.toLowerCase());
      if (!exactMatch) {
        items.unshift({
          text: "+ Создать метку \"" + prefix + "\"",
          value: prefix,
          className: "new-label",
        });
      }
      showSuggestions(labelSuggestions, items, (value) => {
        addLabel(value);
      });
    } catch (error) {
      hideSuggestions(labelSuggestions);
    }
  }, 200);
});

cardLabelInput.addEventListener("blur", () => {
  setTimeout(() => hideSuggestions(labelSuggestions), 150);
});

cardLabelInput.addEventListener("keydown", (event) => {
  if (event.key === "Enter") {
    event.preventDefault();
    const prefix = cardLabelInput.value.trim();
    if (prefix) {
      addLabel(prefix);
    }
  }
});

// --- Card filtering (specs/board.md «Фильтры») ---

/**
 * Matches a card against the active filter: the assignee (exact, case-insensitive) must match
 * and, when labels are specified, the card must carry at least one of them (OR among labels).
 * An empty card meta (no assignee) never matches any active filter.
 */
function cardMatchesFilter(card) {
  if (!activeFilter) {
    return true;
  }
  if (activeFilter.assignee) {
    const cardAssignee = (card.assigneeName || "").toLowerCase();
    if (!cardAssignee || cardAssignee !== activeFilter.assignee.toLowerCase()) {
      return false;
    }
  }
  if (activeFilter.labels && activeFilter.labels.length > 0) {
    const cardLabels = card.labels || [];
    const match = activeFilter.labels.some((label) =>
      cardLabels.some((cardLabel) => cardLabel.toLowerCase() === label.toLowerCase()),
    );
    if (!match) {
      return false;
    }
  }
  return true;
}

/** Reflects whether a filter is active on the header button. */
function updateFilterButton() {
  filterBtn.classList.toggle("active", !!activeFilter);
}

function openFilterModal() {
  filterAssigneeInput.value = activeFilter ? activeFilter.assignee || "" : "";
  filterLabels = activeFilter && activeFilter.labels ? [...activeFilter.labels] : [];
  filterLabelInput.value = "";
  renderFilterLabelChips();
  hideSuggestions(filterAssigneeSuggestions);
  hideSuggestions(filterLabelSuggestions);
  filterOverlay.classList.remove("hidden");
  filterAssigneeInput.focus();
}

function closeFilterModal() {
  filterOverlay.classList.add("hidden");
}

function applyFilter() {
  const assignee = filterAssigneeInput.value.trim();
  const labels = filterLabels.length > 0 ? [...filterLabels] : null;
  activeFilter = assignee || labels ? { assignee: assignee || null, labels } : null;
  closeFilterModal();
  updateFilterButton();
  loadBoard();
}

function resetFilter() {
  activeFilter = null;
  closeFilterModal();
  updateFilterButton();
  loadBoard();
}

filterBtn.addEventListener("click", openFilterModal);
filterCancelBtn.addEventListener("click", closeFilterModal);
filterOverlay.addEventListener("click", (event) => {
  if (event.target === filterOverlay) {
    closeFilterModal();
  }
});
filterForm.addEventListener("submit", (event) => {
  event.preventDefault();
  applyFilter();
});
filterResetBtn.addEventListener("click", resetFilter);

function renderFilterLabelChips() {
  filterLabelChipsEl.innerHTML = "";
  for (const label of filterLabels) {
    const chip = document.createElement("span");
    chip.className = "label-chip";
    chip.textContent = label;
    const removeBtn = document.createElement("button");
    removeBtn.type = "button";
    removeBtn.className = "label-chip-remove";
    removeBtn.textContent = "×";
    removeBtn.addEventListener("click", () => {
      filterLabels = filterLabels.filter((l) => l !== label);
      renderFilterLabelChips();
    });
    chip.appendChild(removeBtn);
    filterLabelChipsEl.appendChild(chip);
  }
}

function addFilterLabel(labelName) {
  const trimmed = labelName.trim();
  if (trimmed && !filterLabels.includes(trimmed)) {
    filterLabels.push(trimmed);
    renderFilterLabelChips();
  }
  filterLabelInput.value = "";
  hideSuggestions(filterLabelSuggestions);
}

// Assignee autocomplete for the filter window — the same behaviour as in the card modal,
// but without the "create new label" option for labels (specs/board.md «Фильтры»).
let filterAssigneeDebounce = null;
filterAssigneeInput.addEventListener("input", () => {
  clearTimeout(filterAssigneeDebounce);
  const prefix = filterAssigneeInput.value.trim();
  if (!prefix) {
    hideSuggestions(filterAssigneeSuggestions);
    return;
  }
  filterAssigneeDebounce = setTimeout(async () => {
    try {
      const res = await api("/api/users/suggestions?prefix=" + encodeURIComponent(prefix));
      const users = await res.json();
      showSuggestions(
        filterAssigneeSuggestions,
        users.map((u) => u.name),
        (name) => {
          filterAssigneeInput.value = name;
          hideSuggestions(filterAssigneeSuggestions);
        },
      );
    } catch (error) {
      hideSuggestions(filterAssigneeSuggestions);
    }
  }, 200);
});

filterAssigneeInput.addEventListener("blur", () => {
  setTimeout(() => hideSuggestions(filterAssigneeSuggestions), 150);
});

let filterLabelDebounce = null;
filterLabelInput.addEventListener("input", () => {
  clearTimeout(filterLabelDebounce);
  const prefix = filterLabelInput.value.trim();
  if (!prefix) {
    hideSuggestions(filterLabelSuggestions);
    return;
  }
  filterLabelDebounce = setTimeout(async () => {
    try {
      const res = await api("/api/labels/suggestions?prefix=" + encodeURIComponent(prefix));
      const labels = await res.json();
      // No "+ create new label" option here: the filter window only picks existing labels.
      showSuggestions(
        filterLabelSuggestions,
        labels.map((l) => ({ text: l.name, value: l.name })),
        (value) => {
          addFilterLabel(value);
        },
      );
    } catch (error) {
      hideSuggestions(filterLabelSuggestions);
    }
  }, 200);
});

filterLabelInput.addEventListener("blur", () => {
  setTimeout(() => hideSuggestions(filterLabelSuggestions), 150);
});

filterLabelInput.addEventListener("keydown", (event) => {
  if (event.key === "Enter") {
    event.preventDefault();
    const prefix = filterLabelInput.value.trim();
    if (prefix) {
      addFilterLabel(prefix);
    }
  }
});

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
    loadBoard();
  });
  events.addEventListener("cards-changed", () => {
    loadBoard();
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
loadBoard();
openEventStream();