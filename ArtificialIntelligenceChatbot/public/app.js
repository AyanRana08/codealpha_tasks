"use strict";

const messages = document.querySelector("#messages");
const chatForm = document.querySelector("#chat-form");
const userInput = document.querySelector("#user-input");
const sendButton = document.querySelector("#send-button");
const clearButton = document.querySelector("#clear-chat");
const chatError = document.querySelector("#chat-error");
const suggestions = document.querySelector("#suggestions");
const faqList = document.querySelector("#faq-list");

const initialMessage = messages.innerHTML;

function scrollToLatest() {
  messages.scrollTop = messages.scrollHeight;
}

function addMessage(content, sender = "bot", meta = "") {
  const article = document.createElement("article");
  article.className = `message message-${sender}`;

  if (sender === "bot") {
    const avatar = document.createElement("div");
    avatar.className = "message-avatar";
    avatar.setAttribute("aria-hidden", "true");
    avatar.textContent = "C";
    article.append(avatar);
  }

  const body = document.createElement("div");
  body.className = "message-content";

  const paragraph = document.createElement("p");
  paragraph.textContent = content;
  body.append(paragraph);

  const small = document.createElement("small");
  small.textContent = meta || (sender === "user" ? "You" : "CodeAlpha guide");
  body.append(small);

  article.append(body);
  messages.append(article);
  scrollToLatest();
  return article;
}

function addTypingIndicator() {
  const article = document.createElement("article");
  article.className = "message message-bot typing";
  article.id = "typing-indicator";

  const avatar = document.createElement("div");
  avatar.className = "message-avatar";
  avatar.setAttribute("aria-hidden", "true");
  avatar.textContent = "C";

  const body = document.createElement("div");
  body.className = "message-content";
  const paragraph = document.createElement("p");
  paragraph.textContent = "Thinking...";
  body.append(paragraph);
  article.append(avatar, body);
  messages.append(article);
  scrollToLatest();
}

function removeTypingIndicator() {
  document.querySelector("#typing-indicator")?.remove();
}

async function sendMessage(question) {
  const message = question.trim();
  if (!message || sendButton.disabled) return;

  chatError.textContent = "";
  addMessage(message, "user");
  userInput.value = "";
  sendButton.disabled = true;
  userInput.disabled = true;
  addTypingIndicator();

  try {
    const response = await fetch("/api/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ message }),
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || `Request failed (${response.status})`);

    removeTypingIndicator();
    let meta = "CodeAlpha guide";
    if (data.matchedQuestion) {
      const confidence = Number.isFinite(data.confidence) ? ` · ${Math.round(data.confidence * 100)}% match` : "";
      meta = `Matched: ${data.matchedQuestion}${confidence}`;
    } else {
      meta = "No confident FAQ match";
    }
    addMessage(data.reply || "I don’t have an answer for that.", "bot", meta);
  } catch (error) {
    removeTypingIndicator();
    const reason = error instanceof Error ? error.message : "Unknown error";
    chatError.textContent = reason;
    addMessage("I couldn’t reach the chatbot service. Check that the Java server is still running and try again.", "bot", "Connection error");
  } finally {
    sendButton.disabled = false;
    userInput.disabled = false;
    userInput.focus();
    scrollToLatest();
  }
}

chatForm.addEventListener("submit", (event) => {
  event.preventDefault();
  sendMessage(userInput.value);
});

suggestions.addEventListener("click", (event) => {
  const target = event.target;
  if (!(target instanceof Element)) return;
  const button = target.closest("button[data-question]");
  if (!button) return;
  sendMessage(button.dataset.question || button.textContent || "");
});

clearButton.addEventListener("click", () => {
  messages.innerHTML = initialMessage;
  chatError.textContent = "";
  userInput.value = "";
  userInput.focus();
});

async function loadFaqs() {
  try {
    const response = await fetch("/api/faqs");
    if (!response.ok) throw new Error("FAQ list unavailable");
    const faqs = await response.json();
    faqList.replaceChildren();

    for (const faq of faqs) {
      const button = document.createElement("button");
      button.type = "button";
      button.textContent = faq.question;
      button.dataset.question = faq.question;
      faqList.append(button);
    }
  } catch {
    faqList.innerHTML = "";
  }
}

faqList.addEventListener("click", (event) => {
  const target = event.target;
  if (!(target instanceof Element)) return;
  const button = target.closest("button[data-question]");
  if (!button) return;
  sendMessage(button.dataset.question || button.textContent || "");
});

loadFaqs();
