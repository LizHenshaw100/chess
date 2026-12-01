package server;


import org.eclipse.jetty.websocket.api.Session;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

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

    public void broadcastAll(int gameID, Session exclude, String json) throws Exception {
        for (Session s : games.getOrDefault(gameID, Set.of())) {
            if (!s.equals(exclude)) {
                s.getRemote().sendString(json);
            }
        }
    }
}
