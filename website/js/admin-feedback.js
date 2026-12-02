(() => {
  const panel = document.getElementById("admin-panel");
  const rows = document.getElementById("feedback-rows");
  const status = document.getElementById("feedback-status");
  const search = document.getElementById("feedback-search");
  const more = document.getElementById("feedback-more");
  const detail = document.getElementById("feedback-detail");
  const subject = document.getElementById("feedback-subject");
  const message = document.getElementById("feedback-message");
  const loaded = [];
  let total = 0;
  let queueVersion = 0;
  const queueStatus = document.getElementById("queue-status");
  const queueAssignee = document.getElementById("queue-assignee");
  const privacyReviewFilter = document.getElementById("privacy-review-filter");
  let selection = 0;
  let adminId;

  function senderName(sender) {
    return sender?.displayName || sender?.email || "Unknown sender";
  }

  function choice(labelText, values, current) {
    const label = document.createElement("label");
    label.className = "form-label";
    label.textContent = labelText;
    const select = document.createElement("select");
    select.className = "form-select";
    for (const [value, caption] of values) {
      select.add(new Option(caption, value));
    }
    select.value = current;
    select.required = true;
    label.append(select);
    return { label, select };
  }

  function showAssignment(feedback) {
    detail.querySelector(".feedback-assignment")?.remove();
    const box = document.createElement("div");
    box.className = "feedback-assignment mt-3";
    const label = document.createElement("p");
    label.setAttribute("role", "status");
    const assignee = feedback.assignedTo;
    const mine = assignee != null && adminId != null && assignee.userId === adminId;
    label.textContent = mine ? "Assigned to you" :
      assignee ? "Assigned to " + senderName(assignee) : "Unassigned";
    box.append(label);
    detail.append(box);

    if (adminId == null || (assignee && !mine)) return;
    const button = document.createElement("button");
    button.type = "button";
    button.className = "btn btn-outline-dark";
    button.textContent = mine ? "Unassign" : "Assign to me";
    box.append(button);

    button.addEventListener("click", async () => {
      if (button.disabled) return;
      button.disabled = true;
      const request = selection;
      const url = "/api/admin/feedback/" +
        encodeURIComponent(feedback.feedbackId) + "/assignee";
      try {
        if (mine) await api("DELETE", url);
        else await api("PUT", url, { adminId });
        if (request === selection) {
          if (queueAssignee.value) await reloadQueue();
          else await openFeedback(feedback.feedbackId);
        }
      } catch (error) {
        label.textContent = error.message || "Could not update assignment.";
        button.disabled = false;
      }
    });
  }

  function showComments(feedback) {
    detail.querySelector(".feedback-comments")?.remove();
    const section = document.createElement("section");
    section.className = "feedback-comments mt-4";
    const heading = document.createElement("h3");
    heading.textContent = "Comments";
    section.append(heading);

    if (!feedback.comments.length) {
      const empty = document.createElement("p");
      empty.textContent = "No comments yet.";
      section.append(empty);
    }
    for (const comment of feedback.comments) {
      const entry = document.createElement("div");
      entry.className = "border-start ps-3 mb-3";
      const meta = document.createElement("strong");
      const kind = comment.internal ? "Internal note" : "Reply to sender";
      meta.textContent = kind + " · " + senderName(comment.author);
      const body = document.createElement("p");
      body.style.whiteSpace = "pre-wrap";
      body.textContent = comment.body;
      entry.append(meta, body);

      const editButton = document.createElement("button");
      editButton.type = "button";
      editButton.className = "btn btn-outline-secondary btn-sm mb-2";
      editButton.textContent = "Edit comment";

      editButton.addEventListener("click", () => {
        editButton.hidden = true;

        const editor = document.createElement("div");

        const textarea = document.createElement("textarea");
        textarea.className = "form-control mb-2";
        textarea.rows = 3;
        textarea.maxLength = 5000;
        textarea.value = comment.body;

        const saveButton = document.createElement("button");
        saveButton.type = "button";
        saveButton.className = "btn btn-success btn-sm me-2";
        saveButton.textContent = "Save changes";

        const cancelButton = document.createElement("button");
        cancelButton.type = "button";
        cancelButton.className = "btn btn-secondary btn-sm";
        cancelButton.textContent = "Cancel";

        const editStatus = document.createElement("p");
        editStatus.className = "mt-2";
        editStatus.setAttribute("role", "status");

        editor.append(textarea, saveButton, cancelButton, editStatus);
        entry.append(editor);

        cancelButton.addEventListener("click", () => {
          editor.remove();
          editButton.hidden = false;
        });

        saveButton.addEventListener("click", async () => {
          const updatedBody = textarea.value.trim();

          if (!updatedBody) {
            editStatus.textContent = "Comment cannot be empty.";
            return;
          }

          saveButton.disabled = true;
          editStatus.textContent = "Saving changes...";

          try {
            await api(
              "PATCH",
              "/api/admin/feedback/" +
                encodeURIComponent(feedback.feedbackId) +
                "/comments/" +
                encodeURIComponent(comment.commentId),
              { body: updatedBody },
            );

            await openFeedback(feedback.feedbackId);
          } catch (error) {
            editStatus.textContent =
              error.message || "Could not update comment.";
            saveButton.disabled = false;
          }
        });
      });

      entry.append(editButton);
      section.append(entry);
    }

    const form = document.createElement("form");
    const audience = choice("Who can see this comment?", [
      ["", "Choose visibility"],
      ["internal", "Internal note — administrators only"],
      ["reply", "Reply to sender — visible to the sender"]
    ], "");
    const label = document.createElement("label");
    label.className = "form-label d-block";
    label.textContent = "Comment";
    const input = document.createElement("textarea");
    input.className = "form-control";
    input.rows = 3;
    input.maxLength = 5000;
    input.required = true;
    label.append(input);
    const send = document.createElement("button");
    send.type = "submit";
    send.className = "btn btn-primary";
    send.textContent = "Add comment";
    const result = document.createElement("p");
    result.className = "mt-2";
    result.setAttribute("role", "status");
    form.append(audience.label, label, send, result);
    section.append(form);
    detail.append(section);

    form.addEventListener("submit", async event => {
      event.preventDefault();
      if (send.disabled) return;
      const body = input.value.trim();
      if (!body) {
        result.textContent = "Enter a comment before sending.";
        input.focus();
        return;
      }
      const request = selection;
      const internal = audience.select.value === "internal";
      send.disabled = input.disabled = audience.select.disabled = true;
      result.textContent = "Sending…";
      try {
        await api("POST", "/api/admin/feedback/" +
          encodeURIComponent(feedback.feedbackId) + "/comments", { body, internal });
        if (request === selection) await openFeedback(feedback.feedbackId);
      } catch (error) {
        result.textContent = error.message || "Could not send the comment.";
        send.disabled = input.disabled = audience.select.disabled = false;
      }
    });
  }

  function showFeedbackEditor(feedback) {
    detail.querySelector("form")?.remove();
    const form = document.createElement("form");
    form.className = "d-flex flex-wrap align-items-end gap-3";

    const state = choice("Status", [
      ["new", "New"], ["in_review", "In review"],
      ["resolved", "Resolved"], ["dismissed", "Dismissed"]
    ], feedback.status);
    const priority = choice("Priority", [
      ["low", "Low"], ["normal", "Normal"], ["high", "High"]
    ], feedback.priority);

    const save = document.createElement("button");
    save.type = "submit";
    save.className = "btn btn-primary mb-2";
    save.textContent = "Save changes";
    const result = document.createElement("p");
    result.className = "w-100 mb-0";
    result.setAttribute("role", "status");
    form.append(state.label, priority.label, save, result);
    detail.append(form);

    form.addEventListener("submit", async event => {
      event.preventDefault();
      if (save.disabled) return;
      const changes = { status: state.select.value, priority: priority.select.value };
      save.disabled = state.select.disabled = priority.select.disabled = true;
      result.textContent = "Saving…";
      try {
        await api("PATCH", "/api/admin/feedback/" +
          encodeURIComponent(feedback.feedbackId), changes);
        const item = loaded.find(row => row.feedbackId === feedback.feedbackId);
        if (item) Object.assign(item, changes);
        if (queueStatus.value !== "all" && changes.status !== feedback.status) {
          await reloadQueue();
        } else {
          feedback.status = changes.status;
          feedback.priority = changes.priority;
          renderRows();
          result.textContent = "Feedback updated.";
        }
      } catch (error) {
        result.textContent = error.message || "Could not save changes.";
      } finally {
        save.disabled = state.select.disabled = priority.select.disabled = false;
      }
    });
  }
function showPrivacyEditor(feedback) {
  detail.querySelector(".privacy-editor")?.remove();

  if (!feedback.privacyCheckNeeded) return;

  const section = document.createElement("section");
  section.className = "privacy-editor mt-4 p-3 border rounded bg-light";

  const heading = document.createElement("h3");
  heading.className = "h5";
  heading.textContent = "GDPR Privacy Review";

  const description = document.createElement("p");
  description.textContent =
    "Review the feedback and comments for personal information. " +
    "Remove any personal details before marking the review as complete.";

  const form = document.createElement("form");

  const subjectLabel = document.createElement("label");
  subjectLabel.className = "form-label";
  subjectLabel.textContent = "Subject";

  const subjectInput = document.createElement("input");
  subjectInput.className = "form-control mb-3";
  subjectInput.value = feedback.subject || "";
  subjectInput.required = true;
  subjectInput.maxLength = 200;

  const messageLabel = document.createElement("label");
  messageLabel.className = "form-label";
  messageLabel.textContent = "Message";

  const messageInput = document.createElement("textarea");
  messageInput.className = "form-control mb-3";
  messageInput.rows = 5;
  messageInput.maxLength = 5000;
  messageInput.required = true;
  messageInput.value = feedback.message || "";

  const saveButton = document.createElement("button");
  saveButton.type = "submit";
  saveButton.className = "btn btn-success";
  saveButton.textContent = "Save and Mark as Privacy Reviewed";

  const result = document.createElement("p");
  result.className = "mt-2";
  result.setAttribute("role", "status");

  form.append(
    subjectLabel,
    subjectInput,
    messageLabel,
    messageInput,
    saveButton,
    result,
  );

  section.append(heading, description, form);
  detail.append(section);

  form.addEventListener("submit", async (event) => {
    event.preventDefault();

    if (saveButton.disabled) return;

    const confirmed = confirm(
      "Have you reviewed the feedback and its comments " +
        "and removed any remaining personal information?",
    );

    if (!confirmed) return;

    saveButton.disabled = true;
    result.textContent = "Saving privacy review...";

    try {
      await api(
        "PATCH",
        "/api/admin/feedback/" + encodeURIComponent(feedback.feedbackId),
        {
          subject: subjectInput.value.trim(),
          message: messageInput.value.trim(),
          privacyChecked: true,
        },
      );

      // Reloading the queue closes this panel (and the message with it), so say so in the list's status line too
      await reloadQueue();
      status.textContent = "Privacy review completed successfully. " + status.textContent;
    } catch (error) {
      result.textContent =
        error.message || "Could not complete privacy review.";
    } finally {
      saveButton.disabled = false;
    }
  });
}

  async function openFeedback(id) {
    const request = ++selection;
    detail.hidden = true;
    status.textContent = "Loading feedback details…";
    try {
      const feedback = await api("GET", "/api/admin/feedback/" + encodeURIComponent(id));
      if (request !== selection) return;
      subject.textContent = feedback.subject || "Feedback #" + id;
      message.textContent = feedback.message;
      showFeedbackEditor(feedback);
      showAssignment(feedback);
      showComments(feedback);
      showPrivacyEditor(feedback);
      detail.hidden = false;
      status.textContent = "";
      subject.focus();
    } catch (error) {
      if (request === selection) {
        status.textContent = error.message || "Could not load feedback details.";
      }
    }
  }

  function renderRows() {
    const term = search.value.trim().toLowerCase();
    rows.replaceChildren();
    for (const item of loaded) {
      const sender = senderName(item.sender);
      const title = item.subject || "Feedback #" + item.feedbackId;
      if (![title, sender].some(value => value.toLowerCase().includes(term))) continue;

      const row = rows.insertRow();
      for (const value of [title, sender, item.status]) {
        row.insertCell().textContent = value;
      }
      const button = document.createElement("button");
      button.type = "button";
      button.className = "btn btn-info btn-sm";
      button.textContent = "View feedback";
      button.setAttribute("aria-label", "View feedback: " + title);
      button.addEventListener("click", () => openFeedback(item.feedbackId));
      row.insertCell().append(button);
    }
    if (!loaded.length) status.textContent = "No feedback matches these filters.";
    else if (!rows.rows.length) status.textContent = "No matches in loaded feedback.";
    else status.textContent = "Showing " + rows.rows.length + " of " + total + " submissions.";
  }

  function reloadQueue() {
    queueVersion++;
    selection++;
    loaded.length = 0;
    total = 0;
    rows.replaceChildren();
    detail.hidden = true;
    more.hidden = true;
    more.textContent = "Load more";
    return loadMore();
  }

  async function loadMore() {
    const version = queueVersion;
    const params = new URLSearchParams({
      status: queueStatus.value,
      limit: "25",
      offset: String(loaded.length)
    });
    if (queueAssignee.value) params.set("assignee", queueAssignee.value);
    
    if (privacyReviewFilter.checked) {
      params.set("privacyCheck", "needed");
    }
    more.disabled = true;
    status.textContent = "Loading feedback…";
    try {
      const page = await api("GET", "/api/admin/feedback?" + params);
      if (version !== queueVersion) return;
      loaded.push(...page.items);
      total = page.total;
      more.hidden = !page.items.length || loaded.length >= total;
      renderRows();
    } catch (error) {
      if (version !== queueVersion) return;
      status.textContent = error.message || "Could not load feedback.";
      more.textContent = "Retry loading feedback";
      more.hidden = false;
    } finally {
      if (version === queueVersion) more.disabled = false;
    }
  }

  more.addEventListener("click", () => {
    more.textContent = "Load more";
    loadMore();
  });
  search.addEventListener("input", renderRows);
  panel.addEventListener("admin-access-granted", event => {
    adminId = event.detail.userId;
    queueStatus.addEventListener("change", reloadQueue);
    queueAssignee.addEventListener("change", reloadQueue);
    privacyReviewFilter.addEventListener("change", reloadQueue);
    loadMore();
  }, { once: true });
})();
