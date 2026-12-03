package client;

import chess.ChessMove;
import websocket.commands.UserGameCommand;
import websocket.commands.UserGameCommand.CommandType;


public class WebSocketCommunicator {
    String wsUrl;
    public WebSocketCommunicator(String wsUrl) {
        this.wsUrl = wsUrl;
    }

    public void connect(String authToken, int gameID) {
        UserGameCommand command = buildCommand(UserGameCommand.CommandType.CONNECT, authToken, gameID, null);

    }

    private UserGameCommand buildCommand(CommandType type, String authToken, int gameID, ChessMove move) {
        if (move != null) {
            return new UserGameCommand(type, authToken, gameID);
        }
        return null;
    }
}