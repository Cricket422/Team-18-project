async function loadAccount() {
    try {
        const account = await api("GET", "/api/me");
        document.getElementById("acctName").textContent = account.displayName;
        document.getElementById("acctEmail").textContent = account.email;
        await loadSoftware();
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("login.html");
        } else {
            document.getElementById("acctName").textContent = error.message;
        }
    }
}
async function loadSoftware() {
    const table = document.getElementById("SoftwareTable");
    const listMessage = document.getElementById("software-list-message");
    table.replaceChildren();
    listMessage.textContent = "";

    try {
        const apps = await api("GET", "/api/me/apps");

        if (apps.length === 0) {
            const cell = table.insertRow().insertCell();
            cell.colSpan = 4;
            cell.textContent = "You haven’t saved any software yet.";
            return;
        }

        apps.forEach((app, index) => {
            const row = table.insertRow();
            row.insertCell().textContent = index + 1;
            row.insertCell().textContent = app.category;
            row.insertCell().textContent = app.appName;
            const removeButton = document.createElement("button");
            removeButton.type = "button";
            removeButton.className = "btn btn-danger btn-sm";
            removeButton.textContent = "Remove";
            removeButton.setAttribute("aria-label", "Remove " + app.appName);

            removeButton.addEventListener("click", async () => {
                removeButton.disabled = true;

                try {
                    await api("DELETE", "/api/me/apps/" + app.appId);
                    await loadSoftware();
                } catch (error) {
                    if (error.status === 401) {
                        window.location.replace("login.html");
                        return;
                    }

                    listMessage.textContent = error.message;
                    removeButton.disabled = false;
                }
            });

            row.insertCell().appendChild(removeButton);
        });
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("login.html");
            return;
        }

        const cell = table.insertRow().insertCell();
        cell.colSpan = 4;
        cell.textContent = "Couldn’t load your saved software. Please refresh to try again.";
    }
}
loadAccount();
const logoutButton = document.getElementById("logout-button");

logoutButton.addEventListener("click", async () => {
    logoutButton.disabled = true;

    try {
        await api("POST", "/api/auth/logout");
        window.location.replace("login.html");
    } catch (error) {
        document.getElementById("logout-message").textContent = error.message;
        logoutButton.disabled = false;
    }
});
const softwareForm = document.getElementById("add-software-form");
const softwareMessage = document.getElementById("software-message");
const softwareModal = document.getElementById("addSoftwareModal");
const addButton = softwareModal.querySelector('button[type="submit"]');

softwareForm.addEventListener("submit", async (event) => {
    event.preventDefault();

    const appName = document.getElementById("SoftwareName").value.trim();
    if (!appName) {
        softwareMessage.textContent = "Enter a software name.";
        return;
    }

    addButton.disabled = true;
    softwareMessage.textContent = "Saving…";

    try {
        await api("POST", "/api/me/apps", { appName });
        softwareForm.reset();
        softwareMessage.textContent = "";
        bootstrap.Modal.getOrCreateInstance(softwareModal).hide();
        await loadSoftware();
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("login.html");
            return;
        }
        softwareMessage.textContent = error.message;
    } finally {
        addButton.disabled = false;
    }
});
