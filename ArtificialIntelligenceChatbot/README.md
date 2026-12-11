# Artificial Intelligence Chatbot

A **Java-based**, animated web chatbot for interactive communication and frequently asked questions. It uses original **rule-based NLP**; no external AI key, machine-learning training run, or paid API is required.

## Requirements

- Java JDK **17 or newer**
- No external Java packages

## Run

### Windows

Double-click `start.bat`, or run:

```powershell
cd ArtificialIntelligenceChatbot
.\start.ps1
```

### npm-style command equivalent / macOS / Linux

```sh
cd ArtificialIntelligenceChatbot
./start.sh
```

On Windows, `start.bat` is the simplest launcher.

Open `http://localhost:8001`.

## Choose a port

```powershell
$env:PORT = "8003"
.\start.ps1
```

Open `http://localhost:8003`.

## What it does

### NLP matching

- Case and whitespace normalization
- Punctuation removal
- Common contraction expansion
- Stop-word removal
- Synonym mapping
- FAQ keyword matching
- Question phrase matching
- Query/question token overlap
- One-edit typo tolerance for longer words
- Confidence scoring and matched-question reporting
- Greeting, thanks, goodbye, empty-input, and unknown-question handling

### FAQs

Built-in questions cover:

- Project overview
- Four Java tasks
- Student Grade Tracker
- Stock Trading Platform
- Artificial Intelligence Chatbot
- Hotel Reservation System
- Room categories
- Task count and certificate criteria
- Internship perks
- GitHub/LinkedIn/submission instructions
- Java topics
- Contact information
- Choosing an easier project

Add extra entries to `faq.txt`. One FAQ per line:

```text
Question | Answer | keyword,keyword,keyword
```

Blank lines and lines beginning with `#` are ignored. If no valid extra entries are found, built-in FAQs are used.

### Web interface

- Real-time chat
- Animated orbit hero, message arrivals, typing state, buttons, and hover motion
- Suggested questions
- Searchable browse list of all FAQs
- Confidence / matched-question details
- Clear chat
- Responsive layout
- Keyboard focus
- Reduced-motion support
- HTML escaping safety: all user and bot content is inserted as text, not HTML

## HTTP API

- `POST /api/chat` with `{"message":"What are the project tasks?"}`
  Returns `reply`, `matchedQuestion`, `confidence`, `matched`, and `mode`.
- `GET /api/faqs`
- `GET /api/health`

## Java console mode

After compiling:

```powershell
java -cp build Chatbot
```

Type `quit` to exit.

## Requirement mapping

- **Java-based chatbot:** `src/Chatbot.java`
- **Interactive communication:** `public/app.js`
- **NLP techniques:** normalization, tokens, stop words, synonyms, scoring, fuzzy matching
- **Rule-based answers:** FAQ matching; no external ML service
- **Frequently asked questions:** built-in FAQs plus `faq.txt`
- **GUI or web interface:** animated `public/index.html`, `public/styles.css`, `public/app.js`
- **Real-time interaction:** form submit → `/api/chat` → rendered response

## Limits

This is rule-based matching, not a trained generative model. Add or improve FAQs, keywords, synonyms, or matching logic later. No data is uploaded.
