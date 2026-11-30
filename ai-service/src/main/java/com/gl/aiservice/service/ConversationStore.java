package com.gl.aiservice.service;

import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

/**
 * Bounded single-instance memory. All operations for a session are serialized.
 */
@Component
public class ConversationStore {
    private record Key(String owner, String id) {
    }

    private static final class Session {
        final ReentrantLock lock = new ReentrantLock();
        List<Message> history = new ArrayList<>();
        Instant touched = Instant.now();
    }

    private final Map<Key, Session> sessions = new HashMap<>();
    private final Duration ttl = Duration.ofMinutes(30);

    public <T> T withSession(String owner, String id, Function<List<Message>, T> work) {
        Session session;
        synchronized (sessions) {
            sessions.entrySet().removeIf(e -> !e.getValue().lock.isLocked()
                    && e.getValue().touched.plus(ttl).isBefore(Instant.now()));
            Key key = new Key(owner, id);
            session = sessions.get(key);
            if (session == null) {
                if (sessions.size() >= 1000)
                    throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Session capacity reached");
                session = new Session();
                sessions.put(key, session);
            }
            if (!session.lock.tryLock())
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Session already processing a request");
        }
        try {
            var copy = new ArrayList<>(session.history);
            T result = work.apply(copy);
            session.history = new ArrayList<>(copy.subList(Math.max(0, copy.size() - 10), copy.size()));
            return result;
        } finally {
            synchronized (sessions) {
                session.touched = Instant.now();
                session.lock.unlock();
            }
        }
    }

    public void clear(String owner, String id) {
        synchronized (sessions) {
            Key key = new Key(owner, id);
            Session s = sessions.get(key);
            if (s != null && s.lock.isLocked())
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Session is busy");
            sessions.remove(key);
        }
    }
}
