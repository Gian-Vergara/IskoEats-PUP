const messages = document.getElementById("inbox-messages");
const emptyState = document.getElementById("inbox-empty");
const errorMessage = document.getElementById("inbox-error");
const reportModal = document.getElementById("report-modal");
const reports = new Map();

function showError(message) {
    errorMessage.textContent = message;
    errorMessage.hidden = false;
}

function formatDate(value) {
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? "Unknown date" : date.toLocaleString();
}

function openReport(report) {
    document.getElementById("report-modal-type").textContent = report.type;
    document.getElementById("report-modal-sender").textContent =
        report.senderName + " (" + report.senderRole.toLowerCase() + ")";
    document.getElementById("report-modal-email").textContent = report.senderEmail;
    document.getElementById("report-modal-date").textContent = formatDate(report.createdAt);
    document.getElementById("report-modal-message").textContent = report.message;
    const stallRow = document.getElementById("report-modal-stall-row");
    stallRow.hidden = !report.stallName;
    document.getElementById("report-modal-stall").textContent = report.stallName || "";
    reportModal.classList.add("is-open");
    reportModal.setAttribute("aria-hidden", "false");
    document.getElementById("report-modal-close").focus();
}

function closeReport() {
    reportModal.classList.remove("is-open");
    reportModal.setAttribute("aria-hidden", "true");
}

function removeReport(report, row, button) {
    button.disabled = true;
    button.setAttribute("aria-label", "Deleting report");
    IskoEatsAuth.api("/admin/reports/" + report.id, { method: "DELETE" })
        .then(function () {
            row.classList.add("is-deleting");
            row.addEventListener("animationend", function () {
                row.remove();
                reports.delete(report.id);
                emptyState.hidden = reports.size > 0;
            }, { once: true });
        })
        .catch(function (error) {
            button.disabled = false;
            button.setAttribute("aria-label", "Delete report from " + report.senderName);
            showError("Could not delete the report: " + error.message);
        });
}

function renderReport(report) {
    const row = document.createElement("article");
    row.className = "inbox-message";

    const summary = document.createElement("div");
    summary.className = "inbox-message-summary";
    const sender = document.createElement("strong");
    sender.className = "inbox-message-sender";
    sender.textContent = report.senderName;
    const badge = document.createElement("span");
    badge.className = "inbox-message-role";
    badge.textContent = report.senderRole === "VENDOR" ? "Vendor" : "Customer";
    const title = document.createElement("span");
    title.className = "inbox-message-type";
    title.textContent = report.type;
    const preview = document.createElement("span");
    preview.className = "inbox-message-preview";
    preview.textContent = report.message;
    const date = document.createElement("time");
    date.className = "inbox-message-date";
    date.dateTime = report.createdAt;
    date.textContent = formatDate(report.createdAt);
    summary.append(sender, badge, title, preview, date);

    const openButton = document.createElement("button");
    openButton.type = "button";
    openButton.className = "inbox-message-open";
    openButton.setAttribute("aria-label", "Open " + report.type + " report from " + report.senderName);
    openButton.appendChild(summary);
    openButton.addEventListener("click", function () {
        openReport(report);
    });

    const deleteButton = document.createElement("button");
    deleteButton.type = "button";
    deleteButton.className = "inbox-delete";
    deleteButton.setAttribute("aria-label", "Delete report from " + report.senderName);
    deleteButton.innerHTML = '<i class="fa-solid fa-trash" aria-hidden="true"></i>';
    deleteButton.addEventListener("click", function (event) {
        event.stopPropagation();
        removeReport(report, row, deleteButton);
    });

    row.append(openButton, deleteButton);
    return row;
}

function loadReports() {
    errorMessage.hidden = true;
    messages.replaceChildren();
    return IskoEatsAuth.api("/admin/reports")
        .then(function (items) {
            if (!Array.isArray(items)) {
                throw new TypeError("The server returned an invalid report list.");
            }
            reports.clear();
            items.forEach(function (report) {
                reports.set(report.id, report);
                messages.appendChild(renderReport(report));
            });
            emptyState.hidden = reports.size > 0;
        })
        .catch(function (error) {
            showError("Could not load reports: " + error.message);
        });
}

document.getElementById("report-modal-close").addEventListener("click", closeReport);
reportModal.addEventListener("click", function (event) {
    if (event.target === reportModal) closeReport();
});
document.addEventListener("keydown", function (event) {
    if (event.key === "Escape" && reportModal.classList.contains("is-open")) {
        closeReport();
    }
});

document.querySelectorAll("#sidebarcontents a").forEach(function (link) {
    link.addEventListener("click", function (event) {
        const box = link.querySelector(".side-options");
        const rect = box.getBoundingClientRect();
        const ripple = document.createElement("span");
        ripple.className = "ripple";
        ripple.style.left = event.clientX - rect.left - 10 + "px";
        ripple.style.top = event.clientY - rect.top - 10 + "px";
        box.appendChild(ripple);
        window.setTimeout(function () {
            ripple.remove();
        }, 600);
    });
});

IskoEatsAuth.requireRole("ADMIN")
    .then(function (account) {
        if (account) return loadReports();
    })
    .catch(function (error) {
        showError(error.message);
    });