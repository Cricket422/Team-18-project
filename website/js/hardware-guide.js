document.addEventListener("DOMContentLoaded", function () {
    const sectionId = window.location.hash.substring(1);

    if (!sectionId) {
        return;
    }

    const section = document.getElementById(sectionId);

    if (!section || !section.classList.contains("accordion-collapse")) {
        return;
    }

    const accordion = bootstrap.Collapse.getOrCreateInstance(section, {
        toggle: false
    });

    accordion.show();

    section.addEventListener("shown.bs.collapse", function () {
        section.scrollIntoView({
            behavior: "smooth",
            block: "start"
        });
    }, { once: true });
});