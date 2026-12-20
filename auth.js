(function () {
   
    const hostname = window.location.hostname || "127.0.0.1";
    const isLocalHost = hostname === "localhost" ||
        hostname === "127.0.0.1" ||
        hostname.endsWith(".localhost");
    const defaultApiBase = isLocalHost
        ? "http://" + hostname + ":8080/api"
        : "https://iskoeats-pup.onrender.com/api";
    const API_BASE_URL = window.ISKOEATS_API_BASE || defaultApiBase;
    const LOGIN_URL = window.ISKOEATS_LOGIN_URL ||
    "https://iskoeats-pup.vercel.app/Login/index.html";

    window.ISKOEATS_API_BASE = API_BASE_URL;
    window.ISKOEATS_LOGIN_URL = LOGIN_URL;
    const DEMO_STORAGE_KEY = "iskoeats.admin.demo.v1";
    const PORTAL_ROLE_HEADER = "X-ISKOEATS-PORTAL";
    let activePortalRole = null;

    function redirectToLogin(reason) {
        const loginPage = new URL(LOGIN_URL);
        loginPage.searchParams.set("reason", reason);
        window.location.replace(loginPage.href);
    }

    function isDemoMode() {
        return window.ISKOEATS_DEMO_MODE === true;
    }

    function validateDemoRecord(account, role) {
        if (!account || typeof account !== "object") {
            throw new TypeError("Demo account data is invalid; clear this browser's demo data to reset it.");
        }

        const hasPassword =
            Object.prototype.hasOwnProperty.call(account, "password") ||
            Object.prototype.hasOwnProperty.call(account, "passwordHash");
        const validStatus = role === "VENDOR"
            ? ["verified", "notverified"].indexOf(account.status) !== -1
            : ["Approved", "Pending", "Rejected"].indexOf(account.status) !== -1;
        const validCommonFields =
            account &&
            Number.isSafeInteger(account.id) &&
            typeof account.name === "string" &&
            typeof account.email === "string" &&
            account.role === role &&
            validStatus &&
            !hasPassword;

        if (!validCommonFields) {
            throw new TypeError("Demo account data is invalid; clear this browser's demo data to reset it.");
        }

        if (role === "CUSTOMER" && typeof account.studentNumber !== "string") {
            throw new TypeError("Demo customer data is invalid; clear this browser's demo data to reset it.");
        }
        if (
            role === "VENDOR" &&
            typeof account.stallName !== "string"
        ) {
            throw new TypeError("Demo vendor data is invalid; clear this browser's demo data to reset it.");
        }
    }

    function readDemoState() {
        const serializedState = window.localStorage.getItem(DEMO_STORAGE_KEY);
        const state = serializedState === null
            ? { nextId: 1, customers: [], vendors: [] }
            : JSON.parse(serializedState);

        if (
            !state ||
            !Number.isSafeInteger(state.nextId) ||
            state.nextId < 1 ||
            !Array.isArray(state.customers) ||
            !Array.isArray(state.vendors)
        ) {
            throw new TypeError("Demo account data is invalid; clear this browser's demo data to reset it.");
        }

        let customersNeedApproval = false;
        let vendorsNeedMigration = false;
        state.customers.forEach(function(account) {
            validateDemoRecord(account, "CUSTOMER");
            if (account.status !== "Approved") {
                account.status = "Approved";
                customersNeedApproval = true;
            }
        });
        state.vendors.forEach(function(account) {
            if (account && typeof account === "object" &&
                ["verified", "notverified"].indexOf(account.status) === -1 &&
                ["verified", "notverified"].indexOf(account.verification) !== -1
            ) {
                account.status = account.verification;
                vendorsNeedMigration = true;
            }
            if (
                account &&
                typeof account === "object" &&
                Object.prototype.hasOwnProperty.call(account, "verification")
            ) {
                delete account.verification;
                vendorsNeedMigration = true;
            }
            validateDemoRecord(account, "VENDOR");
        });

        const highestId = state.customers.concat(state.vendors).reduce(function(highest, account) {
            return Math.max(highest, account.id);
        }, 0);
        if (state.nextId <= highestId) {
            throw new TypeError("Demo account data is invalid; clear this browser's demo data to reset it.");
        }

        if (customersNeedApproval || vendorsNeedMigration) {
            saveDemoState(state);
        }

        return state;
    }

    function saveDemoState(state) {
        window.localStorage.setItem(DEMO_STORAGE_KEY, JSON.stringify(state));
    }

    function requiredDemoText(body, field, label) {
        if (typeof body[field] !== "string" || !body[field].trim()) {
            throw new TypeError(label + " is required.");
        }
        return body[field].trim();
    }

    function demoRequestBody(options) {
        const body = options && options.body;
        if (body === undefined || body === null) {
            return {};
        }
        if (typeof body === "string") {
            return JSON.parse(body);
        }
        if (typeof body !== "object" || Array.isArray(body)) {
            throw new TypeError("The demo request body is invalid.");
        }
        return body;
    }

    function assertDemoEmailAvailable(state, email, exceptId) {
        const normalizedEmail = email.toLowerCase();
        const isUsed = state.customers.concat(state.vendors).some(function(account) {
            return account.id !== exceptId && account.email.toLowerCase() === normalizedEmail;
        });
        if (isUsed) {
            throw new Error("That email is already in use.");
        }
    }

    function demoApi(path, options) {
        const request = options || {};
        const method = (request.method || "GET").toUpperCase();
        const route = path.match(/^\/admin\/(customers|vendors)(?:\/(\d+))?$/);
        if (!route) {
            throw new Error("This request is not available in admin demo mode.");
        }

        const collection = route[1];
        const accountId = route[2] ? Number(route[2]) : null;
        const state = readDemoState();
        const accounts = state[collection];

        if (method === "GET" && accountId === null) {
            return accounts.map(function(account) {
                return Object.assign({}, account);
            });
        }

        if (method === "POST" && accountId === null) {
            const body = demoRequestBody(request);
            const name = requiredDemoText(body, "name", "Name");
            const email = requiredDemoText(body, "email", "Email").toLowerCase();
            assertDemoEmailAvailable(state, email, null);

            let account;
            if (collection === "customers") {
                const studentNumber = requiredDemoText(body, "studentNumber", "Student number");
                if (state.customers.some(function(customer) {
                    return customer.studentNumber === studentNumber;
                })) {
                    throw new Error("That student number is already in use.");
                }
                account = {
                    id: state.nextId,
                    name: name,
                    email: email,
                    role: "CUSTOMER",
                    studentNumber: studentNumber,
                    stallName: null,
                    status: "Approved",
                    createdAt: new Date().toISOString()
                };
            } else {
                const stallName = requiredDemoText(body, "stallName", "Stall name");
                const status = body.status || "notverified";
                if (["verified", "notverified"].indexOf(status) === -1) {
                    throw new TypeError("Vendor status is invalid.");
                }
                account = {
                    id: state.nextId,
                    name: name,
                    email: email,
                    role: "VENDOR",
                    studentNumber: null,
                    stallName: stallName,
                    status: status,
                    createdAt: new Date().toISOString()
                };
            }

            state.nextId += 1;
            accounts.push(account);
            saveDemoState(state);
            return Object.assign({}, account);
        }

        if (accountId === null || !Number.isSafeInteger(accountId)) {
            throw new Error("A valid demo account ID is required.");
        }

        const accountIndex = accounts.findIndex(function(account) {
            return account.id === accountId;
        });
        if (accountIndex === -1) {
            throw new Error("Demo account was not found.");
        }

        if (method === "DELETE") {
            accounts.splice(accountIndex, 1);
            saveDemoState(state);
            return null;
        }

        if (method !== "PUT") {
            throw new Error("This request method is not available in admin demo mode.");
        }

        const body = demoRequestBody(request);
        const name = requiredDemoText(body, "name", "Name");
        const email = requiredDemoText(body, "email", "Email").toLowerCase();
        assertDemoEmailAvailable(state, email, accountId);

        let updatedAccount;
        if (collection === "customers") {
            const studentNumber = requiredDemoText(body, "studentNumber", "Student number");
            if (state.customers.some(function(customer) {
                return customer.id !== accountId && customer.studentNumber === studentNumber;
            })) {
                throw new Error("That student number is already in use.");
            }
            updatedAccount = {
                id: accountId,
                name: name,
                email: email,
                role: "CUSTOMER",
                studentNumber: studentNumber,
                stallName: null,
                status: "Approved",
                createdAt: accounts[accountIndex].createdAt
            };
        } else {
            const stallName = requiredDemoText(body, "stallName", "Stall name");
            const status = body.status;
            if (["verified", "notverified"].indexOf(status) === -1) {
                throw new TypeError("Vendor status is invalid.");
            }
            updatedAccount = {
                id: accountId,
                name: name,
                email: email,
                role: "VENDOR",
                studentNumber: null,
                stallName: stallName,
                status: status,
                createdAt: accounts[accountIndex].createdAt
            };
        }

        accounts[accountIndex] = updatedAccount;
        saveDemoState(state);
        return Object.assign({}, updatedAccount);
    }

    async function readResponse(response) {
        const responseText = await response.text();
        let data = null;

        if (responseText) {
            try {
                data = JSON.parse(responseText);
            } catch {
                data = responseText;
            }
        }

        if (!response.ok) {
            const message =
                data && typeof data.message === "string"
                    ? data.message
                    : "The request failed with status " + response.status + ".";
            const error = new Error(message);
            error.status = response.status;
            error.code = data && typeof data.code === "string" ? data.code : null;
            error.vendorId = Number.isSafeInteger(data && data.vendorId) ? data.vendorId : null;
            throw error;
        }

        return data;
    }

    async function getCsrfToken() {
        const headers = { Accept: "application/json" };
        if (activePortalRole) {
            headers[PORTAL_ROLE_HEADER] = activePortalRole;
        }
        const response = await fetch(API_BASE_URL + "/auth/csrf", {
            credentials: "include",
            headers: headers
        });
        const data = await readResponse(response);

        if (!data || typeof data.token !== "string") {
            throw new Error("The server did not provide a CSRF token.");
        }

        return data.token;
    }

    async function sendRequest(path, options) {
        const response = await fetch(API_BASE_URL + path, options);
        return readResponse(response);
    }

    async function api(path, options) {
        if (isDemoMode()) {
            return demoApi(path, options);
        }

        const requestOptions = Object.assign({}, options || {});
        const method = (requestOptions.method || "GET").toUpperCase();
        const headers = Object.assign(
            { Accept: "application/json" },
            requestOptions.headers || {}
        );

        if (
            requestOptions.body !== undefined &&
            requestOptions.body !== null &&
            typeof requestOptions.body !== "string" &&
            !(requestOptions.body instanceof FormData) &&
            !(requestOptions.body instanceof URLSearchParams)
        ) {
            requestOptions.body = JSON.stringify(requestOptions.body);
        }

        if (
            requestOptions.body !== undefined &&
            requestOptions.body !== null &&
            !headers["Content-Type"] &&
            !(requestOptions.body instanceof FormData)
        ) {
            headers["Content-Type"] = "application/json";
        }

        if (["GET", "HEAD", "OPTIONS"].indexOf(method) === -1) {
            headers["X-XSRF-TOKEN"] = await getCsrfToken();
        }
        if (activePortalRole) {
            headers[PORTAL_ROLE_HEADER] = activePortalRole;
        }

        requestOptions.method = method;
        requestOptions.headers = headers;
        requestOptions.credentials = "include";
        try {
            return await sendRequest(path, requestOptions);
        } catch (error) {
            if (error.status === 401) {
                redirectToLogin(
                    error.code === "account-deleted" ? "account-deleted" : "session-expired"
                );
            }
            throw error;
        }
    }

    async function login(email, password) {
        const csrfToken = await getCsrfToken();
        const formData = new URLSearchParams();
        formData.set("email", email);
        formData.set("password", password);

        return sendRequest("/auth/login", {
            method: "POST",
            credentials: "include",
            headers: {
                Accept: "application/json",
                "Content-Type": "application/x-www-form-urlencoded",
                "X-XSRF-TOKEN": csrfToken
            },
            body: formData
        });
    }

    async function exchange(ticket) {
        const csrfToken = await getCsrfToken();
        return sendRequest("/auth/exchange", {
            method: "POST",
            credentials: "include",
            headers: {
                Accept: "application/json",
                "Content-Type": "application/json",
                "X-XSRF-TOKEN": csrfToken
            },
            body: JSON.stringify({ ticket: ticket })
        });
    }

    async function requireRole(role) {
        if (["ADMIN", "CUSTOMER", "VENDOR"].indexOf(role) === -1) {
            throw new TypeError("The requested portal role is invalid.");
        }
        activePortalRole = role;

        if (isDemoMode()) {
            document.documentElement.classList.remove("auth-pending");
            if (role !== "ADMIN") {
                throw new Error("Demo mode only allows the Admin page.");
            }
            return { id: 0, name: "System Admin", role: "ADMIN" };
        }

        let account;

        try {
            account = await api("/auth/me");
        } catch (error) {
            document.documentElement.classList.remove("auth-pending");
            if (error.status === 401) {
                return null;
            }
            throw error;
        }

        document.documentElement.classList.remove("auth-pending");
        if (!account || account.role !== role) {
            throw new Error("This account is not authorized to view this page.");
        }
        return account;
    }

    async function logout() {
        if (isDemoMode()) {
            window.location.replace(LOGIN_URL);
            return;
        }

        await api("/auth/logout", { method: "POST" });
        window.location.replace(LOGIN_URL);
    }

    window.IskoEatsAuth = Object.freeze({
        api: api,
        login: login,
        exchange: exchange,
        logout: logout,
        requireRole: requireRole
    });
})();
