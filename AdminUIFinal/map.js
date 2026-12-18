const mapWrap = document.getElementById("mapWrap");
const mapMessage = document.getElementById("mapMessage");
const assignModal = document.getElementById("assignModal");
const menuModal = document.getElementById("menuModal");
const vendorSelect = document.getElementById("vendorSelect");
const saveAssignButton = document.getElementById("saveAssign");
const vendorFoodList = document.getElementById("vendorFoodList");
const removeLocationButton = document.getElementById("removeLocation");
const mapToast = document.getElementById("mapToast");
let vendors = [];
let foods = [];
let pendingLocation = null;
let selectedVendor = null;
let toastTimer;

function showToast(message) {
    mapToast.textContent = message;
    mapToast.classList.add("show");
    window.clearTimeout(toastTimer);
    toastTimer = window.setTimeout(function() {
        mapToast.classList.remove("show");
    }, 2600);
}

function setModalOpen(modal, isOpen) {
    modal.classList.toggle("hidden", !isOpen);
    modal.setAttribute("aria-hidden", String(!isOpen));
}

function renderPins() {
    mapWrap.querySelectorAll(".hotspot").forEach(function(pin) {
        pin.remove();
    });

    const locatedVendors = vendors.filter(function(vendor) {
        return Number.isFinite(vendor.mapX) &&
            Number.isFinite(vendor.mapY) &&
            vendor.mapX >= 0 && vendor.mapX <= 100 &&
            vendor.mapY >= 0 && vendor.mapY <= 100;
    });

    locatedVendors.forEach(function(vendor) {
        const pin = document.createElement("button");
        const marker = document.createElement("span");
        const label = document.createElement("span");

        pin.type = "button";
        pin.className = "hotspot";
        pin.style.left = vendor.mapX + "%";
        pin.style.top = vendor.mapY + "%";
        pin.setAttribute("aria-label", "View menu for " + (vendor.stallName || "Food stall"));
        marker.className = "hotspot-pin";
        label.className = "hotspot-label";
        label.textContent = vendor.stallName || "Food stall";
        pin.append(marker, label);
        pin.addEventListener("click", function(event) {
            event.stopPropagation();
            openVendorMenu(vendor);
        });
        mapWrap.appendChild(pin);
    });

    if (locatedVendors.length === 0) {
        mapMessage.textContent = vendors.length
            ? "No vendor pins yet. Click the map to assign a verified vendor."
            : "No verified vendors are available yet.";
        mapMessage.hidden = false;
    } else {
        mapMessage.hidden = true;
    }
}

function openAssignment(x, y) {
    if (vendors.length === 0) {
        showToast("There are no verified vendors to assign.");
        return;
    }

    pendingLocation = { mapX: x, mapY: y };
    vendorSelect.replaceChildren();
    vendors.forEach(function(vendor) {
        const option = document.createElement("option");
        option.value = String(vendor.id);
        option.textContent = vendor.stallName || "Food stall";
        vendorSelect.appendChild(option);
    });
    setModalOpen(assignModal, true);
    vendorSelect.focus();
}

function appendFoodCard(food) {
    const card = document.createElement("article");
    const image = document.createElement("img");
    const info = document.createElement("div");
    const name = document.createElement("h3");
    const description = document.createElement("p");
    const price = document.createElement("p");
    const meta = document.createElement("div");
    const availability = document.createElement("span");
    const stock = document.createElement("span");

    card.className = "vendor-food-card" + (food.on ? "" : " unavailable");
    image.className = "vendor-food-image";
    image.alt = food.name ? food.name + " food photo" : "Food photo";
    image.src = typeof food.image === "string" && food.image.startsWith("data:image/")
        ? food.image
        : "../Customer/assets/icon_logo.png";
    info.className = "vendor-food-info";
    name.textContent = food.name || "Untitled food";
    description.textContent = food.desc || "No description provided.";
    price.className = "vendor-food-price";
    price.textContent = "₱" + Number(food.price || 0).toFixed(2);
    meta.className = "vendor-food-meta";
    availability.textContent = food.on ? "Available" : "Unavailable";
    stock.textContent = "Stock: " + Number(food.stock || 0);
    meta.append(availability, stock);

    const tags = [];
    if (Array.isArray(food.allergens)) {
        tags.push.apply(tags, food.allergens);
    }
    if (food.halal) tags.push("Halal");
    if (food.vegan) tags.push("Vegan-friendly");
    tags.forEach(function(tag) {
        const badge = document.createElement("span");
        badge.textContent = tag;
        meta.appendChild(badge);
    });

    info.append(name, description, price, meta);
    card.append(image, info);
    vendorFoodList.appendChild(card);
}

function openVendorMenu(vendor) {
    selectedVendor = vendor;
    document.getElementById("menuVendorName").textContent = vendor.stallName || "Food stall";
    vendorFoodList.replaceChildren();
    const vendorFoods = foods.filter(function(food) {
        return Number(food.vendorId) === Number(vendor.id);
    });

    if (vendorFoods.length === 0) {
        const empty = document.createElement("p");
        empty.className = "menu-empty";
        empty.textContent = "This vendor has not added any food items yet.";
        vendorFoodList.appendChild(empty);
    } else {
        vendorFoods.forEach(appendFoodCard);
    }

    setModalOpen(menuModal, true);
    document.getElementById("closeMenu").focus();
}

async function loadMenu() {
    const menu = await IskoEatsAuth.api("/menu");
    if (!menu || !Array.isArray(menu.vendors) || !Array.isArray(menu.foods)) {
        throw new TypeError("The live menu response is invalid.");
    }
    vendors = menu.vendors;
    foods = menu.foods;
    renderPins();
}

mapWrap.addEventListener("click", function(event) {
    if (event.target.closest(".hotspot")) return;
    const image = document.getElementById("admin-map-image");
    const bounds = image.getBoundingClientRect();
    if (!bounds.width || !bounds.height) return;

    const mapX = Math.max(0, Math.min(100, ((event.clientX - bounds.left) / bounds.width) * 100));
    const mapY = Math.max(0, Math.min(100, ((event.clientY - bounds.top) / bounds.height) * 100));
    openAssignment(Number(mapX.toFixed(2)), Number(mapY.toFixed(2)));
});

document.getElementById("cancelAssign").addEventListener("click", function() {
    setModalOpen(assignModal, false);
    pendingLocation = null;
});

saveAssignButton.addEventListener("click", async function() {
    const vendorId = Number(vendorSelect.value);
    const vendor = vendors.find(function(item) {
        return Number(item.id) === vendorId;
    });
    if (!pendingLocation || !vendor) {
        showToast("Select a vendor and map location first.");
        return;
    }

    saveAssignButton.disabled = true;
    try {
        await IskoEatsAuth.api("/admin/vendors/" + vendorId + "/location", {
            method: "PUT",
            body: pendingLocation
        });
        vendor.mapX = pendingLocation.mapX;
        vendor.mapY = pendingLocation.mapY;
        renderPins();
        setModalOpen(assignModal, false);
        pendingLocation = null;
        showToast("Vendor pin assigned.");
    } catch (error) {
        showToast("Unable to assign vendor: " + error.message);
    } finally {
        saveAssignButton.disabled = false;
    }
});

function closeMenu() {
    setModalOpen(menuModal, false);
    selectedVendor = null;
}

document.getElementById("closeMenu").addEventListener("click", closeMenu);
document.getElementById("doneMenu").addEventListener("click", closeMenu);

removeLocationButton.addEventListener("click", async function() {
    if (!selectedVendor) return;

    removeLocationButton.disabled = true;
    try {
        await IskoEatsAuth.api(
            "/admin/vendors/" + Number(selectedVendor.id) + "/location",
            { method: "DELETE" }
        );
        selectedVendor.mapX = null;
        selectedVendor.mapY = null;
        renderPins();
        closeMenu();
        showToast("Vendor pin removed.");
    } catch (error) {
        showToast("Unable to remove vendor pin: " + error.message);
    } finally {
        removeLocationButton.disabled = false;
    }
});

[assignModal, menuModal].forEach(function(modal) {
    modal.addEventListener("click", function(event) {
        if (event.target !== modal) return;
        setModalOpen(modal, false);
        pendingLocation = null;
        selectedVendor = null;
    });
});

document.addEventListener("keydown", function(event) {
    if (event.key !== "Escape") return;
    setModalOpen(assignModal, false);
    setModalOpen(menuModal, false);
    pendingLocation = null;
    selectedVendor = null;
});

IskoEatsAuth.requireRole("ADMIN")
    .then(function(account) {
        if (!account) return null;
        document.getElementById("AnotherText").textContent = account.name;
        return loadMenu();
    })
    .catch(function(error) {
        console.error("Unable to load the admin vendor map.", error);
        mapMessage.textContent = "Unable to load vendor locations. " + error.message;
        mapMessage.hidden = false;
    });

document.getElementById("Logoutbtn").addEventListener("click", function() {
    IskoEatsAuth.logout().catch(function(error) {
        showToast(error.message);
    });
});
