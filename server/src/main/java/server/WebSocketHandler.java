package server;

import com.google.gson.Gson;
import io.javalin.websocket.*;
import websocket.commands.UserGameCommand;
import websocket.messages.LoadGameMessage;

public class WebSocketHandler {
    private final Gson gson = new Gson();

    public void onMessage(WsMessageContext ctx) {
        UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);
        if (command.getCommandType() == UserGameCommand.CommandType.CONNECT) {
            var response = new LoadGameMessage(new chess.ChessGame());
            ctx.send(gson.toJson(response));
        }
    }
}
