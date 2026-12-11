"use strict";

const STORAGE_KEY = "student-grade-tracker-v1";
const MAX_UNDO_STEPS = 50;

const studentForm = document.querySelector("#student-form");
const studentNameInput = document.querySelector("#student-name");
const studentGradesInput = document.querySelector("#student-grades");
const studentList = document.querySelector("#student-list");
const emptyState = document.querySelector("#empty-state");
const noResults = document.querySelector("#no-results");
const formMessage = document.querySelector("#form-message");
const averageValue = document.querySelector("#average-value");
const highestValue = document.querySelector("#highest-value");
const lowestValue = document.querySelector("#lowest-value");
const medianValue = document.querySelector("#median-value");
const rangeValue = document.querySelector("#range-value");
const topStudent = document.querySelector("#top-student");
const scoreCount = document.querySelector("#score-count");
const visibleCount = document.querySelector("#visible-count");
const searchInput = document.querySelector("#student-search");
const sortSelect = document.querySelector("#student-sort");
const exportCsvButton = document.querySelector("#export-csv");
const exportJsonButton = document.querySelector("#export-json");
const printReportButton = document.querySelector("#print-report");
const undoButton = document.querySelector("#undo-button");
const clearAllButton = document.querySelector("#clear-all");

const scoreFormatter = new Intl.NumberFormat(undefined, {
  maximumFractionDigits: 2,
});

let students = loadStudents();
let lastAddedId = null;
let editingStudentId = null;
let undoStack = [];

function makeId() {
  if (window.crypto && typeof window.crypto.randomUUID === "function") {
    return window.crypto.randomUUID();
  }
  return `student-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

function clone(value) {
  return JSON.parse(JSON.stringify(value));
}

function sanitizeStudents(value) {
  if (!Array.isArray(value)) return [];

  return value.reduce((cleanStudents, item) => {
    if (!item || typeof item.name !== "string" || !Array.isArray(item.grades)) {
      return cleanStudents;
    }

    const name = item.name.trim().slice(0, 80);
    const grades = item.grades.reduce((cleanGrades, grade) => {
      if (grade === "" || grade === null || grade === undefined) return cleanGrades;
      const numericGrade = Number(grade);
      if (Number.isFinite(numericGrade)) cleanGrades.push(numericGrade);
      return cleanGrades;
    }, []);

    if (!name) return cleanStudents;

    cleanStudents.push({
      id: typeof item.id === "string" && item.id ? item.id : makeId(),
      name,
      grades,
    });
    return cleanStudents;
  }, []);
}

function loadStudents() {
  try {
    const saved = window.localStorage.getItem(STORAGE_KEY);
    return sanitizeStudents(saved ? JSON.parse(saved) : []);
  } catch {
    return [];
  }
}

function saveStudents() {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(students));
    return true;
  } catch {
    return false;
  }
}

function rememberUndo() {
  undoStack.push(clone(students));
  if (undoStack.length > MAX_UNDO_STEPS) undoStack.shift();
}

function summarize(grades) {
  if (grades.length === 0) {
    return {
      average: null,
      highest: null,
      lowest: null,
      median: null,
      range: null,
      count: 0,
    };
  }

  let sum = 0;
  for (const grade of grades) sum += grade;

  const sorted = [...grades].sort((a, b) => a - b);
  const middle = Math.floor(sorted.length / 2);
  const highest = sorted[sorted.length - 1];
  const lowest = sorted[0];
  const median = sorted.length % 2
    ? sorted[middle]
    : (sorted[middle - 1] + sorted[middle]) / 2;

  return {
    average: sum / grades.length,
    highest,
    lowest,
    median,
    range: highest - lowest,
    count: grades.length,
  };
}

function formatScore(value) {
  return value === null || value === undefined ? "—" : scoreFormatter.format(value);
}

function escapeHtml(value) {
  const replacements = {
    "&": "&amp;",
    "<": "&lt;",
    ">": "&gt;",
    '"': "&quot;",
    "'": "&#039;",
  };
  return String(value).replace(/[&<>"']/g, (character) => replacements[character]);
}

function safeDomId(value) {
  return String(value).replace(/[^a-zA-Z0-9_-]/g, "") || makeId();
}

function plural(count, singular, pluralForm = `${singular}s`) {
  return count === 1 ? singular : pluralForm;
}

function parseGrades(rawValue) {
  const trimmed = rawValue.trim();
  if (!trimmed) return { grades: [] };

  const tokens = trimmed.split(/[\s,;]+/).filter(Boolean);
  const grades = [];

  for (const token of tokens) {
    const grade = Number(token);
    if (!Number.isFinite(grade)) {
      return {
        error: `“${token}” isn’t a number. Separate scores with commas or spaces.`,
      };
    }
    grades.push(grade);
  }

  return { grades };
}

function renderScoreChip(student, grade, index) {
  const displayedGrade = formatScore(grade);
  const escapedDisplayedGrade = escapeHtml(displayedGrade);
  const escapedName = escapeHtml(student.name);
  const escapedId = escapeHtml(student.id);

  return `
    <span class="score-chip">
      <span class="score-number">${displayedGrade}</span>
      <button
        type="button"
        data-action="remove-grade"
        data-student-id="${escapedId}"
        data-grade-index="${index}"
        aria-label="Remove grade ${escapedDisplayedGrade} from ${escapedName}"
      >×</button>
    </span>
  `;
}

function renderSparkline(grades, studentName) {
  if (grades.length < 2) return "";

  const width = 240;
  const height = 52;
  const padding = 5;
  const lowest = Math.min(...grades);
  const highest = Math.max(...grades);
  const span = highest - lowest || 1;

  const points = grades.map((grade, index) => {
    const x = padding + (index / (grades.length - 1)) * (width - padding * 2);
    const y = height - padding - ((grade - lowest) / span) * (height - padding * 2);
    return `${x.toFixed(2)},${y.toFixed(2)}`;
  }).join(" ");

  return `
    <svg
      class="sparkline"
      viewBox="0 0 ${width} ${height}"
      role="img"
      aria-label="Grade trend for ${escapeHtml(studentName)}"
    >
      <polyline points="${points}"></polyline>
    </svg>
  `;
}

function renderStudentEditor(student) {
  const escapedName = escapeHtml(student.name);
  const escapedId = escapeHtml(student.id);
  const domId = safeDomId(student.id);
  const gradesValue = student.grades.join(", ");

  return `
    <article class="student-card student-editor" data-student-id="${escapedId}">
      <form class="edit-student" data-student-id="${escapedId}" novalidate>
        <div class="field">
          <label for="edit-name-${domId}">Student name</label>
          <input id="edit-name-${domId}" name="name" value="${escapedName}" required maxlength="80">
        </div>
        <div class="field">
          <label for="edit-grades-${domId}">Grades</label>
          <input id="edit-grades-${domId}" name="grades" value="${escapeHtml(gradesValue)}" placeholder="92, 88, 95, 90">
        </div>
        <p class="field-help">Separate scores with commas or spaces. Leave Grades empty to keep no scores.</p>
        <div class="editor-actions">
          <button type="submit">Save changes</button>
          <button type="button" data-action="cancel-edit-student" data-student-id="${escapedId}">Cancel</button>
        </div>
      </form>
    </article>
  `;
}

function renderStudent(student) {
  if (editingStudentId === student.id) return renderStudentEditor(student);

  const summary = summarize(student.grades);
  const escapedName = escapeHtml(student.name);
  const escapedId = escapeHtml(student.id);
  const domId = safeDomId(student.id);
  const isNew = student.id === lastAddedId;

  const gradesHtml = student.grades.length
    ? `
      <div class="score-chips" aria-label="Grades for ${escapedName}">
        ${student.grades.map((grade, index) => renderScoreChip(student, grade, index)).join("")}
      </div>
    `
    : `<p class="no-grades">No grades yet. Add a score or edit this student to add grades.</p>`;

  return `
    <article class="student-card${isNew ? " is-new" : ""}" data-student-id="${escapedId}">
      <div class="student-heading">
        <h3>${escapedName}</h3>
        <div class="student-heading-actions">
          <button type="button" data-action="edit-student" data-student-id="${escapedId}">Edit</button>
          <button type="button" data-action="remove-student" data-student-id="${escapedId}" class="danger">
            Remove student
          </button>
        </div>
      </div>

      ${gradesHtml}
      ${renderSparkline(student.grades, student.name)}

      <dl class="student-metrics">
        <div><dt>Average</dt><dd>${formatScore(summary.average)}</dd></div>
        <div><dt>Highest</dt><dd>${formatScore(summary.highest)}</dd></div>
        <div><dt>Lowest</dt><dd>${formatScore(summary.lowest)}</dd></div>
        <div><dt>Median</dt><dd>${formatScore(summary.median)}</dd></div>
        <div><dt>Range</dt><dd>${formatScore(summary.range)}</dd></div>
        <div><dt>Scores</dt><dd>${summary.count}</dd></div>
      </dl>

      <form class="add-grade" data-student-id="${escapedId}" novalidate>
        <div>
          <label class="sr-only" for="grade-${domId}">New grade for ${escapedName}</label>
          <input id="grade-${domId}" name="grade" type="number" step="any" placeholder="New score" required>
        </div>
        <button type="submit">Add grade</button>
      </form>
    </article>
  `;
}

function compareNumbersWithNullLast(a, b, descending = false) {
  if (a === null && b === null) return 0;
  if (a === null) return 1;
  if (b === null) return -1;
  return descending ? b - a : a - b;
}

function visibleStudents() {
  const query = searchInput.value.trim().toLocaleLowerCase();
  let result = students.filter((student) => student.name.toLocaleLowerCase().includes(query));
  const sortMode = sortSelect.value;

  result.sort((a, b) => {
    const aSummary = summarize(a.grades);
    const bSummary = summarize(b.grades);
    const nameComparison = a.name.localeCompare(b.name);

    switch (sortMode) {
      case "name-desc":
        return b.name.localeCompare(a.name);
      case "average-desc":
        return compareNumbersWithNullLast(aSummary.average, bSummary.average, true) || nameComparison;
      case "average-asc":
        return compareNumbersWithNullLast(aSummary.average, bSummary.average) || nameComparison;
      case "highest-desc":
        return compareNumbersWithNullLast(aSummary.highest, bSummary.highest, true) || nameComparison;
      case "lowest-asc":
        return compareNumbersWithNullLast(aSummary.lowest, bSummary.lowest) || nameComparison;
      case "count-desc":
        return bSummary.count - aSummary.count || nameComparison;
      case "range-desc":
        return compareNumbersWithNullLast(aSummary.range, bSummary.range, true) || nameComparison;
      case "name":
      default:
        return nameComparison;
    }
  });

  return result;
}

function findTopPerformer() {
  let top = null;

  for (const student of students) {
    const average = summarize(student.grades).average;
    if (average === null) continue;

    if (
      top === null ||
      average > top.average ||
      (average === top.average && student.name.localeCompare(top.name) < 0)
    ) {
      top = { name: student.name, average };
    }
  }

  return top;
}

function render() {
  const allGrades = students.flatMap((student) => student.grades);
  const classSummary = summarize(allGrades);
  const matchingStudents = visibleStudents();
  const studentCount = students.length;
  const matchingCount = matchingStudents.length;
  const top = findTopPerformer();

  averageValue.textContent = formatScore(classSummary.average);
  highestValue.textContent = formatScore(classSummary.highest);
  lowestValue.textContent = formatScore(classSummary.lowest);
  medianValue.textContent = formatScore(classSummary.median);
  rangeValue.textContent = formatScore(classSummary.range);
  topStudent.textContent = top ? `${top.name} (${formatScore(top.average)})` : "—";

  const studentWord = plural(studentCount, "student");
  const scoreWord = plural(allGrades.length, "score");
  scoreCount.textContent = allGrades.length
    ? `${studentCount} ${studentWord}; ${allGrades.length} ${scoreWord}.`
    : studentCount
      ? `${studentCount} ${studentWord}; no scores yet.`
      : "No scores yet.";

  if (studentCount === 0) {
    visibleCount.textContent = "No students";
  } else if (matchingCount === studentCount) {
    visibleCount.textContent = `${studentCount} ${studentWord}`;
  } else {
    visibleCount.textContent = `${matchingCount} of ${studentCount} ${studentWord}`;
  }

  emptyState.hidden = studentCount > 0;
  noResults.hidden = studentCount === 0 || matchingCount > 0;
  studentList.innerHTML = matchingStudents.map(renderStudent).join("");

  exportCsvButton.disabled = studentCount === 0;
  exportJsonButton.disabled = studentCount === 0;
  printReportButton.disabled = studentCount === 0;
  undoButton.disabled = undoStack.length === 0;
  clearAllButton.disabled = studentCount === 0;

  lastAddedId = null;
}

function setMessage(message, isError = false) {
  formMessage.textContent = message;
  formMessage.dataset.error = String(isError);
}

function saveRenderAndReport(message) {
  const saved = saveStudents();
  render();

  if (saved) {
    setMessage(message);
  } else {
    setMessage(`${message} This browser couldn’t save it; it will last for this page only.`, true);
  }
}

function addGrade(student, rawGrade) {
  const grade = Number(rawGrade);
  if (rawGrade.trim() === "" || !Number.isFinite(grade)) {
    setMessage(`Enter a numeric grade for ${student.name}.`, true);
    return false;
  }

  rememberUndo();
  student.grades.push(grade);
  saveRenderAndReport(`Grade ${formatScore(grade)} added for ${student.name}.`);
  return true;
}

studentForm.addEventListener("submit", (event) => {
  event.preventDefault();

  const name = studentNameInput.value.trim();
  studentNameInput.setAttribute("aria-invalid", String(!name));
  if (!name) {
    setMessage("Enter a student name.", true);
    studentNameInput.focus();
    return;
  }

  const parsed = parseGrades(studentGradesInput.value);
  studentGradesInput.setAttribute("aria-invalid", String(Boolean(parsed.error)));
  if (parsed.error) {
    setMessage(parsed.error, true);
    studentGradesInput.focus();
    return;
  }

  const student = {
    id: makeId(),
    name: name.slice(0, 80),
    grades: parsed.grades,
  };

  rememberUndo();
  students.push(student);
  lastAddedId = student.id;
  studentForm.reset();
  studentNameInput.removeAttribute("aria-invalid");
  studentGradesInput.removeAttribute("aria-invalid");
  saveRenderAndReport(`${student.name} added.`);
});

studentList.addEventListener("submit", (event) => {
  const form = event.target;
  if (!(form instanceof HTMLFormElement)) return;

  event.preventDefault();

  if (form.classList.contains("add-grade")) {
    const student = students.find((item) => item.id === form.dataset.studentId);
    const input = form.querySelector("input");
    if (!student || !input) return;

    const rawGrade = input.value.trim();
    const wasAdded = addGrade(student, rawGrade);
    if (wasAdded) input.value = "";
    else input.setAttribute("aria-invalid", "true");
    return;
  }

  if (form.classList.contains("edit-student")) {
    const student = students.find((item) => item.id === form.dataset.studentId);
    const nameInput = form.querySelector('[name="name"]');
    const gradesInput = form.querySelector('[name="grades"]');
    if (!student || !nameInput || !gradesInput) return;

    const name = nameInput.value.trim();
    nameInput.setAttribute("aria-invalid", String(!name));
    if (!name) {
      setMessage("Enter a student name.", true);
      nameInput.focus();
      return;
    }

    const parsed = parseGrades(gradesInput.value);
    gradesInput.setAttribute("aria-invalid", String(Boolean(parsed.error)));
    if (parsed.error) {
      setMessage(parsed.error, true);
      gradesInput.focus();
      return;
    }

    rememberUndo();
    student.name = name.slice(0, 80);
    student.grades = parsed.grades;
    editingStudentId = null;
    saveRenderAndReport(`${student.name} updated.`);
  }
});

studentList.addEventListener("click", (event) => {
  const target = event.target;
  if (!(target instanceof Element)) return;

  const button = target.closest("button[data-action]");
  if (!button || !studentList.contains(button)) return;

  const studentId = button.dataset.studentId;
  const student = students.find((item) => item.id === studentId);
  const action = button.dataset.action;

  if (action === "cancel-edit-student") {
    editingStudentId = null;
    render();
    setMessage("Editing cancelled.");
    return;
  }

  if (!student) return;

  if (action === "edit-student") {
    editingStudentId = student.id;
    render();
    const nameInput = studentList.querySelector(`[id="edit-name-${safeDomId(student.id)}"]`);
    if (nameInput instanceof HTMLInputElement) nameInput.focus();
    return;
  }

  if (action === "remove-student") {
    rememberUndo();
    students = students.filter((item) => item.id !== studentId);
    if (editingStudentId === studentId) editingStudentId = null;
    saveRenderAndReport(`${student.name} removed.`);
    return;
  }

  if (action === "remove-grade") {
    const gradeIndex = Number(button.dataset.gradeIndex);
    if (!Number.isInteger(gradeIndex) || gradeIndex < 0 || gradeIndex >= student.grades.length) {
      return;
    }

    rememberUndo();
    const [removedGrade] = student.grades.splice(gradeIndex, 1);
    saveRenderAndReport(`Grade ${formatScore(removedGrade)} removed for ${student.name}.`);
  }
});

searchInput.addEventListener("input", render);
sortSelect.addEventListener("change", render);

function csvEscape(value) {
  const text = String(value ?? "");
  return /[",\r\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
}

function csvNumber(value) {
  return value === null ? "" : String(value);
}

function buildSummaryCsv() {
  const header = ["Student", "Score count", "Average", "Highest", "Lowest", "Median", "Range"];
  const rows = students.map((student) => {
    const summary = summarize(student.grades);
    return [
      student.name,
      summary.count,
      csvNumber(summary.average),
      csvNumber(summary.highest),
      csvNumber(summary.lowest),
      csvNumber(summary.median),
      csvNumber(summary.range),
    ];
  });

  return [header, ...rows].map((row) => row.map(csvEscape).join(",")).join("\r\n");
}

function downloadFile(filename, content, type) {
  const blob = new Blob([content], { type });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.append(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

exportCsvButton.addEventListener("click", () => {
  downloadFile("student-grade-summary.csv", `${buildSummaryCsv()}\r\n`, "text/csv;charset=utf-8");
  setMessage("CSV summary exported.");
});

exportJsonButton.addEventListener("click", () => {
  const backup = {
    version: 1,
    exportedAt: new Date().toISOString(),
    students,
  };
  downloadFile("student-grade-tracker-backup.json", JSON.stringify(backup, null, 2), "application/json");
  setMessage("Backup exported.");
});

printReportButton.addEventListener("click", () => {
  window.print();
});

undoButton.addEventListener("click", () => {
  if (undoStack.length === 0) return;

  students = sanitizeStudents(undoStack.pop());
  editingStudentId = null;
  lastAddedId = null;
  saveRenderAndReport("Last change undone.");
});

clearAllButton.addEventListener("click", () => {
  if (students.length === 0) return;

  const confirmed = window.confirm("Remove all students and grades? You can undo this action.");
  if (!confirmed) return;

  rememberUndo();
  students = [];
  editingStudentId = null;
  lastAddedId = null;
  saveRenderAndReport("All students removed.");
});

render();
