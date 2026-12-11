const loginForm = document.getElementById("login-form");
const loginError = document.getElementById("login-error");
const loginSubmit = document.getElementById("login-submit");
const usernameInput = document.getElementById("username");
const passwordInput = document.getElementById("password");

loginForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const username = usernameInput.value.trim();
  const password = passwordInput.value;
  loginError.textContent = "";

  // Client-side mirror of the backend validation (specs/login.md)
  if (!/^[A-Za-z]{2,16}$/.test(username)) {
    loginError.textContent = "Имя пользователя: от 2 до 16 латинских букв";
    return;
  }
  if (password.length < 8) {
    loginError.textContent = "Пароль: не менее 8 символов";
    return;
  }

  loginSubmit.disabled = true;
  try {
    const response = await fetch(window.API_BASE_URL + "/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      credentials: "include",
      body: JSON.stringify({ username: username, password: password }),
    });
    if (!response.ok) {
      let message = "Ошибка входа (HTTP " + response.status + ")";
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
    window.location.href = "/boards";
  } catch (error) {
    loginError.textContent = error.message;
    loginSubmit.disabled = false;
  }
});