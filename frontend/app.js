const statusBadge = document.getElementById("statusBadge");
const statusText = document.getElementById("statusText");
const studentsBody = document.getElementById("studentsBody");
const recordCount = document.getElementById("recordCount");
const studentForm = document.getElementById("studentForm");
const formMessage = document.getElementById("formMessage");
const refreshBtn = document.getElementById("refreshBtn");

async function checkHealth() {
  try {
    const res = await fetch("/api/health");
    const data = await res.json();
    if (res.ok && data.status === "connected") {
      statusBadge.className = "status-badge connected";
      statusText.textContent = "Connected: Oracle 10g XE";
    } else {
      statusBadge.className = "status-badge error";
      statusText.textContent = "DB Error: " + (data.error || "Check credentials");
    }
  } catch {
    statusBadge.className = "status-badge error";
    statusText.textContent = "Backend unreachable";
  }
}

async function loadStudents() {
  try {
    const res = await fetch("/api/students");
    const data = await res.json();
    if (!res.ok) {
      throw new Error(data.error || "Failed to load records");
    }

    recordCount.textContent = `${data.length} record${data.length === 1 ? "" : "s"} found`;

    if (data.length === 0) {
      studentsBody.innerHTML = `<tr><td colspan="6" class="empty">No students yet. Add your first record on the left!</td></tr>`;
      return;
    }

    studentsBody.innerHTML = data
      .map(
        (s) => `
        <tr>
          <td><code>#${s.id}</code></td>
          <td><strong>${escapeHtml(s.name)}</strong></td>
          <td>${escapeHtml(s.course)}</td>
          <td>${escapeHtml(s.email)}</td>
          <td>${escapeHtml(s.createdAt)}</td>
          <td><button class="btn-delete" onclick="deleteStudent(${s.id})">Delete</button></td>
        </tr>`
      )
      .join("");
  } catch (err) {
    recordCount.textContent = "Unable to query Oracle 10g XE";
    studentsBody.innerHTML = `<tr><td colspan="6" class="empty">${escapeHtml(err.message)}</td></tr>`;
  }
}

studentForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  formMessage.textContent = "Saving...";
  formMessage.className = "form-msg";

  const payload = {
    name: document.getElementById("name").value.trim(),
    course: document.getElementById("course").value.trim(),
    email: document.getElementById("email").value.trim(),
  };

  try {
    const res = await fetch("/api/students", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    const data = await res.json();
    if (!res.ok) throw new Error(data.error || "Insert failed");

    studentForm.reset();
    formMessage.textContent = "Saved to Oracle 10g XE!";
    formMessage.className = "form-msg ok";
    await loadStudents();
  } catch (err) {
    formMessage.textContent = "Error: " + err.message;
    formMessage.className = "form-msg err";
  }
});

async function deleteStudent(id) {
  try {
    const res = await fetch(`/api/students/${id}`, { method: "DELETE" });
    if (!res.ok) {
      const data = await res.json();
      alert(data.error || "Delete failed");
      return;
    }
    await loadStudents();
  } catch (err) {
    alert("Error deleting record: " + err.message);
  }
}

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

refreshBtn.addEventListener("click", () => {
  checkHealth();
  loadStudents();
});

checkHealth();
loadStudents();
