package com.gl.aiservice.service;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;

import static org.junit.jupiter.api.Assertions.*;

class ConversationStoreTest {
    @Test
    void isolatesOwnersAndTrimsHistoryAndClearsOnlyOwner() {
        var store = new ConversationStore();
        for (int i = 0; i < 12; i++)
            store.withSession("alice", "shared", h -> {
                h.add(new UserMessage("hello"));
                return null;
            });
        store.withSession("alice", "shared", h -> {
            assertEquals(10, h.size());
            return null;
        });
        store.withSession("bob", "shared", h -> {
            assertTrue(h.isEmpty());
            return null;
        });
        store.clear("bob", "shared");
        store.withSession("alice", "shared", h -> {
            assertEquals(10, h.size());
            return null;
        });
        store.clear("alice", "shared");
        store.withSession("alice", "shared", h -> {
            assertTrue(h.isEmpty());
            return null;
        });
    }

    @Test
    void failureDoesNotSavePartialHistory() {
        var store = new ConversationStore();
        assertThrows(IllegalStateException.class, () -> store.withSession("a", "s", h -> {
            h.add(new UserMessage("unsaved"));
            throw new IllegalStateException();
        }));
        store.withSession("a", "s", h -> {
            assertTrue(h.isEmpty());
            return null;
        });
    }
}
