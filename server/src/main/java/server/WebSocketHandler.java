package server;

import com.google.gson.Gson;
import io.javalin.websocket.*;
import model.AuthData;
import model.GameData;
import service.AuthService;
import service.GameService;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;

public class WebSocketHandler {
    private final Gson gson = new Gson();
    AuthService authService;
    GameService gameService;

    public WebSocketHandler(AuthService authService, GameService gameService) {
        this.authService = authService;
        this.gameService = gameService;
    }

    public void onMessage(WsMessageContext ctx) {
        UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);

        switch (command.getCommandType()) {
            case CONNECT   -> handleConnect(ctx, command);
            // case MAKE_MOVE -> handleMakeMove(ctx, message);
            // case LEAVE     -> handleLeave(ctx, command);
            // case RESIGN    -> handleResign(ctx, command);
        }
    }

    public void handleConnect(WsMessageContext ctx, UserGameCommand command) {
        try {
            AuthData auth = authService.getAuthData(command.getAuthToken());
            if (auth==null) {
                sendError(ctx, "Error: unauthorized");
                return;
            }

            GameData game = gameService.getGame(command.getGameID());
            if (game == null) {
                sendError(ctx, "Error: game does not exist");
                return;
            }

            ctx.send(gson.toJson(new LoadGameMessage(game.game())));
        } catch (Exception e) {
            sendError(ctx, "Error: " + e.getMessage());
        }
    }

    public void sendError(WsMessageContext ctx, String error) {
        ctx.send(gson.toJson(new ErrorMessage(error)));
    }
}
