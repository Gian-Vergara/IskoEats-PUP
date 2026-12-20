
// NOTE: Code below is grouped by feature: navigation, student forms, student editing, then vendor editing.
// Account data uses the Java API unless temporary browser-only demo mode is enabled.
// Never persist account passwords in the browser.

    // STUDENT / VENDOR MODE AND ADD-FORM OPEN/CLOSE

    const AddStudents = document.getElementById("Buttonforstudents");
    const Background = document.getElementById("background");
    const Cancel = document.getElementById("Cancel");
    const editVendorContainer = document.getElementById("editvendorcontainer");
    const addVendorContainer = document.getElementById("addvendorcontainer");
    const adminSearchInput = document.getElementById("admin-search-input");
    const adminSearchButton = document.getElementById("admin-search-button");
    const adminListLabel = document.getElementById("admin-list-label");
    const adminSearchStatus = document.getElementById("admin-search-status");


    // Keep the selected account type and its related controls in sync.
    const accountTypeSelect = document.getElementById("account-type-select");
    accountTypeSelect.addEventListener("change", function () {
        const isVendorMode = accountTypeSelect.value === "vendors";
        document.body.classList.toggle("vendor-mode", isVendorMode);
        AddStudents.textContent = isVendorMode ? "+ Add Vendor" : "+ Add Customer";
        adminListLabel.textContent = isVendorMode ? "Vendor List" : "Customer List";
        document.getElementById("textpending").textContent =
            isVendorMode ? "Not Verified" : "Pending";
        document.getElementById("textvendors").textContent =
            isVendorMode ? "Verified" : "Vendors";
        if (isVendorMode) {
            updateVendorStatusCounts();
        } else {
            updatePendingCount();
        }
        applyAccountSearch();
    });

    adminSearchInput.addEventListener("input", applyAccountSearch);
    adminSearchButton.addEventListener("click", function() {
        adminSearchInput.focus();
        applyAccountSearch();
    });
    adminSearchInput.addEventListener("keydown", function(event) {
        if (event.key === "Enter") {
            event.preventDefault();
            applyAccountSearch();
        }
    });


    // Opening and Closing the Addstudent or customer login 
    AddStudents.addEventListener("click", function(){
        if (document.body.classList.contains("vendor-mode")) {
            addVendorPasswordRequirement.reset();
            resetPasswordVisibility(addvendorpassword, eyeviewvendor);
            addVendorStatus.value = "notverified";
            addVendorContainer.classList.add("on");
        } else {
            customerPasswordRequirement.reset();
            resetPasswordVisibility(customerpassword, eyeview);
            Background.classList.add("is-open");
        }
    });

    Cancel.addEventListener("click", function(){
        Background.classList.remove("is-open");
        customerPasswordRequirement.reset();
        resetPasswordVisibility(customerpassword, eyeview);
    });


    
    
    
    // ADD STUDENT FORM, STORAGE, AND PENDING COUNTER

    const customername = document.getElementById("customername");
    const customeremail = document.getElementById("customeremail");
    const customerpassword = document.getElementById("customerpassword");
    const customerPasswordRequirement = createPasswordRequirement(
        customerpassword,
        document.getElementById("customerpasswordhelp"),
        !window.ISKOEATS_DEMO_MODE
    );
    const customerid = document.getElementById("customerid");

    const savecustomer = document.getElementById("savecustomer");
    const innerApprovalContainer = document.getElementById("innerapprovalcontainer");
    const pendingCounter = document.getElementById("s1");
    const approvedCounter = document.getElementById("s2");
    const savedStudents = [];
    const accountDeleteModal = document.getElementById("account-delete-modal");
    const accountDeleteTitle = document.getElementById("account-delete-title");
    const accountDeleteMessage = document.getElementById("account-delete-message");
    const cancelAccountDelete = document.getElementById("cancel-account-delete");
    const confirmAccountDelete = document.getElementById("confirm-account-delete");
    let pendingAccountDeletion = null;

    function openAccountDeleteConfirmation(type, index, accountId, accountName) {
        pendingAccountDeletion = {
            type: type,
            index: index,
            accountId: String(accountId)
        };
        accountDeleteTitle.textContent =
            type === "customer" ? "Delete customer?" : "Delete vendor?";
        accountDeleteMessage.textContent =
            "Are you sure you want to remove " + accountName + "?";
        cancelAccountDelete.disabled = false;
        confirmAccountDelete.disabled = false;
        accountDeleteModal.classList.add("is-open");
        accountDeleteModal.setAttribute("aria-hidden", "false");
        cancelAccountDelete.focus();
    }

    function closeAccountDeleteConfirmation() {
        accountDeleteModal.classList.remove("is-open");
        accountDeleteModal.setAttribute("aria-hidden", "true");
        pendingAccountDeletion = null;
        cancelAccountDelete.disabled = false;
        confirmAccountDelete.disabled = false;
    }

    cancelAccountDelete.addEventListener("click", closeAccountDeleteConfirmation);
    accountDeleteModal.addEventListener("click", function(event) {
        if (event.target === accountDeleteModal && !confirmAccountDelete.disabled) {
            closeAccountDeleteConfirmation();
        }
    });
    document.addEventListener("keydown", function(event) {
        if (
            event.key === "Escape" &&
            accountDeleteModal.classList.contains("is-open") &&
            !confirmAccountDelete.disabled
        ) {
            closeAccountDeleteConfirmation();
        }
    });
    confirmAccountDelete.addEventListener("click", async function() {
        if (!pendingAccountDeletion) {
            throw new Error("Select an account to delete first.");
        }

        const deletion = pendingAccountDeletion;
        const records =
            deletion.type === "customer" ? savedStudents : savedVendors;
        const record = records[deletion.index];
        if (!record || String(record.accountId) !== deletion.accountId) {
            throw new RangeError("The selected account no longer matches its saved record.");
        }

        confirmAccountDelete.disabled = true;
        cancelAccountDelete.disabled = true;
        const collection = deletion.type === "customer" ? "customers" : "vendors";
        let deletionResult;
        try {
            deletionResult = await IskoEatsAuth.api(
                "/admin/" + collection + "/" + encodeURIComponent(deletion.accountId),
                { method: "DELETE" }
            );
        } catch (error) {
            cancelAccountDelete.disabled = false;
            confirmAccountDelete.disabled = false;
            alert(error.message);
            return;
        }

        records.splice(deletion.index, 1);
        closeAccountDeleteConfirmation();
        if (window.ISKOEATS_DEMO_MODE || !deletionResult) {
            alert("Account deleted.");
        } else if (deletionResult.deleted) {
            alert(deletionResult.message || "Account permanently deleted.");
        } else {
            const scheduledAt = deletionResult.deletionScheduledAt
                ? new Date(deletionResult.deletionScheduledAt).toLocaleString()
                : "after active orders are resolved";
            alert(
                (deletionResult.message || "Account deactivated.") +
                " Scheduled deletion: " + scheduledAt + "."
            );
        }
        if (deletion.type === "customer") {
            editStudentContainer.classList.remove("open");
            editingStudentRow = null;
            editStudentPasswordRequirement.reset();
            resetPasswordVisibility(editStudentPassword, editStudentPasswordEye);
            renderStudentRows();
        } else {
            editVendorContainer.classList.remove("on");
            editingVendorRow = null;
            editVendorPasswordRequirement.reset();
            resetPasswordVisibility(editVendorPassword, editVendorPasswordEye);
            renderVendorRows();
        }
    });

    function createStudentRow(student, savedIndex) {
        const newcustomeruser = document.createElement("div");
        newcustomeruser.classList.add("customerinfo");
        if (savedIndex !== undefined) {
            newcustomeruser.dataset.savedStudentIndex = String(savedIndex);
        }
        newcustomeruser.dataset.accountId = String(student.accountId);

        const customernameinfo = document.createElement("span");
        customernameinfo.classList.add("Nameinfo");
        customernameinfo.textContent = student.name;

        const customeremailinfo = document.createElement("span");
        customeremailinfo.classList.add("Emailinfo");
        customeremailinfo.textContent = student.email;

        const customeridinfo = document.createElement("span");
        customeridinfo.classList.add("Idinfo");
        customeridinfo.textContent = student.id;

        const dateAdded = document.createElement("span");
        dateAdded.classList.add("customer-date");
        dateAdded.textContent = formatAddedDate(student.createdAt);

        const messageicon = document.createElement("i");
        messageicon.classList.add("fa-regular", "fa-paper-plane", "student-report");

        const editbutton = document.createElement("button");
        editbutton.type = "button";
        editbutton.classList.add("buttoncondition", "edit-student");
        editbutton.textContent = "Edit";

        newcustomeruser.append(
            customernameinfo,
            customeremailinfo,
            customeridinfo,
            dateAdded,
            messageicon,
            editbutton
        );

        return newcustomeruser;
    }


    // Count visible student statuses after loading, adding, or editing students.
    function updatePendingCount() {
        let pendingCount = 0;
        let approvedCount = 0;

        savedStudents.forEach(function(student) {
            const status = student.status || "Pending";
            if (status === "Pending") {
                pendingCount += 1;
            } else if (status === "Approved") {
                approvedCount += 1;
            }
        });

        pendingCounter.textContent = String(pendingCount);
        approvedCounter.textContent = String(approvedCount);
    }


    const initialStudentRow = innerApprovalContainer.querySelector("#customerinfo");
    if (initialStudentRow) {
        initialStudentRow.remove();
    }

    function toStudentRecord(account) {
        return Object.assign({}, account, {
            accountId: account.id,
            id: account.studentNumber
        });
    }

    function formatAddedDate(createdAt) {
        if (typeof createdAt !== "string" || !createdAt.trim()) {
            return "Date unavailable";
        }

        const date = new Date(createdAt);
        return Number.isNaN(date.getTime()) ? "Date unavailable" : date.toLocaleDateString();
    }

    function renderStudentRows() {
        innerApprovalContainer.querySelectorAll(".customerinfo").forEach(function(row) {
            row.remove();
        });
        savedStudents.forEach(function(student, index) {
            innerApprovalContainer.appendChild(createStudentRow(student, index));
        });
        updatePendingCount();
        if (!document.body.classList.contains("vendor-mode")) {
            applyCustomerSearch();
        }
    }

    savecustomer.addEventListener("click", async function(){

        const name = customername.value.trim();
        const email = customeremail.value.trim();
        const id = customerid.value.trim();


        if (!name || !email || !id) {
            alert("Please fill out all fields!");
            return;
        }

        if (!window.ISKOEATS_DEMO_MODE && !customerPasswordRequirement.validate()) {
            customerpassword.focus();
            return;
        }

    try {
        const account = await IskoEatsAuth.api("/admin/customers", {
            method: "POST",
            body: {
                name: name,
                email: email,
                password: customerpassword.value,
                studentNumber: id
            }
        });
        savedStudents.unshift(toStudentRecord(account));
        adminSearchInput.value = "";
        renderStudentRows();
    } catch (error) {
        alert(error.message);
        return;
    }


    customername.value = "";
    customeremail.value = "";
    customerPasswordRequirement.reset();
    resetPasswordVisibility(customerpassword, eyeview);
    customerid.value = "";

    Background.classList.remove("is-open");
    });

    



    
    
    
    // EDIT STUDENT FORM: OPEN, CANCEL, AND SAVE

    const Cancel2 = document.getElementById("Cancel2");
    const editStudentContainer = document.getElementById("editstudentcontainer");
    const editCustomerSave = editStudentContainer.querySelector("#saveeditcustomer"); // Save button for the saveeditcustomer handler.
    const editStudentPassword = editStudentContainer.querySelector("#editstudentpassword");
    const editStudentPasswordRequirement = createPasswordRequirement(
        editStudentPassword,
        document.getElementById("editstudentpasswordhelp"),
        false
    );
    updatePendingCount();

    let editingStudentRow = null;



    // Edit the student info
    innerApprovalContainer.addEventListener("click", function(event){

        // this is for when we add new student the other buttons will be functional
        if (!(event.target instanceof Element)) {
            return;
        }

        const editButton = event.target.closest("#edit, .edit-student");
        if (!editButton) {
            return;
        }

        const studentinnercontainerinfo = editButton.closest("#customerinfo, .customerinfo");
        if (!studentinnercontainerinfo) {
            return;
        }

        editingStudentRow = studentinnercontainerinfo;
        editStudentPasswordRequirement.reset();
        resetPasswordVisibility(editStudentPassword, editStudentPasswordEye);

        // opening the edit button
        editStudentContainer.classList.add("open");

        // displaying the student information when we click the edit button
        editStudentContainer.querySelector("#editFullname").value =
            studentinnercontainerinfo.querySelector("#Nameinfo, .Nameinfo").textContent.trim();

        editStudentContainer.querySelector("#studentemailinfo").value =
            studentinnercontainerinfo.querySelector("#Emailinfo, .Emailinfo").textContent.trim();

        editStudentContainer.querySelector("#studentid").value =
            studentinnercontainerinfo.querySelector("#Idinfo, .Idinfo").textContent.trim();

    });

    Cancel2.addEventListener("click", function(){
        editStudentContainer.classList.remove("open");
        editingStudentRow = null;
        editStudentPasswordRequirement.reset();
        resetPasswordVisibility(editStudentPassword, editStudentPasswordEye);
    });

    editStudentContainer.querySelector("#delete-edit-customer").addEventListener(
        "click",
        function() {
            if (!editingStudentRow) {
                throw new Error("Select a customer to edit first.");
            }

            const savedIndex = Number(editingStudentRow.dataset.savedStudentIndex);
            if (
                !Number.isInteger(savedIndex) ||
                savedIndex < 0 ||
                savedIndex >= savedStudents.length
            ) {
                throw new RangeError("The edited customer no longer matches its saved record.");
            }

            openAccountDeleteConfirmation(
                "customer",
                savedIndex,
                editingStudentRow.dataset.accountId,
                savedStudents[savedIndex].name
            );
        }
    );



    // Save the edited customer details and close the edit modal.
    editCustomerSave.addEventListener("click", async function(){
        const name = editStudentContainer.querySelector("#editFullname").value.trim();
        const email = editStudentContainer.querySelector("#studentemailinfo").value.trim();
        const id = editStudentContainer.querySelector("#studentid").value.trim();

        if (!name || !email || !id) {
            alert("Please fill out all fields!");
            return;
        }

        if (!editingStudentRow) {
            alert("Select a student to edit first.");
            return;
        }

        if (!editStudentPasswordRequirement.validate()) {
            editStudentPassword.focus();
            return;
        }

        const savedIndex = editingStudentRow.dataset.savedStudentIndex;

        if (savedIndex === undefined) {
            throw new Error("The edited student row is not linked to saved data.");
        }

        const index = Number(savedIndex);
        if (!Number.isInteger(index) || index < 0 || index >= savedStudents.length) {
            throw new RangeError("The saved student row no longer matches its stored record.");
        }

        try {
            const updatedStudent = await IskoEatsAuth.api(
                "/admin/customers/" + encodeURIComponent(editingStudentRow.dataset.accountId),
                {
                    method: "PUT",
                    body: {
                        name: name,
                        email: email,
                        studentNumber: id,
                        status: "Approved",
                        password: editStudentPassword.value
                    }
                }
            );
            savedStudents[index] = toStudentRecord(updatedStudent);
        } catch (error) {
            alert(error.message);
            return;
        }

        renderStudentRows();
        editStudentContainer.classList.remove("open");
        editingStudentRow = null;
        editStudentPasswordRequirement.reset();
        resetPasswordVisibility(editStudentPassword, editStudentPasswordEye);
    });








    
    // ===== VENDOR STATUS: ADD, EDIT, AND DISPLAY =====
    // Vendor status handlers are grouped here so they are easy to find.
    const vendorList = document.getElementById("innervendorcontainer");
    const vendorTemplate = vendorList.querySelector(".vendor-row");
    const vendorDocumentsModal = document.getElementById("vendor-documents-modal");
    const vendorDocumentsName = vendorDocumentsModal.querySelector("#vendorname");
    const vendorDocumentsList = vendorDocumentsModal.querySelector("#innercore");
    const closeVendorDocumentsButton = vendorDocumentsModal.querySelector(".document-modal-close");
    const vendorFoodHistoryModal = document.getElementById("vendor-food-history-modal");
    const vendorFoodHistoryVendor = document.getElementById("vendor-food-history-vendor");
    const vendorFoodHistoryList = document.getElementById("vendor-food-history-list");
    const closeVendorFoodHistoryButton =
        vendorFoodHistoryModal.querySelector(".document-modal-close");
    const adminApiBase = window.ISKOEATS_API_BASE || "http://127.0.0.1:8080/api";
    const vendorDocumentTypes = [
        { type: "owner-id", label: "Valid government ID of Owner" },
        { type: "stall-permit", label: "PUP stall permit / contract" },
        { type: "health-permit", label: "Sanitary / health permit" }
    ];
    const editVendorForm = editVendorContainer.querySelector("#innereditvendorcontainer");
    const editVendorStatus = editVendorForm.querySelector("#editvendorstatus");
    const deleteEditedVendorButton = editVendorForm.querySelector("#delete-edit-vendor");
    const addVendorStatus = document.getElementById("addvendorstatus");
    const addvendorpassword = document.getElementById("addvendorpassword");
    const addVendorPasswordRequirement = createPasswordRequirement(
        addvendorpassword,
        document.getElementById("addvendorpasswordhelp"),
        !window.ISKOEATS_DEMO_MODE
    );
    const editVendorPassword = editVendorForm.querySelector("#editvendorpassword");
    const editVendorPasswordRequirement = createPasswordRequirement(
        editVendorPassword,
        document.getElementById("editvendorpasswordhelp"),
        false
    );
    let editingVendorRow = null;
    let documentModalTrigger = null;
    let vendorFoodHistoryTrigger = null;
    let vendorFoodHistoryRequest = 0;

    function closeVendorDocumentsModal() {
        vendorDocumentsModal.classList.remove("is-open");
        vendorDocumentsModal.setAttribute("aria-hidden", "true");
        if (documentModalTrigger && document.contains(documentModalTrigger)) {
            documentModalTrigger.focus();
        }
        documentModalTrigger = null;
    }

    closeVendorDocumentsButton.addEventListener("click", closeVendorDocumentsModal);
    vendorDocumentsModal.addEventListener("click", function(event) {
        if (event.target === vendorDocumentsModal) {
            closeVendorDocumentsModal();
        }
    });
    document.addEventListener("keydown", function(event) {
        if (event.key === "Escape" && vendorDocumentsModal.classList.contains("is-open")) {
            closeVendorDocumentsModal();
        }
    });

    function closeVendorFoodHistoryModal() {
        vendorFoodHistoryRequest += 1;
        vendorFoodHistoryModal.classList.remove("is-open");
        vendorFoodHistoryModal.setAttribute("aria-hidden", "true");
        if (vendorFoodHistoryTrigger && document.contains(vendorFoodHistoryTrigger)) {
            vendorFoodHistoryTrigger.focus();
        }
        vendorFoodHistoryTrigger = null;
    }

    closeVendorFoodHistoryButton.addEventListener("click", closeVendorFoodHistoryModal);
    vendorFoodHistoryModal.addEventListener("click", function(event) {
        if (event.target === vendorFoodHistoryModal) {
            closeVendorFoodHistoryModal();
        }
    });
    document.addEventListener("keydown", function(event) {
        if (
            event.key === "Escape" &&
            vendorFoodHistoryModal.classList.contains("is-open")
        ) {
            closeVendorFoodHistoryModal();
        }
    });

    function renderVendorFoodHistory(entries) {
        vendorFoodHistoryList.textContent = "";
        if (!Array.isArray(entries)) {
            throw new TypeError("The server returned an invalid food history list.");
        }

        entries.forEach(function(entry) {
            if (
                !entry ||
                ["Added", "Removed", "Deleted"].indexOf(entry.action) === -1 ||
                typeof entry.foodName !== "string" ||
                typeof entry.detail !== "string" ||
                typeof entry.createdAt !== "string" ||
                Number.isNaN(new Date(entry.createdAt).getTime())
            ) {
                throw new TypeError("The server returned an invalid food history entry.");
            }
        });

        if (entries.length === 0) {
            const emptyMessage = document.createElement("p");
            emptyMessage.className = "vendor-food-history-empty";
            emptyMessage.textContent = "No food activity recorded yet.";
            vendorFoodHistoryList.appendChild(emptyMessage);
            return;
        }

        entries.forEach(function(entry) {
            const item = document.createElement("article");
            item.className = "vendor-food-history-entry";
            item.setAttribute("role", "listitem");

            const header = document.createElement("div");
            header.className = "vendor-food-history-entry-header";

            const action = document.createElement("span");
            const actionLabel = entry.action === "Deleted" ? "Removed" : entry.action;
            action.className = "vendor-food-history-action " +
                actionLabel.toLowerCase();
            action.textContent = actionLabel;

            const timestamp = document.createElement("time");
            timestamp.className = "vendor-food-history-time";
            timestamp.dateTime = entry.createdAt;
            timestamp.textContent = new Date(entry.createdAt).toLocaleString(undefined, {
                month: "short",
                day: "numeric",
                year: "numeric",
                hour: "numeric",
                minute: "2-digit"
            });

            const foodName = document.createElement("h3");
            foodName.className = "vendor-food-history-name";
            foodName.textContent = entry.foodName;

            const detail = document.createElement("p");
            detail.className = "vendor-food-history-detail";
            detail.textContent = entry.detail;

            header.append(action, timestamp);
            item.append(header, foodName, detail);
            vendorFoodHistoryList.appendChild(item);
        });
    }

    function openVendorFoodHistory(vendor, trigger) {
        const requestId = ++vendorFoodHistoryRequest;
        vendorFoodHistoryVendor.textContent = vendor.name + " - " + vendor.stall;
        vendorFoodHistoryList.textContent = "Loading food activity...";
        vendorFoodHistoryTrigger = trigger;
        vendorFoodHistoryModal.classList.add("is-open");
        vendorFoodHistoryModal.setAttribute("aria-hidden", "false");
        closeVendorFoodHistoryButton.focus();
        IskoEatsAuth.api(
            "/admin/vendors/" + encodeURIComponent(vendor.accountId) + "/food-history"
        ).then(function(entries) {
            if (requestId === vendorFoodHistoryRequest) {
                renderVendorFoodHistory(entries);
            }
        }).catch(function(error) {
            if (requestId !== vendorFoodHistoryRequest) {
                return;
            }
            const errorMessage = document.createElement("p");
            errorMessage.className = "vendor-food-history-error";
            errorMessage.setAttribute("role", "alert");
            errorMessage.textContent = "Food history could not be loaded: " + error.message;
            vendorFoodHistoryList.replaceChildren(errorMessage);
        });
    }

    function renderVendorDocuments(vendorId, documents) {
        if (!Array.isArray(documents)) {
            throw new TypeError("The vendor document response is invalid.");
        }

        const uploadedByType = new Map(
            documents.map(function(document) {
                return [document.type, document];
            })
        );
        vendorDocumentsList.textContent = "";
        vendorDocumentTypes.forEach(function(requiredDocument) {
            const uploadedDocument = uploadedByType.get(requiredDocument.type);
            const entry = document.createElement("article");
            entry.className = "vendor-document-entry";

            const title = document.createElement("h3");
            title.className = "vendor-document-entry-name";
            title.textContent = requiredDocument.label;
            entry.appendChild(title);

            const fileName = document.createElement("p");
            fileName.className = "vendor-document-entry-file";
            fileName.textContent = uploadedDocument
                ? uploadedDocument.fileName + " (" + uploadedDocument.sizeBytes + " bytes)"
                : "Not uploaded";
            entry.appendChild(fileName);

            if (uploadedDocument) {
                const actions = document.createElement("div");
                actions.className = "vendor-document-actions";
                const documentPath = "/admin/vendors/" + encodeURIComponent(vendorId) +
                    "/documents/" + encodeURIComponent(requiredDocument.type);

                const viewLink = document.createElement("a");
                viewLink.className = "vendor-document-link";
                viewLink.href = adminApiBase + documentPath + "/view";
                viewLink.target = "_blank";
                viewLink.rel = "noopener";
                viewLink.textContent = "View";

                const downloadLink = document.createElement("a");
                downloadLink.className = "vendor-document-link";
                downloadLink.href = adminApiBase + documentPath + "/download";
                downloadLink.textContent = "Download";

                actions.append(viewLink, downloadLink);
                entry.appendChild(actions);
            }

            vendorDocumentsList.appendChild(entry);
        });
    }

    async function loadVendorDocuments(vendorId) {
        vendorDocumentsList.textContent = "Loading documents...";
        try {
            const documents = await IskoEatsAuth.api(
                "/admin/vendors/" + encodeURIComponent(vendorId) + "/documents"
            );
            renderVendorDocuments(vendorId, documents);
        } catch (error) {
            console.error("Unable to load vendor documents.", error);
            const message = document.createElement("p");
            message.className = "vendor-documents-error";
            message.setAttribute("role", "alert");
            message.textContent = "Documents could not be loaded: " + error.message;
            vendorDocumentsList.replaceChildren(message);
        }
    }

    function setVendorStatus(row, status) {
        row.querySelectorAll(".vendor-status [data-status]").forEach(function(badge) {
            badge.style.display = badge.dataset.status === status ? "flex" : "none";
        });
    }

    function getVendorStatus(row) {
        const badges = row.querySelectorAll(".vendor-status [data-status]");
        let visibleBadge = null;
        badges.forEach(function(badge) {
            if (badge.style.display !== "none") {
                visibleBadge = badge;
            }
        });
        return visibleBadge ? visibleBadge.dataset.status : "";
    }

    function createVendorRow(vendor, savedIndex) {
        const row = vendorTemplate.cloneNode(true);
        if (savedIndex !== undefined) {
            row.dataset.savedVendorIndex = String(savedIndex);
        }
        row.dataset.accountId = String(vendor.accountId);
        row.querySelector(".vendor-owner").textContent = vendor.name;
        row.querySelector(".vendor-email").textContent = vendor.email;
        row.querySelector(".vendor-stall").textContent = vendor.stall;
        row.querySelector("#documents").classList.add("vendor-documents");
        row.querySelector("#edit2").classList.add("edit-vendor");
        row.querySelectorAll("[id]").forEach(function(element) {
            element.removeAttribute("id");
        });
        setVendorStatus(row, vendor.status);
        return row;
    }

    const savedVendors = [];

    function toVendorRecord(account) {
        return Object.assign({}, account, {
            accountId: account.id,
            stall: account.stallName
        });
    }

    function validateVendorRecords(vendors) {
        if (!Array.isArray(vendors)) {
            throw new TypeError("Saved vendor data must be an array.");
        }

        vendors.forEach(function(vendor) {
            if (
                !vendor ||
                typeof vendor.name !== "string" ||
                typeof vendor.email !== "string" ||
                typeof vendor.stall !== "string" ||
                ["verified", "notverified"].indexOf(vendor.status) === -1
            ) {
                throw new TypeError("A saved vendor record is invalid.");
            }
        });
    }

    validateVendorRecords(savedVendors);

    function updateVendorStatusCounts() {
        let pendingCount = 0;
        let verifiedCount = 0;

        savedVendors.forEach(function(vendor) {
            if (vendor.status === "notverified") {
                pendingCount += 1;
            } else if (vendor.status === "verified") {
                verifiedCount += 1;
            }
        });

        if (document.body.classList.contains("vendor-mode")) {
            pendingCounter.textContent = String(pendingCount);
        }
        document.getElementById("s3").textContent = String(verifiedCount);
    }

    function renderVendorRows() {
        vendorList.querySelectorAll(".vendor-row").forEach(function(row) {
            row.remove();
        });
        savedVendors.forEach(function(vendor, index) {
            vendorList.appendChild(createVendorRow(vendor, index));
        });
        updateVendorStatusCounts();
        if (document.body.classList.contains("vendor-mode")) {
            applyVendorSearch();
        }
    }

    renderVendorRows();

    function normalizeAdminSearchText(value) {
        return String(value || "")
            .normalize("NFD")
            .replace(/[\u0300-\u036f]/g, "")
            .toLowerCase()
            .trim();
    }

    function getAdminEditDistance(left, right) {
        let previousRow = Array.from({ length: right.length + 1 }, function(_, index) {
            return index;
        });

        for (let leftIndex = 1; leftIndex <= left.length; leftIndex += 1) {
            const currentRow = [leftIndex];
            for (let rightIndex = 1; rightIndex <= right.length; rightIndex += 1) {
                const substitutionCost =
                    left[leftIndex - 1] === right[rightIndex - 1] ? 0 : 1;
                currentRow[rightIndex] = Math.min(
                    currentRow[rightIndex - 1] + 1,
                    previousRow[rightIndex] + 1,
                    previousRow[rightIndex - 1] + substitutionCost
                );
            }
            previousRow = currentRow;
        }

        return previousRow[right.length];
    }

    function getAdminMatchType(values, query) {
        if (!query) {
            return "exact";
        }

        const fields = values.map(normalizeAdminSearchText);
        if (fields.some(function(field) { return field === query; })) {
            return "exact";
        }
        if (fields.some(function(field) { return field.includes(query); })) {
            return "partial";
        }

        const queryWords = query.split(/\s+/);
        const fieldWords = fields.flatMap(function(field) {
            return field.split(/[^a-z0-9]+/).filter(Boolean);
        });
        const allWordsMatch = queryWords.every(function(queryWord) {
            const maxDistance = queryWord.length < 4
                ? 0
                : Math.max(1, Math.floor(queryWord.length * 0.2));

            return fieldWords.some(function(fieldWord) {
                return fieldWord === queryWord ||
                    (maxDistance > 0 &&
                        getAdminEditDistance(queryWord, fieldWord) <= maxDistance);
            });
        });

        return allWordsMatch ? "similar" : null;
    }

    function getMatchRank(matchType) {
        return matchType === "exact" ? 0 : matchType === "partial" ? 1 : 2;
    }

    function applyAccountSearch() {
        const isVendorMode = accountTypeSelect.value === "vendors";
        adminSearchInput.placeholder = isVendorMode ? "Search Vendor" : "Search Customer";
        adminSearchInput.setAttribute(
            "aria-label",
            isVendorMode ? "Search vendor list" : "Search customer list"
        );
        adminSearchButton.setAttribute(
            "aria-label",
            isVendorMode ? "Search vendor list" : "Search customer list"
        );

        if (isVendorMode) {
            applyVendorSearch();
        } else {
            applyCustomerSearch();
        }
    }

    function applyCustomerSearch() {
        const query = normalizeAdminSearchText(adminSearchInput.value);
        const rows = Array.from(innerApprovalContainer.querySelectorAll(".customerinfo"));
        const matches = [];

        rows.forEach(function(row) {
            const index = Number(row.dataset.savedStudentIndex);
            const student = savedStudents[index];
            const matchType = student
                ? getAdminMatchType([student.name, student.email, student.id], query)
                : null;
            row.hidden = matchType === null;

            if (matchType !== null) {
                matches.push({ row: row, index: index, rank: getMatchRank(matchType) });
            }
        });

        matches.sort(function(left, right) {
            return left.rank - right.rank || left.index - right.index;
        });
        matches.forEach(function(match) {
            innerApprovalContainer.appendChild(match.row);
        });

        let emptyMessage = innerApprovalContainer.querySelector(".admin-search-empty");
        if (matches.length === 0) {
            if (!emptyMessage) {
                emptyMessage = document.createElement("p");
                emptyMessage.className = "admin-search-empty";
                innerApprovalContainer.appendChild(emptyMessage);
            }
            emptyMessage.textContent = query
                ? "No customers match your search."
                : "No customers.";
        } else if (emptyMessage) {
            emptyMessage.remove();
        }
        if (!document.body.classList.contains("vendor-mode")) {
            if (!query) {
                adminSearchStatus.textContent = "";
            } else if (matches.length === 0) {
                adminSearchStatus.textContent = "No matches found.";
            } else {
                const exactCount = matches.filter(function(match) {
                    return match.rank === 0;
                }).length;
                adminSearchStatus.textContent =
                    matches.length + " match(es); " + exactCount + " exact match(es).";
            }
        }
    }

    function applyVendorSearch() {
        const query = normalizeAdminSearchText(adminSearchInput.value);
        const rows = Array.from(vendorList.querySelectorAll(".vendor-row"));
        const matches = [];

        rows.forEach(function(row) {
            const index = Number(row.dataset.savedVendorIndex);
            const vendor = savedVendors[index];
            const matchType = vendor
                ? getAdminMatchType(
                    [vendor.name, vendor.email, vendor.stall, vendor.status],
                    query
                )
                : null;
            row.hidden = matchType === null;

            if (matchType !== null) {
                matches.push({ row: row, index: index, rank: getMatchRank(matchType) });
            }
        });

        matches.sort(function(left, right) {
            return left.rank - right.rank || left.index - right.index;
        });
        matches.forEach(function(match) {
            vendorList.appendChild(match.row);
        });

        let emptyMessage = vendorList.querySelector(".admin-search-empty");
        if (matches.length === 0) {
            if (!emptyMessage) {
                emptyMessage = document.createElement("p");
                emptyMessage.className = "admin-search-empty";
                vendorList.appendChild(emptyMessage);
            }
            emptyMessage.textContent = query
                ? "No vendors match your search."
                : "No vendors.";
        } else if (emptyMessage) {
            emptyMessage.remove();
        }
        if (document.body.classList.contains("vendor-mode")) {
            if (!query) {
                adminSearchStatus.textContent = "";
            } else if (matches.length === 0) {
                adminSearchStatus.textContent = "No matches found.";
            } else {
                const exactCount = matches.filter(function(match) {
                    return match.rank === 0;
                }).length;
                adminSearchStatus.textContent =
                    matches.length + " match(es); " + exactCount + " exact match(es).";
            }
        }
    }

    vendorList.addEventListener("click", function(event) {
        if (!(event.target instanceof Element)) {
            return;
        }

        const historyButton = event.target.closest(".vendor-history");
        if (historyButton) {
            const selectedVendorRow = historyButton.closest(".vendor-row");
            if (!selectedVendorRow) {
                return;
            }

            const vendor = savedVendors.find(function(savedVendor) {
                return String(savedVendor.accountId) === selectedVendorRow.dataset.accountId;
            });
            if (!vendor) {
                vendorFoodHistoryVendor.textContent = "";
                vendorFoodHistoryList.textContent = "";
                const errorMessage = document.createElement("p");
                errorMessage.className = "vendor-food-history-error";
                errorMessage.setAttribute("role", "alert");
                errorMessage.textContent =
                    "Food history could not be loaded: the selected vendor was not found.";
                vendorFoodHistoryList.appendChild(errorMessage);
                vendorFoodHistoryTrigger = historyButton;
                vendorFoodHistoryModal.classList.add("is-open");
                vendorFoodHistoryModal.setAttribute("aria-hidden", "false");
                closeVendorFoodHistoryButton.focus();
                return;
            }

            openVendorFoodHistory(vendor, historyButton);
            return;
        }

        const documentsButton = event.target.closest("#documents, .vendor-documents");
        if (documentsButton) {
            const selectedVendorRow = documentsButton.closest(".vendor-row");
            if (!selectedVendorRow) {
                return;
            }

            vendorDocumentsName.textContent =
                selectedVendorRow.querySelector(".vendor-owner").textContent.trim();
            documentModalTrigger = documentsButton;
            vendorDocumentsModal.classList.add("is-open");
            vendorDocumentsModal.setAttribute("aria-hidden", "false");
            closeVendorDocumentsButton.focus();
            loadVendorDocuments(selectedVendorRow.dataset.accountId);
            return;
        }

        const editButton = event.target.closest("#edit2, .edit-vendor");
        if (!editButton) {
            return;
        }

        editingVendorRow = editButton.closest(".vendor-row");
        if (!editingVendorRow) {
            return;
        }

        editVendorPasswordRequirement.reset();
        resetPasswordVisibility(editVendorPassword, editVendorPasswordEye);
        editVendorForm.querySelector("#editvendorname").value =
            editingVendorRow.querySelector(".vendor-owner").textContent.trim();
        editVendorForm.querySelector("#editvendoremail").value =
            editingVendorRow.querySelector(".vendor-email").textContent.trim();
        editVendorForm.querySelector("#editvendorstallname").value =
            editingVendorRow.querySelector(".vendor-stall").textContent.trim();
        editVendorStatus.value = getVendorStatus(editingVendorRow);
        const savedIndex = Number(editingVendorRow.dataset.savedVendorIndex);
        if (!Number.isInteger(savedIndex) || savedIndex < 0 || savedIndex >= savedVendors.length) {
            throw new RangeError("The edited vendor no longer matches its saved record.");
        }
        editVendorContainer.classList.add("on");
    });

    deleteEditedVendorButton.addEventListener("click", function() {
        if (!editingVendorRow) {
            throw new Error("Select a vendor to edit first.");
        }

        const savedIndex = Number(editingVendorRow.dataset.savedVendorIndex);
        if (
            !Number.isInteger(savedIndex) ||
            savedIndex < 0 ||
            savedIndex >= savedVendors.length
        ) {
            throw new RangeError("The edited vendor no longer matches its saved record.");
        }

        openAccountDeleteConfirmation(
            "vendor",
            savedIndex,
            editingVendorRow.dataset.accountId,
            savedVendors[savedIndex].name
        );
    });

    // Save vendor details and status.
    editVendorForm.querySelector("#Save").addEventListener("click", async function() {
        if (!editingVendorRow) {
            alert("Select a vendor to edit first.");
            return;
        }

        const name = editVendorForm.querySelector("#editvendorname").value.trim();
        const email = editVendorForm.querySelector("#editvendoremail").value.trim();
        const stall = editVendorForm.querySelector("#editvendorstallname").value.trim();
        if (!name || !email || !stall) {
            alert("Please fill out all vendor fields!");
            return;
        }

        if (!editVendorPasswordRequirement.validate()) {
            editVendorPassword.focus();
            return;
        }

        const savedIndex = editingVendorRow.dataset.savedVendorIndex;
        if (savedIndex !== undefined) {
            const index = Number(savedIndex);
            if (!Number.isInteger(index) || index < 0 || index >= savedVendors.length) {
                throw new RangeError("The saved vendor row no longer matches its stored record.");
            }

            try {
                const updatedVendor = await IskoEatsAuth.api(
                    "/admin/vendors/" + encodeURIComponent(editingVendorRow.dataset.accountId),
                    {
                        method: "PUT",
                        body: {
                            name: name,
                            email: email,
                            stallName: stall,
                            status: editVendorStatus.value,
                            password: editVendorPassword.value
                        }
                    }
                );
                savedVendors[index] = toVendorRecord(updatedVendor);
            } catch (error) {
                alert(error.message);
                return;
            }
        }

        editingVendorRow = null;
        editVendorContainer.classList.remove("on");
        editVendorPasswordRequirement.reset();
        resetPasswordVisibility(editVendorPassword, editVendorPasswordEye);
        renderVendorRows();
    });

    editVendorForm.querySelector("#Cancel3").addEventListener("click", function() {
        editingVendorRow = null;
        editVendorContainer.classList.remove("on");
        editVendorPasswordRequirement.reset();
        resetPasswordVisibility(editVendorPassword, editVendorPasswordEye);
    });

    // Add a row using the same status pill and layout as the sample vendor.
    document.getElementById("Saveaddvendor").addEventListener("click", async function() {
        const name = document.getElementById("addvendorname").value.trim();
        const email = document.getElementById("addvendoremail").value.trim();
        const stall = document.getElementById("addvendorstallname").value.trim();
        if (!name || !email || !stall) {
            alert("Please fill out all vendor fields!");
            return;
        }

        if (!window.ISKOEATS_DEMO_MODE && !addVendorPasswordRequirement.validate()) {
            addvendorpassword.focus();
            return;
        }

        let account;
        try {
            account = await IskoEatsAuth.api("/admin/vendors", {
                method: "POST",
                body: {
                    name: name,
                    email: email,
                    password: addvendorpassword.value,
                    stallName: stall,
                    status: addVendorStatus.value
                }
            });
        } catch (error) {
            alert(error.message);
            return;
        }
        savedVendors.unshift(toVendorRecord(account));
        adminSearchInput.value = "";
        renderVendorRows();
        document.getElementById("addvendorname").value = "";
        document.getElementById("addvendoremail").value = "";
        addVendorPasswordRequirement.reset();
        resetPasswordVisibility(addvendorpassword, eyeviewvendor);
        document.getElementById("addvendorstallname").value = "";
        addVendorStatus.value = "notverified";
        addVendorContainer.classList.remove("on");
    });

    document.getElementById("Canceladdvendor").addEventListener("click", function() {
        addVendorContainer.classList.remove("on");
        addVendorPasswordRequirement.reset();
        resetPasswordVisibility(addvendorpassword, eyeviewvendor);
    });

    async function loadAccounts() {
        try {
            const results = await Promise.all([
                IskoEatsAuth.api("/admin/customers"),
                IskoEatsAuth.api("/admin/vendors")
            ]);
            savedStudents.splice(
                0,
                savedStudents.length,
                ...results[0].map(toStudentRecord)
            );
            savedVendors.splice(
                0,
                savedVendors.length,
                ...results[1].map(toVendorRecord)
            );
            renderStudentRows();
            renderVendorRows();
        } catch (error) {
            alert(error.message);
        }
    }

    IskoEatsAuth.requireRole("ADMIN")
        .then(function(account) {
            if (account) {
                document.getElementById("AnotherText").textContent = account.name;
                document.getElementById("Logoutbtn").addEventListener("click", function() {
                    IskoEatsAuth.logout().catch(function(error) {
                        alert(error.message);
                    });
                });
                return loadAccounts();
            }
        })
        .catch(function(error) {
            alert(error.message);
        });







    


    // EYE VIEW IN PASSWORD FOR CUSTOMER SO THAT THEY I CAN SEE THE PASSWORD

    const eyeview = document.getElementById("eyeview");
    const password = document.getElementById("customerpassword");


    eyeview.addEventListener("click", () => {
        if (password.type === "password"){
            password.type = "text";
            eyeview.classList.replace("fa-eye-slash", "fa-eye");
        } else {
            password.type = "password";
            eyeview.classList.replace("fa-eye", "fa-eye-slash");
            }   
    });

    // EYE VIEW FOR VENDOR PASSWORD 

    const eyeviewvendor = document.getElementById("eyeviewvendor");
    eyeviewvendor.addEventListener("click", () => {
            if(addvendorpassword.type === "password"){
                addvendorpassword.type = "text";
                eyeviewvendor.classList.replace("fa-eye-slash"  , "fa-eye" );
            } else {
                addvendorpassword.type = "password";
                eyeviewvendor.classList.replace( "fa-eye", "fa-eye-slash");
            }
    });

    const editStudentPasswordEye = document.getElementById("eyevieweditstudent");
    const editVendorPasswordEye = document.getElementById("eyevieweditvendor");

    function togglePasswordVisibility(input, eye) {
        const isVisible = input.type === "password";
        input.type = isVisible ? "text" : "password";
        eye.classList.toggle("fa-eye", isVisible);
        eye.classList.toggle("fa-eye-slash", !isVisible);
        eye.setAttribute("aria-label", isVisible ? "Hide password" : "Show password");
        eye.setAttribute("aria-pressed", String(isVisible));
    }

    function resetPasswordVisibility(input, eye) {
        input.type = "password";
        eye.classList.remove("fa-eye");
        eye.classList.add("fa-eye-slash");
        eye.setAttribute("aria-label", "Show password");
        eye.setAttribute("aria-pressed", "false");
    }

    editStudentPasswordEye.addEventListener("click", function() {
        togglePasswordVisibility(editStudentPassword, editStudentPasswordEye);
    });

    editVendorPasswordEye.addEventListener("click", function() {
        togglePasswordVisibility(editVendorPassword, editVendorPasswordEye);
    });

    [editStudentPasswordEye, editVendorPasswordEye].forEach(function(eye) {
        eye.addEventListener("keydown", function(event) {
            if (event.key === "Enter" || event.key === " ") {
                event.preventDefault();
                togglePasswordVisibility(
                    eye === editStudentPasswordEye ? editStudentPassword : editVendorPassword,
                    eye
                );
            }
        });
    });


    // Claude code, animation for sidebar contents

    document.querySelectorAll('#sidebarcontents a').forEach(link => {
    link.addEventListener('click', e => {
        const box = link.querySelector('.side-options');
        const rect = box.getBoundingClientRect();

        const dot = document.createElement('span');
        dot.className = 'ripple';
        dot.style.left = (e.clientX - rect.left - 10) + 'px';
        dot.style.top  = (e.clientY - rect.top - 10) + 'px';

        box.appendChild(dot);
        setTimeout(() => dot.remove(), 600);
    });
});





// THis is for the message we see for that paperplane for vendor and customer containe at the admin panel


const block = document.getElementById("block");
const innerblock = document.getElementById("innerblock");
const Form = document.getElementById("Form");
const scrap = document.getElementById("scrap");
const send = document.getElementById("send");
const noticeRecipient = document.getElementById("notice-recipient");
const chatbox = document.getElementById("chatbox");
let noticeVendorId = null;

function closeAdminNoticeComposer() {
    block.classList.remove("pop");
    noticeVendorId = null;
    chatbox.value = "";
    send.disabled = true;
    noticeRecipient.textContent = "Choose a vendor's paper-plane icon to send them a notice.";
}

document.addEventListener("click", function(event){
    if (!(event.target instanceof Element)) {
        return;
    }

    const vendorReport = event.target.closest(".vendor-report");
    if (vendorReport) {
        const row = vendorReport.closest(".vendor-row");
        if (!row || !/^\d+$/.test(row.dataset.accountId || "")) {
            alert("Unable to identify this vendor account.");
            return;
        }
        noticeVendorId = row.dataset.accountId;
        noticeRecipient.textContent =
            "To: " + row.querySelector(".vendor-owner").textContent.trim() +
            " (" + row.querySelector(".vendor-stall").textContent.trim() + ")";
        chatbox.value = "";
        send.disabled = false;
        block.classList.add("pop");
        chatbox.focus();
        return;
    }

    if (event.target.closest(".student-report")) {
        alert("Admin notices can currently be sent to vendors only.");
    }
});

scrap.addEventListener("click", function() {
    closeAdminNoticeComposer();
});

send.addEventListener("click", async function() {
    if (!noticeVendorId) {
        alert("Select a vendor using the paper-plane icon before sending a notice.");
        return;
    }

    const message = chatbox.value.trim();
    if (!message) {
        alert("Write a message before sending the notice.");
        chatbox.focus();
        return;
    }

    send.disabled = true;
    scrap.disabled = true;
    try {
        await IskoEatsAuth.api(
            "/admin/vendors/" + encodeURIComponent(noticeVendorId) + "/notices",
            { method: "POST", body: { message: message } }
        );
        closeAdminNoticeComposer();
        alert("Notice sent. It will remain available for 24 hours unless the vendor dismisses it.");
    } catch (error) {
        alert(error.message);
    } finally {
        scrap.disabled = false;
        if (block.classList.contains("pop")) {
            send.disabled = !noticeVendorId;
        }
    }
});

block.addEventListener("click", function(event){
    if (event.target === block) {
        closeAdminNoticeComposer();
    }
});




