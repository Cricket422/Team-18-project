let selectedComputer = null;
async function loadAccount() {
    try {
        const account = await api("GET", "/api/me");
        document.getElementById("account-name").textContent = account.displayName;
        document.getElementById("account-email").textContent = account.email;
        await loadSoftware();
        await loadHardware();
        await loadWishlist();
        await loadBuildChoices();
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("login.html");
        } else {
            document.getElementById("account-name").textContent = error.message;
        }
    }
}
async function loadSoftware() {
    const table = document.getElementById("SoftwareTable");
    table.replaceChildren();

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

                    alert(error.message);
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
async function loadHardware() {
    const table = document.getElementById("saved-computers-table");
    table.replaceChildren();

    try {
        const computers = await api("GET", "/api/me/computers");

        if (computers.length === 0) {
            const cell = table.insertRow().insertCell();
            cell.colSpan = 5;
            cell.textContent = "You haven’t saved any computers yet.";
            return;
        }

        computers.forEach((computer, index) => {
            const row = table.insertRow();
            row.insertCell().textContent = index + 1;
            row.insertCell().textContent = computer.formFactor;
            row.insertCell().textContent = computer.nickname || computer.model;
            row.insertCell().textContent = computer.brand;
            const editButton = document.createElement("button");
            editButton.type = "button";
            editButton.className = "btn btn-warning btn-sm";
            editButton.textContent = "Edit";
            editButton.setAttribute("data-bs-toggle", "modal");
            editButton.setAttribute("data-bs-target", "#hardwareModal");
            editButton.setAttribute("data-bs-whatever", computer.nickname || computer.model);

            editButton.addEventListener("click", () => {
                selectedComputer = computer;
                document.getElementById("HardwareName").value = computer.nickname || "";
                const companyField = document.getElementById("CompanyName");
                companyField.value = computer.brand;
                companyField.readOnly = true;
            });

            row.insertCell().appendChild(editButton);
        });
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("login.html");
            return;
        }

        const cell = table.insertRow().insertCell();
        cell.colSpan = 5;
        cell.textContent = "Couldn’t load your saved computers.";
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
        alert(error.message);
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
const hardwareForm = document.getElementById("edit-hardware-form");
const hardwareModal = document.getElementById("hardwareModal");
const saveHardwareButton = hardwareModal.querySelector('button[type="submit"]');

hardwareForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!selectedComputer || saveHardwareButton.disabled) return;

    const computer = selectedComputer;
    const nickname = document.getElementById("HardwareName").value.trim();
    saveHardwareButton.disabled = true;

    try {
        await api("PUT", "/api/me/computers/" + computer.userComputerId, {
            nickname: nickname || null,
            ramGb: computer.ramGb,
            storageGb: computer.storageGb
        });

        bootstrap.Modal.getOrCreateInstance(hardwareModal).hide();
        await loadHardware();
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("login.html");
            return;
        }
        alert(error.message);
    } finally {
        saveHardwareButton.disabled = false;
    }
});
const deleteHardwareButton = document.getElementById("delete-hardware-button");

deleteHardwareButton.addEventListener("click", async () => {
    if (!selectedComputer) return;

    const computer = selectedComputer;
    const name = computer.nickname || computer.model;

    if (!window.confirm(`Remove "${name}" from your saved computers?`)) {
        return;
    }

    deleteHardwareButton.disabled = true;
    saveHardwareButton.disabled = true;

    try {
        await api("DELETE", "/api/me/computers/" + computer.userComputerId);
        selectedComputer = null;
        bootstrap.Modal.getOrCreateInstance(hardwareModal).hide();
        await loadHardware();
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("login.html");
            return;
        }
        alert(error.message);
    } finally {
        deleteHardwareButton.disabled = false;
        saveHardwareButton.disabled = false;
    }
});
async function loadWishlist() {
    const message = document.getElementById("wishlist-message");
    message.textContent = "Loading wishlist…";

    try {
        const buildId = document.getElementById("fitBuild").value;
        let url = "/api/me/wishlist";

        if (buildId) {
            url += "?build=" + encodeURIComponent(buildId);
        }

        const items = await api("GET", url);
        showWishlistItems(items);

        message.textContent = "";
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("login.html");
            return;
        }
        message.textContent = error.message;
    }
}

function showWishlistItems(items) {
    const box = document.getElementById("wishlist");
    box.replaceChildren();

    if (items.length === 0) {
        box.textContent = "Your wishlist is empty.";
        return;
    }

    items.forEach((item) => {
        const card = document.createElement("div");
        card.className = "card mb-2";

        const body = document.createElement("div");
        body.className = "card-body";

        const name = document.createElement("strong");
        name.textContent = item.part.name;
        body.appendChild(name);
        const details = document.createElement("p");
        details.className = "small text-muted mb-1";

        const partType = item.part.partType.toUpperCase();
        const addedDate = new Date(item.addedAt).toLocaleDateString("en-GB");

        details.textContent = `${partType} · Added ${addedDate}`;
        body.appendChild(details);

        if (item.note) {
            const note = document.createElement("p");
            note.className = "mb-0 mt-1 fst-italic";
            note.textContent = item.note;
            body.appendChild(note);
        }

        if (item.fit) {
            const fit = item.fit;
            const summary = document.createElement("p");
            summary.className = "small mb-1";

            let action;
            if (fit.action === "in build") {
                action = `Already in ${fit.buildName}`;
            } else if (fit.action === "replace") {
                action = `Would replace ${fit.replaces.join(", ")} in ${fit.buildName}`;
            } else {
                action = `Would add to ${fit.buildName}`;
            }
            summary.textContent = `${action}: ${fit.verdict || "Nothing to compare yet"}`;
            body.appendChild(summary);

            const warnings = fit.checks.filter(check => check.status !== "ok");
            if (warnings.length > 0) {
                const list = document.createElement("ul");
                list.className = "small mb-2";
                for (const warning of warnings) {
                    const line = document.createElement("li");
                    line.textContent = warning.message;
                    list.appendChild(line);
                }
                body.appendChild(list);
            }
        }

        const noteButton = document.createElement("button");
        noteButton.type = "button";
        noteButton.className = "btn btn-sm btn-outline-secondary";
        noteButton.textContent = item.note ? "Edit note" : "Add note";

        const form = document.createElement("form");
        form.className = "mt-2";
        form.hidden = true;

        const label = document.createElement("label");
        label.className = "form-label";
        label.textContent = "Note (up to 200 characters; leave blank to clear)";
        const input = document.createElement("textarea");
        input.id = "wishlist-note-" + item.itemId;
        label.htmlFor = input.id;
        input.className = "form-control mb-2";
        input.maxLength = 200;
        input.rows = 2;

        const save = document.createElement("button");
        save.type = "submit";
        save.className = "btn btn-sm btn-primary me-2";
        save.textContent = "Save note";
        const cancel = document.createElement("button");
        cancel.type = "button";
        cancel.className = "btn btn-sm btn-secondary";
        cancel.textContent = "Cancel";
        form.append(label, input, save, cancel);

        noteButton.addEventListener("click", () => {
            input.value = item.note || "";
            noteButton.hidden = true;
            form.hidden = false;
            input.focus();
        });
        cancel.addEventListener("click", () => {
            form.hidden = true;
            noteButton.hidden = false;
            noteButton.focus();
        });
        form.addEventListener("submit", async (event) => {
            event.preventDefault();
            if (save.disabled) return;
            save.disabled = true;
            cancel.disabled = true;
            input.readOnly = true;
            try {
                await api("PATCH", "/api/me/wishlist/" + item.itemId, {
                    note: input.value.trim()
                });
                await loadWishlist();
            } catch (error) {
                if (error.status === 401) {
                    window.location.replace("login.html");
                    return;
                }
                document.getElementById("wishlist-message").textContent = error.message;
            } finally {
                save.disabled = false;
                cancel.disabled = false;
                input.readOnly = false;
            }
        });
        body.append(noteButton, form);
        const removeButton = document.createElement("button");
        removeButton.type = "button";
        removeButton.className = "btn btn-sm btn-outline-danger ms-2";
        removeButton.textContent = "Remove";

        const confirmation = document.createElement("div");
        confirmation.className = "mt-2";
        confirmation.hidden = true;

        const question = document.createElement("p");
        question.className = "mb-2";
        question.textContent = `Remove ${item.part.name} from your wishlist?`;

        const confirmRemove = document.createElement("button");
        confirmRemove.type = "button";
        confirmRemove.className = "btn btn-sm btn-danger me-2";
        confirmRemove.textContent = "Yes, remove";

        const keepItem = document.createElement("button");
        keepItem.type = "button";
        keepItem.className = "btn btn-sm btn-secondary";
        keepItem.textContent = "Keep item";

        confirmation.append(question, confirmRemove, keepItem);
        body.append(removeButton, confirmation);

        removeButton.addEventListener("click", () => {
            removeButton.hidden = true;
            confirmation.hidden = false;
            keepItem.focus();
        });

        keepItem.addEventListener("click", () => {
            confirmation.hidden = true;
            removeButton.hidden = false;
            removeButton.focus();
        });

        confirmRemove.addEventListener("click", async () => {
            confirmRemove.disabled = true;
            keepItem.disabled = true;

            try {
                await api("DELETE", "/api/me/wishlist/" + item.itemId);
                await loadWishlist();
            } catch (error) {
                if (error.status === 401) {
                    window.location.replace("login.html");
                    return;
                }

                document.getElementById("wishlist-message").textContent = error.message;
            } finally {
                confirmRemove.disabled = false;
                keepItem.disabled = false;
            }
        });
        card.appendChild(body);
        box.appendChild(card);
    });
}
async function loadBuildChoices() {
    const select = document.getElementById("fitBuild");
    const message = document.getElementById("wishlist-message");

    try {
        const builds = await api("GET", "/api/me/builds");

        // Keep the default option from account.html.
        select.options.length = 1;

        for (const build of builds) {
            select.add(new Option(build.name, build.buildId));
        }
    } catch (error) {
        if (error.status === 401) {
            window.location.replace("login.html");
            return;
        }
        message.textContent = "Couldn’t load your saved builds. " + error.message;
    }
    document.getElementById("fitBuild").addEventListener("change", loadWishlist);
}