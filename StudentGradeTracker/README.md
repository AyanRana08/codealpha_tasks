# Student Grade Tracker

A standalone **HTML / CSS / JavaScript** GUI for the CodeAlpha Student Grade Tracker task, with animated styling, deeper statistics, editing, organization, undo, and report exports.

## Features

### Grade management

- Add students and numeric grades.
- Add, remove, or correct individual grades.
- Edit a student’s name and complete grade list.
- Remove individual students or remove all students.
- Undo up to 50 recent changes.
- Input validation.
- Browser `localStorage` persistence.

### Analysis

- Per-student **average, highest, lowest, median, range, and score count**.
- Class-wide **average, highest, lowest, median, range**.
- **Top performer** based on per-student average.
- Per-student grade trend sparkline.
- Animated score chips, summary updates, and sparklines.
- Full summary report for every student.

### Organization and output

- Search students by name.
- Sort by name, average, highest, lowest, score count, or range.
- Export a per-student **CSV summary**.
- Export a **JSON backup**.
- Print-friendly report.
- Responsive layout, keyboard focus, reduced-motion support.
- Original visual treatment based on the installed `frontend-design` skill.

## Run

No packages or external services are required. A local server is recommended.

### Option 1: Windows

Double-click `start.bat`, or run:

```powershell
cd StudentGradeTracker
.\start.ps1
```

### Option 2: `npm start`

Requires **Node.js 18 or newer**. No `npm install` is needed because `server.js` uses only Node’s built-in modules.

```powershell
cd StudentGradeTracker
npm start
```

### Option 3: macOS / Linux

```sh
cd StudentGradeTracker
chmod +x start.sh
./start.sh
```

### Option 4: Python fallback

```powershell
cd StudentGradeTracker
python -m http.server 8000
```

Open `http://localhost:8000`.

## Choose a port

Set `PORT`. Example:

```powershell
$env:PORT = "8001"
npm start
```

Then open `http://localhost:8001`.

## Requirement mapping

| CodeAlpha requirement | Implementation |
| --- | --- |
| Input and manage student grades | Add, edit, add, remove, and clear grades |
| Calculate average | Per-student and class-wide average |
| Calculate highest score | Per-student and class-wide highest |
| Calculate lowest score | Per-student and class-wide lowest |
| Array or list storage | JavaScript `students` array; `grades` array per student |
| Summary report | Searchable, sortable per-student summary cards; CSV/JSON export; print |
| Console or GUI | Animated browser GUI |

## Project note

The source PDF describes a **Java** program and accepts console or GUI interfaces. This project follows your requested **basic HTML / CSS / JavaScript** frontend instead. Add a Java CLI or backend later if CodeAlpha requires Java specifically.

## Data

Student names and grades are stored only in this browser’s local storage. Nothing is uploaded. Exported CSV, JSON, or printed reports are created only when you request them.
