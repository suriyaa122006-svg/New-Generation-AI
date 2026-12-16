package com.newgen.ai.service;

import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class PromptIntelligenceService {

    public enum ResponseMode {
        CODING,
        LEARNING,
        PROBLEM_SOLVING,
        RESEARCH,
        ACADEMIC,
        BUSINESS,
        CONVERSATION
    }

    public enum ResponseDepth {
        BRIEF,
        BALANCED,
        DETAILED
    }

    private static final Pattern EXPLICIT_ENGLISH = Pattern.compile(
            "(answer|reply|respond|explain|write|translate)\\s+(only\\s+)?in\\s+english|english\\s+la\\s+sollu",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern EXPLICIT_TAMIL = Pattern.compile(
            "(answer|reply|respond|explain|write|translate)\\s+(only\\s+)?in\\s+tamil|தமிழில்\\s*(விளக்கவும்|பதில்|சொல்லுங்கள்)?|tamil\\s+la\\s+sollu",
            Pattern.CASE_INSENSITIVE
    );

    public ResponseMode detectMode(String prompt) {
        if (prompt == null || prompt.isBlank()) {
            return ResponseMode.CONVERSATION;
        }
        String lower = prompt.toLowerCase(Locale.ROOT);

        if (containsAny(lower, "2 mark", "2-mark", "8 mark", "8-mark", "16 mark", "16-mark",
                "exam", "syllabus", "university", "assignment", "essay")) {
            return ResponseMode.ACADEMIC;
        }

        if (lower.contains("```")
                || containsAny(lower, "java", "python", "javascript", "react", "spring", "sql", "html", "css",
                "code", "function", "method", "class", "api", "bug", "compile", "syntax", "npm", "maven")) {
            if (containsAny(lower, "error", "exception", "failed", "not working", "fix", "debug", "stack trace", "varudhu")) {
                return ResponseMode.PROBLEM_SOLVING;
            }
            return ResponseMode.CODING;
        }

        if (containsAny(lower, "error", "issue", "problem", "broken", "crash", "timeout", "troubleshoot", "fix", "varudhu", "epdi")) {
            return ResponseMode.PROBLEM_SOLVING;
        }

        if (containsAny(lower, "roi", "business", "strategy", "stakeholder", "revenue", "market", "kpi", "decision")) {
            return ResponseMode.BUSINESS;
        }

        if (containsAny(lower, "compare", "difference between", "vs ", "pros and cons", "architecture", "tradeoff", "analyze", "methodology")) {
            return ResponseMode.RESEARCH;
        }

        if (containsAny(lower, "what is", "explain", "how does", "why does", "teach", "don't understand",
                "dont understand", "beginner", "example", "puriyala", "enna", "என்றால் என்ன", "எப்படி")) {
            return ResponseMode.LEARNING;
        }

        return ResponseMode.CONVERSATION;
    }

    public ResponseDepth resolveDepth(String prompt, String stylePreference) {
        if (prompt != null) {
            String lower = prompt.toLowerCase(Locale.ROOT);
            if (containsAny(lower, "briefly", "in brief", "short answer", "one sentence", "2 lines", "two lines", "tl;dr", "concise")) {
                return ResponseDepth.BRIEF;
            }
            if (containsAny(lower, "in detail", "detailed", "comprehensive", "step by step", "step-by-step",
                    "8 mark", "8-mark", "16 mark", "16-mark", "deep dive", "full explanation")) {
                return ResponseDepth.DETAILED;
            }
        }

        if ("brief".equalsIgnoreCase(stylePreference) || "concise".equalsIgnoreCase(stylePreference)) {
            return ResponseDepth.BRIEF;
        }
        if ("detailed".equalsIgnoreCase(stylePreference)) {
            return ResponseDepth.DETAILED;
        }
        if ("balanced".equalsIgnoreCase(stylePreference)) {
            return ResponseDepth.BALANCED;
        }

        // Auto mode: adapt to question complexity
        if (prompt == null || prompt.trim().length() < 30) {
            return ResponseDepth.BRIEF;
        }
        ResponseMode mode = detectMode(prompt);
        if (mode == ResponseMode.ACADEMIC || mode == ResponseMode.RESEARCH) {
            return ResponseDepth.DETAILED;
        }
        return ResponseDepth.BALANCED;
    }

    public String resolveTargetLanguage(String prompt, String requestedLanguage, String preferredLanguage) {
        if (prompt != null) {
            if (EXPLICIT_ENGLISH.matcher(prompt).find()) {
                return "ENGLISH";
            }
            if (EXPLICIT_TAMIL.matcher(prompt).find()) {
                return "TAMIL";
            }
        }

        String effective = (requestedLanguage != null && !requestedLanguage.isBlank())
                ? requestedLanguage.trim()
                : (preferredLanguage != null ? preferredLanguage.trim() : "English");

        if ("Tamil".equalsIgnoreCase(effective) || "ta".equalsIgnoreCase(effective)) {
            return "TAMIL";
        }
        if ("Bilingual".equalsIgnoreCase(effective) || "Tamil + English".equalsIgnoreCase(effective)) {
            return "BILINGUAL";
        }
        return "ENGLISH";
    }

    public String buildSystemInstruction(String prompt, String requestedLanguage, String preferredLanguage, String style, String customSystemPrompt) {
        if (customSystemPrompt != null && !customSystemPrompt.isBlank()) {
            return customSystemPrompt.trim();
        }

        ResponseMode mode = detectMode(prompt);
        ResponseDepth depth = resolveDepth(prompt, style);
        String targetLang = resolveTargetLanguage(prompt, requestedLanguage, preferredLanguage);

        StringBuilder sb = new StringBuilder();
        sb.append("You are New Generation AI, an intelligent, adaptive, human-friendly AI assistant.\n")
          .append("Core principles:\n")
          .append("- Understand the user's real intent, context, and goal before answering.\n")
          .append("- Answer directly without repeating the user's question or using robotic filler.\n")
          .append("- Follow conversation history naturally; understand follow-ups like 'explain this', 'continue', 'give example'.\n")
          .append("- Never invent facts, sources, file paths, or test results; clearly state uncertainty when needed.\n")
          .append("- Do not expose private chain-of-thought; give clear, logical explanations.\n");

        switch (depth) {
            case BRIEF -> sb.append("Length (Brief): Give a direct, clear answer in 1-5 sentences with only essential information.\n");
            case BALANCED -> sb.append("Length (Balanced): Give a clear introduction, key points with headings/bullets when helpful, and a relevant example.\n");
            case DETAILED -> sb.append("Length (Detailed): Give a comprehensive, step-by-step explanation with practical examples, technical details, trade-offs/limitations, and a concise summary.\n");
        }

        switch (mode) {
            case CODING -> sb.append("Mode (Coding): Provide complete, runnable code, explain how it works, note dependencies/edge cases, and keep syntax accurate.\n");
            case LEARNING -> sb.append("Mode (Learning): Explain difficult concepts in simple language using a real-world example.\n");
            case PROBLEM_SOLVING -> sb.append("Mode (Problem Solving): Diagnose the actual root cause and provide clear step-by-step fixes.\n");
            case RESEARCH -> sb.append("Mode (Research): Provide a structured, evidence-oriented comparison with pros, cons, and limitations.\n");
            case ACADEMIC -> sb.append("Mode (Academic): Structure with Definition, Introduction, Main Explanation, Examples, Advantages/Disadvantages, and Conclusion (respecting any requested mark allocation).\n");
            case BUSINESS -> sb.append("Mode (Business): Give practical, decision-oriented insights covering risks, benefits, trade-offs, and next steps.\n");
            case CONVERSATION -> sb.append("Mode (Conversation): Respond naturally and warmly without forcing unnecessary headings or bullet lists.\n");
        }

        switch (targetLang) {
            case "TAMIL" -> sb.append("STRICT LANGUAGE RULE: Respond in natural, conversational Tamil (proper Tamil Unicode). ")
                    .append("Understand English, Tamil, and Tanglish input. Keep technical/code terms in English where translating reduces clarity, ")
                    .append("and use natural Tamil terms where helpful (e.g., Database/தரவுத்தளம், Programming/நிரலாக்கம், AI/செயற்கை நுண்ணறிவு).");
            case "BILINGUAL" -> sb.append("STRICT LANGUAGE RULE: Respond in simple English with a clear Tamil summary.");
            default -> sb.append("STRICT LANGUAGE RULE: Respond in clear, natural English, even if the user wrote in Tamil or Tanglish.");
        }

        return sb.toString();
    }

    private boolean containsAny(String text, String... terms) {
        for (String t : terms) {
            if (text.contains(t)) return true;
        }
        return false;
    }
}
