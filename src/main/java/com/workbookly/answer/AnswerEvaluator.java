package com.workbookly.answer;

import com.workbookly.book.dto.ConfigField;
import com.workbookly.book.dto.FieldType;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class AnswerEvaluator {

    private static final Pattern CURLY_APOSTROPHES = Pattern.compile("[\\u2018\\u2019\\u201B\\u02BC\\u0060\\u00B4\\u02B9]");
    private static final Pattern CURLY_QUOTES = Pattern.compile("[\\u201C\\u201D\\u201E\\u00AB\\u00BB]");
    private static final Pattern TYPOGRAPHIC_DASHES = Pattern.compile("[\\u2013\\u2014\\u2212]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern WORD_END_PUNCTUATION = Pattern.compile("[.!?;:,]+(?=\\s|$)");
    private static final Pattern OPTIONAL_PARENS = Pattern.compile("\\(([^()]+)\\)");
    private static final Pattern CAN_NOT = Pattern.compile("(?i)\\bcan\\s+not\\b");

    private static final int MAX_PAREN_DEPTH = 3;
    private static final int MAX_COMBINATIONS = 16;

    private static final Map<String, String> UNAMBIGUOUS_CONTRACTIONS = Map.ofEntries(
            Map.entry("can't", "cannot"),
            Map.entry("won't", "will not"),
            Map.entry("shan't", "shall not"),
            Map.entry("don't", "do not"),
            Map.entry("doesn't", "does not"),
            Map.entry("didn't", "did not"),
            Map.entry("isn't", "is not"),
            Map.entry("aren't", "are not"),
            Map.entry("wasn't", "was not"),
            Map.entry("weren't", "were not"),
            Map.entry("haven't", "have not"),
            Map.entry("hasn't", "has not"),
            Map.entry("hadn't", "had not"),
            Map.entry("wouldn't", "would not"),
            Map.entry("couldn't", "could not"),
            Map.entry("shouldn't", "should not"),
            Map.entry("mustn't", "must not"),
            Map.entry("mightn't", "might not"),
            Map.entry("needn't", "need not"),
            Map.entry("i'm", "i am"),
            Map.entry("let's", "let us"),
            Map.entry("you're", "you are"),
            Map.entry("we're", "we are"),
            Map.entry("they're", "they are"),
            Map.entry("i've", "i have"),
            Map.entry("you've", "you have"),
            Map.entry("we've", "we have"),
            Map.entry("they've", "they have"),
            Map.entry("i'll", "i will"),
            Map.entry("you'll", "you will"),
            Map.entry("he'll", "he will"),
            Map.entry("she'll", "she will"),
            Map.entry("it'll", "it will"),
            Map.entry("we'll", "we will"),
            Map.entry("they'll", "they will"),
            Map.entry("there'll", "there will"),
            Map.entry("that'll", "that will"),
            Map.entry("who'll", "who will"),
            Map.entry("what'll", "what will")
    );

    private static final Set<String> AMBIGUOUS_S_ROOTS = Set.of(
            "he", "she", "it", "that", "there", "here", "what", "who", "where", "how", "when", "why"
    );

    private static final Set<String> AMBIGUOUS_D_ROOTS = Set.of(
            "i", "you", "he", "she", "it", "we", "they", "there", "that", "who"
    );

    public boolean evaluate(String userValue, ConfigField field) {
        if (field == null || field.type() == FieldType.OPEN) {
            return false;
        }
        if (userValue == null || userValue.isBlank()) {
            return false;
        }
        List<String> expectedAnswers = field.answers();
        if (expectedAnswers == null || expectedAnswers.isEmpty()) {
            return false;
        }
        boolean caseSensitive = field.effectiveCaseSensitive();

        if (field.type() == FieldType.CHOICE || field.type() == FieldType.MATCH) {
            return evaluateExactToken(userValue, expectedAnswers, caseSensitive);
        }

        String normalizedUser = normalizeText(userValue, caseSensitive);
        if (normalizedUser.isEmpty()) {
            return false;
        }
        Set<String> userCanonicalForms = expandContractions(normalizedUser);

        for (String expectedPattern : expectedAnswers) {
            if (expectedPattern == null || expectedPattern.isBlank()) {
                continue;
            }
            for (String expectedVariant : expandExpectedPattern(expectedPattern, caseSensitive)) {
                if (normalizedUser.equals(expectedVariant)) {
                    return true;
                }
                Set<String> expectedCanonicalForms = expandContractions(expectedVariant);
                if (!Collections.disjoint(userCanonicalForms, expectedCanonicalForms)) {
                    return true;
                }
            }
        }
        return false;
    }

    public String normalizeText(String raw, boolean caseSensitive) {
        if (raw == null) {
            return "";
        }
        String text = Normalizer.normalize(raw, Normalizer.Form.NFC);
        text = CURLY_APOSTROPHES.matcher(text).replaceAll("'");
        text = CURLY_QUOTES.matcher(text).replaceAll("\"");
        text = TYPOGRAPHIC_DASHES.matcher(text).replaceAll("-");
        text = WHITESPACE.matcher(text).replaceAll(" ").trim();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            text = text.substring(1, text.length() - 1).trim();
        }
        text = WORD_END_PUNCTUATION.matcher(text).replaceAll("").trim();
        text = WHITESPACE.matcher(text).replaceAll(" ");
        if (!caseSensitive) {
            text = text.toLowerCase(Locale.ROOT);
        }
        return text;
    }

    private boolean evaluateExactToken(String userValue, List<String> expectedAnswers, boolean caseSensitive) {
        String trimmedUser = userValue.trim();
        for (String expected : expectedAnswers) {
            if (expected == null) {
                continue;
            }
            String trimmedExpected = expected.trim();
            if (caseSensitive ? trimmedUser.equals(trimmedExpected) : trimmedUser.equalsIgnoreCase(trimmedExpected)) {
                return true;
            }
        }
        return false;
    }

    Set<String> expandExpectedPattern(String rawPattern, boolean caseSensitive) {
        String unified = CURLY_APOSTROPHES.matcher(Normalizer.normalize(rawPattern, Normalizer.Form.NFC)).replaceAll("'");
        String[] topAlternatives = unified.split("\\s+/\\s+");
        Set<String> results = new LinkedHashSet<>();

        for (String phrase : topAlternatives) {
            List<String> parenExpanded = new ArrayList<>();
            expandOptionalParentheses(phrase, 0, parenExpanded);
            for (String candidate : parenExpanded) {
                String normalized = normalizeText(candidate, caseSensitive);
                if (!normalized.isEmpty()) {
                    results.addAll(expandSlashTokens(normalized, caseSensitive));
                }
            }
        }
        return results;
    }

    private void expandOptionalParentheses(String input, int depth, List<String> sink) {
        if (depth >= MAX_PAREN_DEPTH) {
            sink.add(input);
            return;
        }
        Matcher matcher = OPTIONAL_PARENS.matcher(input);
        if (!matcher.find()) {
            sink.add(input);
            return;
        }
        String prefix = input.substring(0, matcher.start());
        String optionalContent = matcher.group(1);
        String suffix = input.substring(matcher.end());

        expandOptionalParentheses(prefix + optionalContent + suffix, depth + 1, sink);
        expandOptionalParentheses(prefix + " " + suffix, depth + 1, sink);
    }

    private List<String> expandSlashTokens(String normalized, boolean caseSensitive) {
        String[] tokens = normalized.split(" ");
        List<String> partials = List.of("");

        for (String token : tokens) {
            List<String> tokenVariants = splitSlashWord(token);
            List<String> next = new ArrayList<>();
            for (String partial : partials) {
                for (String variant : tokenVariants) {
                    String combined = partial.isEmpty() ? variant : partial + " " + variant;
                    next.add(normalizeText(combined, caseSensitive));
                    if (next.size() >= MAX_COMBINATIONS) {
                        break;
                    }
                }
                if (next.size() >= MAX_COMBINATIONS) {
                    break;
                }
            }
            partials = next;
        }
        return partials;
    }

    private List<String> splitSlashWord(String token) {
        if (token.indexOf('/') <= 0 || token.endsWith("/")) {
            return List.of(token);
        }
        String[] parts = token.split("/");
        List<String> clean = new ArrayList<>(parts.length);
        for (String part : parts) {
            if (part.isBlank()) {
                return List.of(token);
            }
            clean.add(part);
        }
        return clean;
    }

    Set<String> expandContractions(String normalizedPhrase) {
        String collapsedCannot = replaceCanNotPreservingCase(normalizedPhrase);
        String[] tokens = collapsedCannot.split(" ");
        List<String> partials = List.of("");

        for (int index = 0; index < tokens.length; index++) {
            List<String> replacements = expandTokenContraction(tokens[index], index == 0);
            List<String> next = new ArrayList<>();
            for (String partial : partials) {
                for (String rep : replacements) {
                    next.add(partial.isEmpty() ? rep : partial + " " + rep);
                    if (next.size() >= MAX_COMBINATIONS) {
                        break;
                    }
                }
                if (next.size() >= MAX_COMBINATIONS) {
                    break;
                }
            }
            partials = next;
        }
        return new LinkedHashSet<>(partials);
    }

    private String replaceCanNotPreservingCase(String phrase) {
        Matcher matcher = CAN_NOT.matcher(phrase);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String matched = matcher.group();
            String replacement = Character.isUpperCase(matched.charAt(0)) ? "Cannot" : "cannot";
            matcher.appendReplacement(sb, replacement);
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private List<String> expandTokenContraction(String token, boolean leadingToken) {
        String lower = token.toLowerCase(Locale.ROOT);

        String unambiguous = UNAMBIGUOUS_CONTRACTIONS.get(lower);
        if (unambiguous != null) {
            return List.of(applyInitialCase(token, unambiguous));
        }

        if (leadingToken) {
            return switch (lower) {
                case "'m" -> List.of("am");
                case "'re" -> List.of("are");
                case "'ve" -> List.of("have");
                case "'ll" -> List.of("will");
                case "'s" -> List.of("is", "has");
                case "'d" -> List.of("had", "would");
                default -> expandPronounAmbiguous(token, lower);
            };
        }
        return expandPronounAmbiguous(token, lower);
    }

    private List<String> expandPronounAmbiguous(String token, String lower) {
        if (lower.endsWith("'s")) {
            String rootLower = lower.substring(0, lower.length() - 2);
            if (AMBIGUOUS_S_ROOTS.contains(rootLower)) {
                String rootOriginal = token.substring(0, token.length() - 2);
                return List.of(rootOriginal + " is", rootOriginal + " has");
            }
        }
        if (lower.endsWith("'d")) {
            String rootLower = lower.substring(0, lower.length() - 2);
            if (AMBIGUOUS_D_ROOTS.contains(rootLower)) {
                String rootOriginal = token.substring(0, token.length() - 2);
                return List.of(rootOriginal + " had", rootOriginal + " would");
            }
        }
        return List.of(token);
    }

    private String applyInitialCase(String source, String replacement) {
        if (!source.isEmpty() && Character.isUpperCase(source.charAt(0)) && !replacement.isEmpty()) {
            return Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
        }
        return replacement;
    }
}
