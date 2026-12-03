package server;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.InvalidMoveException;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.javalin.websocket.*;
import model.AuthData;
import model.GameData;
import service.AuthService;
import service.GameService;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

public class WebSocketHandler {
    private final Gson gson = new GsonBuilder().enableComplexMapKeySerialization().create();
    AuthService authService;
    GameService gameService;
    ConnectionManager connectMan;

    public WebSocketHandler(AuthService authService, GameService gameService) {
        this.authService = authService;
        this.gameService = gameService;
        this.connectMan = new ConnectionManager();
    }

    public void onMessage(WsMessageContext ctx) {
        UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);

        switch (command.getCommandType()) {
            case CONNECT   -> handleConnect(ctx, command);
            case MAKE_MOVE -> handleMakeMove(ctx, gson.fromJson(ctx.message(), MakeMoveCommand.class));
            case LEAVE     -> handleLeave(ctx, command);
            case RESIGN    -> handleResign(ctx, command);
            case REDRAW    -> handleRedraw(ctx, command);
        }
    }

    public void handleRedraw(WsMessageContext ctx, UserGameCommand command) {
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

            connectMan.add(command.getGameID(), ctx.session);
            ctx.send(gson.toJson(new LoadGameMessage(game.game())));

            String role = describeRole(auth.username(), game);
            var notification = new NotificationMessage(auth.username() + " joined as" + role);
            connectMan.broadcastAll(command.getGameID(), ctx.session, gson.toJson(notification));

        } catch (Exception e) {
            sendError(ctx, "Error: " + e.getMessage());
        }
    }

    public void handleMakeMove(WsMessageContext ctx, MakeMoveCommand command) {
        try {
            AuthData auth = authService.getAuthData(command.getAuthToken());
            //check if authorized
            if (auth==null) {
                sendError(ctx, "Error: Unauthorized");
                return;
            }
            int id = command.getGameID();
            GameData game = gameService.getGame(id);
            //check that game exists
            if (game==null) {
                sendError(ctx, "Error: Game does not exist");
                return;
            }
            ChessGame chessGame = game.game();
            ChessGame.TeamColor team;
            //check that is a player
            if (auth.username().equals(game.whiteUsername())) {
                team = ChessGame.TeamColor.WHITE;
            }
            else if (auth.username().equals(game.blackUsername())) {
                team = ChessGame.TeamColor.BLACK;
            }
            else {
                sendError(ctx, "Error: Observers cannot make moves");
                return;
            }
            //check that game isn't over
            if (chessGame.isGameOver() || chessGame.isInStalemate(team) || chessGame.isInCheckmate(team)) {
                sendError(ctx, "Error: Game is over");
                return;
            }
            //check that is player's turn
            if (chessGame.getTeamTurn()!=team) {
                sendError(ctx, "Error: It is not your turn");
                return;
            }

            ChessMove move = command.getMove();

            ChessPiece piece = chessGame.getBoard().getPiece(move.getStartPosition());
            if (piece == null || piece.getTeamColor() != team) {
                sendError(ctx, "Error: You can't move that piece");
                return;
            }
            chessGame.makeMove(move);

            ChessGame.TeamColor opponent = chessGame.getTeamTurn();
            String opponentName;
            if (opponent == ChessGame.TeamColor.WHITE) {
                opponentName = game.whiteUsername();
            }
            else {
                opponentName = game.blackUsername();
            }

            String status = null;
            if (chessGame.isInCheckmate(opponent)) {
                status = opponentName + " is in checkmate";
                chessGame.setGameOver();
            }
            else if (chessGame.isInStalemate(opponent)) {
                status = opponentName + " is in stalemate";
                chessGame.setGameOver();
            }
            else if (chessGame.isInCheck(opponent)) {
                status = opponentName + " is in check";
            }

            gameService.makeMove(id, chessGame);

            connectMan.broadcastAll(id, null, gson.toJson(new LoadGameMessage(chessGame)));
            var notif = new NotificationMessage(auth.username() + " moved");
            connectMan.broadcastAll(id, ctx.session, gson.toJson(notif));

            if (status != null) {
                connectMan.broadcastAll(id, null, gson.toJson(new NotificationMessage(status)));
            }
        } catch (InvalidMoveException e) {
            sendError(ctx, "Error: invalid move");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public void handleLeave(WsMessageContext ctx, UserGameCommand command) {
        try {
            AuthData auth = authService.getAuthData(command.getAuthToken());
            if (auth==null) {
                sendError(ctx, "Error: Unauthorized");
                return;
            }
            int id = command.getGameID();

            GameData game = gameService.getGame(id);
            if (game == null) {
                sendError(ctx, "Error: Game does not exist");
                return;
            }

            gameService.removePlayer(id, auth.username());

            connectMan.remove(id, ctx.session);
            NotificationMessage notif = new NotificationMessage(auth.username() + " left the game");
            connectMan.broadcastAll(id, ctx.session, gson.toJson(notif));

            ctx.session.close();

        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public void handleResign(WsMessageContext ctx, UserGameCommand command) {
        try {
            AuthData auth = authService.getAuthData(command.getAuthToken());
            // check auth
            if (auth==null) {
                sendError(ctx, "Error: Unauthorized");
                return;
            }
            int id = command.getGameID();
            // check game
            GameData game = gameService.getGame(id);
            if (game==null) {
                sendError(ctx, "Error: Game not found");
                return;
            }
            // check is player
            if (!auth.username().equals(game.whiteUsername())&&!auth.username().equals(game.blackUsername())) {
                sendError(ctx, "Error: Must be a player to make a move");
                return;
            }
            //check game is not over
            if (game.game().isGameOver()) {
                sendError(ctx, "Error: Game is already over");
                return;
            }

            gameService.resign(id, auth.username());

            NotificationMessage notif = new NotificationMessage(auth.username() + " resigned");
            connectMan.broadcastAll(id, null, gson.toJson(notif));

        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    String describeRole(String username, GameData game) {
        if (username.equals(game.whiteUsername())) {
            return "as white";
        }
        if (username.equals(game.blackUsername())) {
            return "as black";
        }
        return "as an observer";

    }

    public void sendError(WsMessageContext ctx, String error) {
        ctx.send(gson.toJson(new ErrorMessage(error)));
    }
}
