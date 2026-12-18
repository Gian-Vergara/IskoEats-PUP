(function () {
    if (window.self !== window.top) {
        document.addEventListener("click", function () {
            window.parent.postMessage("isko-eats:close-sidebar", "*");
        });
        return;
    }

    const links = Array.from(document.querySelectorAll("#sidebarcontents a[href]"));
    const shellPath = normalizePath(window.location.pathname);
    const shellTitle = document.title;
    const sidebar = document.getElementById("Sidebar");
    const openSideTriggers = document.querySelectorAll(".openside");
    const pageFrame = document.createElement("iframe");

    openSideTriggers.forEach(function (trigger) {
        trigger.addEventListener("click", function () {
            const isOpen = sidebar.classList.toggle("active");
            trigger.setAttribute("aria-expanded", String(isOpen));
        });
    });

    document.addEventListener("click", function (event) {
        if (!(event.target instanceof Element)) {
            return;
        }

        if (!sidebar.contains(event.target) && !event.target.closest(".openside")) {
            closeSidebar();
        }
    });

    pageFrame.id = "page-content-frame";
    pageFrame.title = "Page content";
    pageFrame.hidden = true;
    document.body.appendChild(pageFrame);

    window.addEventListener("message", function (event) {
        if (
            event.source === pageFrame.contentWindow &&
            event.data === "isko-eats:close-sidebar"
        ) {
            closeSidebar();
        }
    });

    function normalizePath(path) {
        return path.replace(/\/+$/, "").toLowerCase() || "/";
    }

    function closeSidebar() {
        sidebar.classList.remove("active");
        openSideTriggers.forEach(function (trigger) {
            trigger.setAttribute("aria-expanded", "false");
        });
    }

    function updateActiveLink(path) {
        const currentPath = normalizePath(path);

        links.forEach(function (link) {
            const linkPath = normalizePath(new URL(link.href, window.location.href).pathname);
            const isCurrentPage = linkPath === currentPath;

            link.classList.toggle("active", isCurrentPage);

            if (isCurrentPage) {
                link.setAttribute("aria-current", "page");
            } else {
                link.removeAttribute("aria-current");
            }
        });
    }

    function showPage(url) {
        const targetPath = normalizePath(url.pathname);

        updateActiveLink(targetPath);

        if (targetPath === shellPath) {
            pageFrame.hidden = true;
            document.title = shellTitle;
            return;
        }

        const frameUrl = new URL(url.href);
        frameUrl.searchParams.set("embedded", "1");
        const frameRoute = frameUrl.pathname + frameUrl.search + frameUrl.hash;

        pageFrame.hidden = false;
        if (pageFrame.dataset.route !== frameRoute) {
            pageFrame.dataset.route = frameRoute;
            pageFrame.src = frameUrl.href;
        }
    }

    links.forEach(function (link) {
        link.addEventListener("click", function (event) {
            if (
                event.button !== 0 ||
                event.metaKey ||
                event.ctrlKey ||
                event.shiftKey ||
                event.altKey
            ) {
                return;
            }

            const url = new URL(link.href, window.location.href);
            if (url.origin !== window.location.origin) {
                return;
            }

            event.preventDefault();

            if (normalizePath(url.pathname) === normalizePath(window.location.pathname)) {
                return;
            }

            window.history.pushState({}, "", url.href);
            showPage(url);
        });
    });

    window.addEventListener("popstate", function () {
        showPage(new URL(window.location.href));
    });

    pageFrame.addEventListener("load", function () {
        if (!pageFrame.hidden && pageFrame.contentDocument) {
            document.title = pageFrame.contentDocument.title || shellTitle;
        }
    });

    updateActiveLink(window.location.pathname);
})();
