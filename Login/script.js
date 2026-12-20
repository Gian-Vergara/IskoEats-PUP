const MAX_ATTEMPTS = 3;
const MAX_LEN = 35;
const LOCK_KEY = "iskoeats_login_attempts";

const sharedLoginUrl = new URL(
  window.ISKOEATS_LOGIN_URL || "http://auth.localhost:5500/Login/index.html"
);
if (
  window.location.origin !== sharedLoginUrl.origin ||
  window.location.pathname !== sharedLoginUrl.pathname
) {
  const reason = new URLSearchParams(window.location.search).get("reason");
  if (reason) sharedLoginUrl.searchParams.set("reason", reason);
  window.location.replace(sharedLoginUrl.href);
}

const form = document.getElementById("loginForm");
const email = document.getElementById("email");
const password = document.getElementById("password");
const toggle = document.getElementById("togglePw");
const pwIcon = document.getElementById("pwIcon");
const loginBtn = document.getElementById("loginBtn");
const error = document.getElementById("error");

// Only letters, numbers and  @  .  -  _  +  are allowed
const DISALLOWED = /[^A-Za-z0-9@.\-_+]/g;
const ALLOWED_ONLY = /^[A-Za-z0-9@.\-_+]+$/;
const EMAIL_FORMAT = /^[A-Za-z0-9._+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+$/;

// ---- Attempts counter + 3-minute lockout (kept in localStorage so a refresh doesn't reset it) ----
const LOCK_MS = 3 * 60 * 1000;
const UNLOCK_KEY = "iskoeats_login_unlock_at";
let timer = null;

function getAttempts() {
  try { return parseInt(localStorage.getItem(LOCK_KEY), 10) || 0; } catch { return 0; }
}
function setAttempts(n) {
  try { localStorage.setItem(LOCK_KEY, String(n)); } catch {}
}
function getUnlockAt() {
  try { return parseInt(localStorage.getItem(UNLOCK_KEY), 10) || 0; } catch { return 0; }
}
function setUnlockAt(t) {
  try { t ? localStorage.setItem(UNLOCK_KEY, String(t)) : localStorage.removeItem(UNLOCK_KEY); } catch {}
}
function fmt(ms) {
  const total = Math.ceil(ms / 1000);
  return Math.floor(total / 60) + ":" + String(total % 60).padStart(2, "0");
}
function unlock() {
  clearInterval(timer);
  setAttempts(0);
  setUnlockAt(0);
  email.disabled = password.disabled = loginBtn.disabled = false;
  error.textContent = "";
}
function lockIfNeeded() {
  if (getAttempts() < MAX_ATTEMPTS) return false;
  if (!getUnlockAt()) setUnlockAt(Date.now() + LOCK_MS);
  email.disabled = password.disabled = loginBtn.disabled = true;
  clearInterval(timer);
  const tick = () => {
    const left = getUnlockAt() - Date.now();
    if (left <= 0) return unlock();
    error.textContent = "Too many failed attempts. Login will refresh after 3 minutes. Try again in " + fmt(left) + ".";
  };
  tick();
  timer = setInterval(tick, 1000);
  return true;
}
lockIfNeeded();

const loginReason = new URLSearchParams(window.location.search).get("reason");
if (loginReason === "session-expired") {
  error.textContent = "Your session expired. Please log in again.";
} else if (loginReason === "account-deleted") {
  error.textContent = "This account has been permanently deleted. Please contact support if you need help.";
}

// ---- Strip disallowed characters as the user types / pastes ----
function clean(input) {
  const cleaned = input.value.replace(DISALLOWED, "").slice(0, MAX_LEN);
  if (cleaned !== input.value) {
    input.value = cleaned;
    error.textContent = "Only letters, numbers and @ . - _ + are allowed.";
  }
}
email.addEventListener("input", () => clean(email));

// ---- Show / hide password ----
toggle.addEventListener("click", () => {
  const hidden = password.type === "password";
  password.type = hidden ? "text" : "password";
  // matches the design: eye while hidden, crossed-out eye while shown
  pwIcon.src = hidden ? "assets/eye-invisible.png" : "assets/eye-visible.png";
  toggle.setAttribute("aria-label", hidden ? "Hide password" : "Show password");
});

// ---- Login ----
form.addEventListener("submit", async (e) => {
  e.preventDefault();
  if (lockIfNeeded()) return;

  const e1 = email.value.trim().toLowerCase();
  const p1 = password.value;

  if (e1.length > MAX_LEN || p1.length > MAX_LEN) {
    error.textContent = "Email and password can be at most 35 characters.";
    return;
  }
  if (!ALLOWED_ONLY.test(e1) || !EMAIL_FORMAT.test(e1)) {
    error.textContent = "Enter a valid email, like juandelacruz@gmail.com.";
    return;
  }
  if (p1 === "") {
    error.textContent = "Enter your password.";
    return;
  }
  loginBtn.disabled = true;
  try {
    const handoff = await IskoEatsAuth.login(e1, p1);
    setAttempts(0);
    if (!handoff || typeof handoff.redirectUrl !== "string") {
      throw new Error("The server did not provide a login destination.");
    }

    error.textContent = "";
    window.location.replace(handoff.redirectUrl);
  } catch (loginError) {
    if (loginError.status === 401) {
      const used = getAttempts() + 1;
      setAttempts(used);
      if (!lockIfNeeded()) {
        const left = MAX_ATTEMPTS - used;
        error.textContent = loginError.message + " " + left + " attempt" + (left === 1 ? "" : "s") + " left.";
      }
    } else {
      error.textContent = loginError.message;
    }
  } finally {
    if (!lockIfNeeded()) {
      loginBtn.disabled = false;
    }
  }
});

// X button
document.getElementById("closeBtn").addEventListener("click", () => history.back());

// "Click here" opens the forgot-password card, X goes back to login
const loginCard = document.getElementById("loginCard");
const forgotCard = document.getElementById("forgotCard");

document.getElementById("forgotLink").addEventListener("click", (e) => {
  e.preventDefault();
  loginCard.hidden = true;
  forgotCard.hidden = false;
});

document.getElementById("forgotClose").addEventListener("click", () => {
  forgotCard.hidden = true;
  loginCard.hidden = false;
});
