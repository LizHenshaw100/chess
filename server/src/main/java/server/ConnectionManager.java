package server;


import org.eclipse.jetty.websocket.api.Session;

import java.util.*;

public class ConnectionManager {
    Map<Integer, Set<Session>> games = new HashMap<>();

    public void add(int gameID, Session session) {
        games.computeIfAbsent(gameID, id -> new HashSet<>()).add(session);
    }

    public void remove(int gameID, Session session) {
        Set<Session> sessions = games.get(gameID);
        if (sessions != null) {
            sessions.remove(session);
        }
    }

    public void removeSession(Session session) {
        for (Set<Session> sessions : games.values()) {
            sessions.remove(session);
        }
    }

    public void broadcastAll(int gameID, Session exclude, String json) throws Exception {
        Set<Session> sessions = games.get(gameID);
        if (sessions==null) {
            return;
        }
        for (Session s : new ArrayList<>(sessions)) {
            if (!s.isOpen()) {
                sessions.remove(s);
            }
            else if (!s.equals(exclude)) {
                try {
                    s.getRemote().sendString(json);
                } catch (Exception e) {
                    sessions.remove(s);
                }
            }
        }
    }
}
