package client;

import chess.ChessMove;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import jakarta.websocket.*;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.function.Consumer;

import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.commands.UserGameCommand.CommandType;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;


public class WebSocketCommunicator extends Endpoint {
    Session session;

    public WebSocketCommunicator(String wsUrl, Consumer<ServerMessage> onMessage) {
        try {
            URI socketURI = new URI(wsUrl.replace("http", "ws") + "/ws");
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, socketURI);

            this.session.addMessageHandler(String.class, message -> handleMessage(message, onMessage));
        } catch(DeploymentException | IOException | URISyntaxException ex) {
            throw new RuntimeException("Could not connect to server: " + ex.getMessage());
        }
    }

    private void handleMessage(String message, Consumer<ServerMessage> onMessage) {
        try {
            Gson gson = new GsonBuilder()
                    .enableComplexMapKeySerialization()
                    .create();

            ServerMessage base = gson.fromJson(message, ServerMessage.class);

            ServerMessage parsed = switch (base.getServerMessageType()) {
                case LOAD_GAME -> gson.fromJson(message, LoadGameMessage.class);
                case NOTIFICATION -> gson.fromJson(message, NotificationMessage.class);
                case ERROR -> gson.fromJson(message, ErrorMessage.class);
            };

            onMessage.accept(parsed);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void connect(String authToken, int gameID) {
        send(new UserGameCommand(UserGameCommand.CommandType.CONNECT, authToken, gameID));
    }

    public void redraw(String authToken, int gameID) {
        send(new UserGameCommand(UserGameCommand.CommandType.REDRAW, authToken, gameID));
    }

    public void leave(String authToken, int gameID) {
        send(new UserGameCommand(UserGameCommand.CommandType.LEAVE, authToken, gameID));
    }

    public void makeMove(String auth, int gameID, ChessMove move) {
        send(new MakeMoveCommand(auth, gameID, move));
    }

    private void send(UserGameCommand command) {
        try {
            session.getBasicRemote().sendText(new Gson().toJson(command));
        }
        catch (IOException ex) {
            throw new RuntimeException("Could not send command: " + ex.getMessage());
        }
    }

    @Override
    public void onOpen(Session session, EndpointConfig endpointConfig) { }
}