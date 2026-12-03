package client;

import chess.ChessMove;
import com.google.gson.Gson;
import jakarta.websocket.*;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import websocket.commands.UserGameCommand;
import websocket.commands.UserGameCommand.CommandType;



public class WebSocketCommunicator extends Endpoint {
    Session session;

    public WebSocketCommunicator(String wsUrl) {
        try {
            URI socketURI = new URI(wsUrl.replace("http", "ws") + "/ws");
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, socketURI);
        }
        catch(DeploymentException | IOException | URISyntaxException ex) {
            throw new RuntimeException("Could not connect to server: " + ex.getMessage());
        }
    }

    public void connect(String authToken, int gameID) {
        send(new UserGameCommand(UserGameCommand.CommandType.CONNECT, authToken, gameID));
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