package com.twiggy.genie.agent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * In-memory multi-turn conversation store strictly isolated by (userId, conversationId).
 */
@Component
public class ConversationMemoryStore {

	private static final int MAX_MESSAGES = 40;

	private final ConcurrentHashMap<String, List<Map<String, Object>>> conversations = new ConcurrentHashMap<>();

	public List<Map<String, Object>> getMessages(UUID userId, String conversationId) {
		List<Map<String, Object>> list = conversations.get(key(userId, conversationId));
		if (list == null) {
			return List.of();
		}
		synchronized (list) {
			return new ArrayList<>(list);
		}
	}

	public void append(UUID userId, String conversationId, Map<String, Object> message) {
		List<Map<String, Object>> list = conversations.computeIfAbsent(
				key(userId, conversationId), k -> new ArrayList<>());
		synchronized (list) {
			list.add(message);
			while (list.size() > MAX_MESSAGES) {
				list.remove(0);
			}
		}
	}

	public void clear(UUID userId, String conversationId) {
		conversations.remove(key(userId, conversationId));
	}

	private static String key(UUID userId, String conversationId) {
		return userId + ":" + conversationId;
	}
}
