import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class Chatbot {
    public record Faq(String question, String answer, Set<String> keywords) {
        public Faq {
            question = question.trim();
            answer = answer.trim();
            keywords = keywords == null ? Set.of() : Set.copyOf(keywords);
        }
    }

    public record Result(String reply, String matchedQuestion, double confidence, boolean matched) {}

    private static final Set<String> STOP_WORDS = Set.of(
        "a", "an", "and", "are", "as", "at", "be", "been", "but", "by", "can", "could",
        "did", "do", "does", "for", "from", "had", "has", "have", "how", "i", "in", "is",
        "it", "me", "my", "of", "on", "or", "please", "should", "that", "the", "this", "to",
        "was", "we", "were", "what", "when", "where", "which", "who", "will", "with", "would", "you", "your"
    );

    private static final Map<String, String> SYNONYMS = Map.ofEntries(
        Map.entry("hi", "hello"),
        Map.entry("hey", "hello"),
        Map.entry("greetings", "hello"),
        Map.entry("tasks", "task"),
        Map.entry("projects", "task"),
        Map.entry("project", "task"),
        Map.entry("assignment", "task"),
        Map.entry("assignments", "task"),
        Map.entry("internship", "intern"),
        Map.entry("interns", "intern"),
        Map.entry("certificates", "certificate"),
        Map.entry("certifications", "certificate"),
        Map.entry("submissions", "submission"),
        Map.entry("repositories", "repository"),
        Map.entry("repo", "repository"),
        Map.entry("github", "repository"),
        Map.entry("java", "java"),
        Map.entry("chatbot", "chatbot"),
        Map.entry("bot", "chatbot"),
        Map.entry("reservation", "booking"),
        Map.entry("reservations", "booking"),
        Map.entry("bookings", "booking"),
        Map.entry("rooms", "room"),
        Map.entry("hotels", "hotel"),
        Map.entry("grades", "grade"),
        Map.entry("scores", "grade"),
        Map.entry("stocks", "stock"),
        Map.entry("trading", "stock")
    );

    private static final List<Faq> DEFAULT_FAQS = List.of(
        new Faq(
            "What is CodeAlpha?",
            "CodeAlpha is a software development company. Its internship programs include real projects, mentorship, certificates, and career support.",
            Set.of("codealpha", "company", "software", "internship")
        ),
        new Faq(
            "What is the Student Grade Tracker task?",
            "Build a Java or GUI program that stores student grades, calculates average, highest, and lowest scores, and prints a summary report. You can use arrays or lists.",
            Set.of("student", "grade", "tracker", "average", "highest", "lowest")
        ),
        new Faq(
            "What is the Stock Trading Platform task?",
            "Simulate stock market data, buy and sell operations, users, transactions, and portfolio value. Track performance over time. File I/O or a database is optional.",
            Set.of("stock", "trading", "portfolio", "buy", "sell", "market")
        ),
        new Faq(
            "What is the Artificial Intelligence Chatbot task?",
            "Create an interactive Java chatbot. Use NLP techniques, machine learning, or rule-based answers. Answer frequently asked questions and add a GUI or web interface.",
            Set.of("ai", "artificial", "intelligence", "chatbot", "nlp", "faq")
        ),
        new Faq(
            "What is the Hotel Reservation System task?",
            "Build hotel room search, booking, cancellation, room categories, payment simulation, booking details, availability, and persistence. Use OOP plus a database or file I/O.",
            Set.of("hotel", "reservation", "booking", "room", "standard", "deluxe", "suite", "cancel")
        ),
        new Faq(
            "What room categories are required for the hotel task?",
            "The hotel reservation system should support room categorization such as Standard, Deluxe, and Suite.",
            Set.of("hotel", "room", "category", "standard", "deluxe", "suite")
        ),
        new Faq(
            "How many CodeAlpha tasks must I complete?",
            "Complete any two or three of the four listed tasks. Submitting only one task is incomplete; three is a good target.",
            Set.of("how many", "minimum", "task", "complete", "certificate", "criteria")
        ),
        new Faq(
            "What are the CodeAlpha internship perks?",
            "Perks include an internship offer letter, QR-verified completion certificate, unique ID certificate, recommendation letter based on performance, placement support, and resume-building support.",
            Set.of("perks", "offer", "letter", "certificate", "recommendation", "placement", "resume")
        ),
        new Faq(
            "What are the CodeAlpha submission instructions?",
            "Upload source code to GitHub in a repository named CodeAlpha_ProjectName. Share a LinkedIn video explanation with the repo link, tag @CodeAlpha, and submit through the provided form.",
            Set.of("submission", "submit", "github", "linkedin", "video", "repository", "form")
        ),
        new Faq(
            "What Java programming language features should I use?",
            "Use object-oriented programming, classes, collections, arrays or ArrayLists, exception handling, and file I/O where useful. Console and GUI applications are both accepted unless a task says otherwise.",
            Set.of("java", "oop", "arraylist", "collections", "file", "io", "gui", "console")
        ),
        new Faq(
            "Which project is easiest?",
            "Start with Student Grade Tracker: it only needs a student list, numeric grades, average, highest, lowest, and a report. A rule-based chatbot and simple file-based hotel reservation system are good next choices. Stock Trading Platform has the broadest scope.",
            Set.of("which", "project", "easiest", "simple", "student", "chatbot", "hotel", "stock")
        ),
        new Faq(
            "How do I contact CodeAlpha?",
            "Check the internship instructions for the current submission form. The PDF lists services@codealpha.tech, services.codealpha@gmail.com, WhatsApp +91 9336576683, and www.codealpha.tech.",
            Set.of("contact", "email", "whatsapp", "website", "support", "help")
        )
    );

    private final List<Faq> faqs;

    public Chatbot(List<Faq> faqs) {
        this.faqs = faqs == null || faqs.isEmpty() ? DEFAULT_FAQS : List.copyOf(faqs);
    }

    public List<Faq> faqs() {
        return faqs;
    }

    public Result respond(String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return new Result("Type a question. You can ask about the CodeAlpha tasks, submission, certificates, or any of the projects.", "", 0.0, false);
        }

        String normalized = normalize(userMessage);
        if (normalized.isBlank()) {
            return new Result("I couldn’t find words to match. Try a shorter question or choose one of the suggestions.", "", 0.0, false);
        }

        if (matchesAny(normalized, "hello", "hi", "hey", "good morning", "good afternoon", "good evening")) {
            return new Result("Hello. Ask me about the four Java tasks, CodeAlpha submission, certificates, or which project to choose.", "", 1.0, true);
        }
        if (matchesAny(normalized, "thank", "thanks", "thank you")) {
            return new Result("You’re welcome. What would you like to check next?", "", 1.0, true);
        }
        if (matchesAny(normalized, "bye", "goodbye", "see you")) {
            return new Result("Goodbye. Come back when you want help with your Java project.", "", 1.0, true);
        }

        ScoredFaq best = null;
        for (Faq faq : faqs) {
            double score = score(normalized, faq);
            if (best == null || score > best.score()) best = new ScoredFaq(faq, score);
        }

        if (best != null && best.score() >= 0.34) {
            return new Result(best.faq().answer(), best.faq().question(), round(best.score()), true);
        }

        String suggestions = faqs.stream()
            .limit(5)
            .map(Faq::question)
            .collect(Collectors.joining("; "));
        return new Result(
            "I don’t have a confident answer for that. Try rephrasing, or ask one of these: " + suggestions,
            "",
            best == null ? 0.0 : round(best.score()),
            false
        );
    }

    private record ScoredFaq(Faq faq, double score) {}

    private static double score(String normalizedQuery, Faq faq) {
        String normalizedQuestion = normalize(faq.question());
        if (normalizedQuery.equals(normalizedQuestion)) return 1.0;
        if (normalizedQuestion.length() > 3 && normalizedQuery.contains(normalizedQuestion)) return 0.97;
        if (normalizedQuery.length() > 3 && normalizedQuestion.contains(normalizedQuery)) return 0.93;

        Set<String> queryTokens = tokenize(normalizedQuery);
        Set<String> questionTokens = tokenize(normalizedQuestion);
        Set<String> keywordTokens = new LinkedHashSet<>();
        for (String keyword : faq.keywords()) keywordTokens.addAll(tokenize(normalize(keyword)));

        if (queryTokens.isEmpty()) return 0.0;

        Set<String> questionIntersection = new HashSet<>(queryTokens);
        questionIntersection.retainAll(questionTokens);
        Set<String> keywordIntersection = new HashSet<>(queryTokens);
        keywordIntersection.retainAll(keywordTokens);
        Set<String> union = new HashSet<>(queryTokens);
        union.addAll(questionTokens);

        double jaccard = union.isEmpty() ? 0.0 : (double) questionIntersection.size() / union.size();
        double queryCoverage = (double) questionIntersection.size() / queryTokens.size();
        double questionCoverage = questionTokens.isEmpty() ? 0.0 : (double) questionIntersection.size() / questionTokens.size();
        double keywordScore = keywordTokens.isEmpty() ? 0.0 : (double) keywordIntersection.size() / queryTokens.size();
        double keywordCoverage = keywordTokens.isEmpty() ? 0.0 : (double) keywordIntersection.size() / keywordTokens.size();
        double fuzzyScore = fuzzyTokenScore(queryTokens, questionTokens);

        return Math.max(
            jaccard,
            Math.max(queryCoverage * 0.92, Math.max(questionCoverage * 0.78, Math.max(keywordScore * 0.9, Math.max(keywordCoverage * 0.65, fuzzyScore))))
        );
    }

    private static double fuzzyTokenScore(Set<String> queryTokens, Set<String> questionTokens) {
        if (queryTokens.isEmpty() || questionTokens.isEmpty()) return 0.0;
        int matches = 0;
        for (String queryToken : queryTokens) {
            if (queryToken.length() < 4) continue;
            for (String questionToken : questionTokens) {
                if (questionToken.length() >= 4 && levenshteinAtMostOne(queryToken, questionToken)) {
                    matches++;
                    break;
                }
            }
        }
        return (double) matches / queryTokens.size() * 0.72;
    }

    private static boolean levenshteinAtMostOne(String a, String b) {
        if (a.equals(b)) return true;
        int lengthDifference = Math.abs(a.length() - b.length());
        if (lengthDifference > 1) return false;

        int i = 0;
        int j = 0;
        int edits = 0;
        while (i < a.length() && j < b.length()) {
            if (a.charAt(i) == b.charAt(j)) {
                i++;
                j++;
                continue;
            }
            edits++;
            if (edits > 1) return false;
            if (a.length() > b.length()) i++;
            else if (b.length() > a.length()) j++;
            else {
                i++;
                j++;
            }
        }
        if (i < a.length() || j < b.length()) edits++;
        return edits <= 1;
    }

    private static Set<String> tokenize(String normalized) {
        if (normalized.isBlank()) return Set.of();
        return Arrays.stream(normalized.split(" "))
            .filter(token -> !token.isBlank())
            .filter(token -> !STOP_WORDS.contains(token))
            .map(token -> SYNONYMS.getOrDefault(token, token))
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String normalize(String value) {
        String text = value.toLowerCase(Locale.ROOT).trim();
        text = text.replace('’', '\'').replace('‘', '\'').replace('`', '\'');
        text = expandContractions(text);
        text = text.replaceAll("[^a-z0-9 ]", " ");
        text = text.replaceAll("\\s+", " ").trim();
        return text;
    }

    private static String expandContractions(String text) {
        return text
            .replace("what's", "what is")
            .replace("whatre", "what are")
            .replace("what're", "what are")
            .replace("who's", "who is")
            .replace("where's", "where is")
            .replace("when's", "when is")
            .replace("how's", "how is")
            .replace("i'm", "i am")
            .replace("i've", "i have")
            .replace("i'll", "i will")
            .replace("i'd", "i would")
            .replace("you're", "you are")
            .replace("you've", "you have")
            .replace("you'll", "you will")
            .replace("we're", "we are")
            .replace("we've", "we have")
            .replace("can't", "can not")
            .replace("cannot", "can not")
            .replace("won't", "will not")
            .replace("don't", "do not")
            .replace("doesn't", "does not")
            .replace("didn't", "did not")
            .replace("isn't", "is not")
            .replace("aren't", "are not");
    }

    private static boolean matchesAny(String normalized, String... phrases) {
        for (String phrase : phrases) {
            String p = normalize(phrase);
            if (normalized.equals(p) || normalized.startsWith(p + " ") || normalized.contains(" " + p + " ")) return true;
        }
        return false;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public static Chatbot load(Path faqFile) {
        if (faqFile == null || !Files.isRegularFile(faqFile)) return new Chatbot(DEFAULT_FAQS);
        try {
            List<String> lines = Files.readAllLines(faqFile, StandardCharsets.UTF_8);
            List<Faq> loaded = new ArrayList<>();
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                String[] parts = trimmed.split("\\|", 3);
                if (parts.length < 2) continue;
                Set<String> keywords = parts.length == 3
                    ? Arrays.stream(parts[2].split(",")).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toSet())
                    : Set.of();
                loaded.add(new Faq(parts[0].trim(), parts[1].trim(), keywords));
            }
            return new Chatbot(loaded);
        } catch (IOException e) {
            return new Chatbot(DEFAULT_FAQS);
        }
    }

    public static void main(String[] args) {
        Chatbot chatbot = load(Path.of("faq.txt"));
        System.out.println("Rule-based CodeAlpha chatbot. Type 'quit' to exit.");
        try (java.util.Scanner scanner = new java.util.Scanner(System.in)) {
            while (true) {
                System.out.print("You: ");
                if (!scanner.hasNextLine()) break;
                String input = scanner.nextLine();
                if (input.trim().equalsIgnoreCase("quit")) break;
                System.out.println("Bot: " + chatbot.respond(input).reply());
            }
        }
    }
}
