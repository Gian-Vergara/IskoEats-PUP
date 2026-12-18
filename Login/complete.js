const statusMessage = document.getElementById("handoffStatus");
const errorMessage = document.getElementById("handoffError");
const loginLink = document.getElementById("loginLink");
const handoffFragment = window.location.hash;

history.replaceState(null, "", window.location.pathname + window.location.search);

async function completeLogin() {
  const fragment = new URLSearchParams(handoffFragment.slice(1));
  const ticket = fragment.get("ticket");
  if (!ticket) {
    throw new Error("The sign-in handoff is missing or has already been used.");
  }

  const account = await IskoEatsAuth.exchange(ticket);
  const destinations = {
    ADMIN: "../AdminUIFinal/Admin.html",
    CUSTOMER: "../Customer/index.html",
    VENDOR: "../Vendor/index.html"
  };
  const destination = destinations[account && account.role];
  if (!destination) {
    throw new Error("This account does not have a supported portal.");
  }

  window.location.replace(new URL(destination, window.location.href).href);
}

completeLogin().catch((error) => {
  statusMessage.textContent = "We could not complete your sign-in.";
  errorMessage.textContent = error.message;
  loginLink.href = window.ISKOEATS_LOGIN_URL;
  loginLink.hidden = false;
});
