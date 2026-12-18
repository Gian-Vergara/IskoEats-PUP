# School-Project-2
PUP Food Web ISKO EATS

WELCOME DEVELOPERS

    This is a school project for PUP for requirements

For automatic role detection and independent Customer, Vendor, and Admin sessions in one browser profile, start at the shared login:

- Login: `http://auth.localhost:5500/Login/index.html`
- Customer portal: `http://customer.localhost:5500/Customer/index.html`
- Vendor portal: `http://vendor.localhost:5500/Vendor/index.html`
- Admin portal: `http://admin.localhost:5500/AdminUIFinal/Admin.html`

The backend authenticates the submitted credentials, then issues a short-lived, single-use handoff that is exchanged on the account's role hostname. The role hostname receives its own host-only session cookie; the shared login hostname does not retain an authenticated session. Keep the frontend on port `5500`. If overriding `APP_CORS_ALLOWED_ORIGINS`, include `http://auth.localhost:5500` and all three role origins.

For a separately hosted backend, set `window.ISKOEATS_API_BASE` and `window.ISKOEATS_LOGIN_URL` before loading `auth.js` on each frontend origin. Configure `APP_CUSTOMER_API_HOST`, `APP_VENDOR_API_HOST`, `APP_ADMIN_API_HOST` plus the portal origin environment variables. Use distinct role-specific API hostnames under the same site and ensure the backend receives each configured API hostname. Same-origin rewrites require additional trusted host-forwarding configuration; a single shared API hostname does not isolate role sessions. If the backend runs multiple instances, use sticky sessions or a shared Spring Session store.