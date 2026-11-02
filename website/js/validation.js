const form = document.getElementById("hardwareForm");
const successMessage = document.getElementById("formSuccess");

const fields = [
    document.getElementById("cpu"),
    document.getElementById("ram"),
    document.getElementById("motherboard")
];

function validateField(field) {
    const value = field.value.trim();
    let isValid = true;

    if (value === "") {
        isValid = false;
    }

    if (field.id === "ram" && value !== "") {
        const ram = Number(value);

        if (!Number.isInteger(ram) || ram <= 0) {
            isValid = false;
        }
    }

    field.classList.toggle("is-invalid", !isValid);
    field.classList.toggle("is-valid", isValid);

    field.setAttribute("aria-invalid", String(!isValid));

    return isValid;
}

form.addEventListener("submit", function (event) {
    event.preventDefault();

    let formIsValid = true;

    fields.forEach(function (field) {
        if (!validateField(field)) {
            formIsValid = false;
        }
    });

    successMessage.classList.toggle("d-none", !formIsValid);

    if (formIsValid) {
        console.log("Hardware specifications validated.");
    }
});

fields.forEach(function (field) {
    field.addEventListener("input", function () {
        validateField(field);
        successMessage.classList.add("d-none");
    });
});