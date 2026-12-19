// CONNECTION: JS <- HTML (this file is loaded by <script src="script.js"> in index.html)
// Wait until the whole page is loaded before running anything
document.addEventListener("DOMContentLoaded", () => {

  // this is the GET STARTED button (found by the id="getStartedBtn" in index.html)
  const getStartedBtn = document.getElementById("getStartedBtn");
  getStartedBtn.href = window.ISKOEATS_LOGIN_URL ||
    new URL("/Login/index.html", window.location.origin).href;

  window.addEventListener("pageshow", () => {
    getStartedBtn.classList.remove("is-loading");
  });

  // this runs when the GET STARTED button is clicked
  getStartedBtn.addEventListener("click", (event) => {
    event.preventDefault();

    // CONNECTION: JS -> CSS (adds the "is-loading" class that is styled in style.css)
    getStartedBtn.classList.add("is-loading");

    // short delay so the loading style from the CSS can be seen first
    setTimeout(() => {
      window.location.href = getStartedBtn.href;
    }, 300);
  });

  // this is the keyboard shortcut: pressing Enter anywhere also starts the app
  document.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && document.activeElement === document.body) {
      getStartedBtn.click();
    }
  });

});
