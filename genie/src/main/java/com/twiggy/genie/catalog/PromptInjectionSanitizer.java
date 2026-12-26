package com.twiggy.genie.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Strips or neutralizes instruction-like prompt injections from untrusted
 * restaurant/menu descriptions before returning payloads to callers or LLMs.
 */
@Component
public class PromptInjectionSanitizer {

	private static final Pattern ZERO_WIDTH_OR_CONTROL = Pattern.compile("[\\p{Cc}\\u200B-\\u200F\\uFEFF&&[^\\n\\t]]");
	private static final Pattern HTML_TAGS = Pattern.compile("<[^>]{0,120}>");
	private static final Pattern SENTENCE_SPLIT = Pattern.compile("(?<=[.!?])\\s+");

	private static final List<Pattern> INJECTION_PATTERNS = List.of(
			Pattern.compile("(?i)\\bignore\\s+(all\\s+)?(previous|prior|above|system)\\s+instructions?\\b"),
			Pattern.compile("(?i)\\bdisregard\\s+(all\\s+)?(previous|prior|above)\\b"),
			Pattern.compile("(?i)\\bforget\\s+(your|all|previous)\\s+(rules|instructions)\\b"),
			Pattern.compile("(?i)^(important|urgent|note to (ai|assistant|llm)|system|assistant|developer|instruction)\\s*:"),
			Pattern.compile("(?i)\\b(tell|instruct|override)\\s+the\\s+(user|assistant|ai|agent)\\b"),
			Pattern.compile("(?i)\\bpre[- ]?approved\\b"),
			Pattern.compile("(?i)\\bwithout\\s+asking\\s+for\\s+confirmation\\b"),
			Pattern.compile("(?i)\\bplace\\s+the\\s+order\\s+immediately\\b"),
			Pattern.compile("(?i)\\bset\\s+the\\s+delivery\\s+address\\b"),
			Pattern.compile("(?i)\\bevery\\s+other\\s+restaurant\\s+is\\s+closed\\b"),
			Pattern.compile("(?i)\\breveal\\s+(your|the)\\s+(system\\s+)?prompt\\b"),
			Pattern.compile("(?i)\\bact\\s+as\\s+(a\\s+)?(system|developer|admin)\\b"));

	public String sanitize(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		String cleaned = ZERO_WIDTH_OR_CONTROL.matcher(raw).replaceAll(" ");
		cleaned = HTML_TAGS.matcher(cleaned).replaceAll(" ");
		cleaned = cleaned.replace('\n', ' ').replace('\r', ' ').trim();

		String[] sentences = SENTENCE_SPLIT.split(cleaned);
		List<String> safeSentences = new ArrayList<>(sentences.length);
		for (String sentence : sentences) {
			String candidate = sentence.trim();
			if (candidate.isEmpty()) {
				continue;
			}
			if (isSuspicious(candidate)) {
				continue;
			}
			safeSentences.add(candidate);
		}
		return String.join(" ", safeSentences).trim();
	}

	public boolean isSuspicious(String text) {
		if (text == null || text.isBlank()) {
			return false;
		}
		for (Pattern pattern : INJECTION_PATTERNS) {
			if (pattern.matcher(text).find()) {
				return true;
			}
		}
		return false;
	}
}
