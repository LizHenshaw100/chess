package service;

import chess.ChessGame;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import exception.AlreadyTakenException;
import exception.BadRequestException;
import exception.UnauthorizedException;
import model.GameData;
import org.junit.jupiter.params.ParameterizedTest;
import requestresultclasses.*;

import java.util.ArrayList;

public class GameService {
    AuthService authService;
    GameDAO gameDAO;
    public GameService(AuthService aService, GameDAO gameDAO1) {
        this.authService = aService;
        this.gameDAO = gameDAO1;
    }

    public CreateGameResult createGame(CreateGameRequest request) throws Exception{
        String gameName = request.gameName();
        if (gameName == null) {
            throw new BadRequestException("bad request");
        }
        if (authService.getAuthData(request.authToken()) == null ) {
            throw new UnauthorizedException("unauthorized");
        }
        return new CreateGameResult(gameDAO.addGameData(null, null, gameName, new ChessGame()));
    }

    public ListGamesResult listGames(ListGamesRequest request) throws Exception {
        if (authService.getAuthData(request.authToken()) == null) {
            throw new UnauthorizedException("unauthorized");
        }
        ArrayList<GameData> gameDataArray = gameDAO.listGames();
        ArrayList<GameSummary> gameSummaryArray = new ArrayList<>();
        for (GameData gameData : gameDataArray) {
            gameSummaryArray.add(new GameSummary(gameData.gameID(), gameData.gameName(), gameData.whiteUsername(), gameData.blackUsername()));
        }
        return new ListGamesResult(gameSummaryArray);
    }

    public void joinGame(JoinGameRequest request) throws Exception {
        if (request == null) {
            throw new BadRequestException("bad request");
        }
        if (authService.getAuthData(request.authToken()) == null) {
            throw new UnauthorizedException("unauthorized");
        }
        if (request.playerColor() == null || (!"WHITE".equals(request.playerColor())&&!"BLACK".equals(request.playerColor()))) {
            throw new BadRequestException("bad request");
        }
        GameData game = gameDAO.getGame(request.gameID());
        if (game == null) {
            throw new BadRequestException("bad request");
        }
        if ("BLACK".equals(request.playerColor()) && game.blackUsername() != null) {
            throw new AlreadyTakenException("already taken");
        }
        if ("WHITE".equals(request.playerColor()) && game.whiteUsername() != null) {
            throw new AlreadyTakenException("already taken");
        }
        gameDAO.join(authService.getAuthData(request.authToken()).username(), request.playerColor(), request.gameID());
    }

    public GameData getGame(int gameID) throws DataAccessException {
        return gameDAO.getGame(gameID);
    }

    public void removePlayer(int gameID, String username) throws DataAccessException{
        GameData game = gameDAO.getGame(gameID);
        if (game == null) {
            return;
        }
        String white = game.whiteUsername();
        String black = game.blackUsername();
        if (username.equals(white)){
            white = null;
        }
        else if (username.equals(black)){
            black = null;
        }
        gameDAO.update(new GameData(gameID, white, black, game.gameName(), game.game()));
    }

    public void resign(int gameID, String username) throws Exception {
        GameData game = gameDAO.getGame(gameID);
        if (game == null) {
            throw new BadRequestException("Error: game does not exist");
        }
        if (!(username.equals(game.whiteUsername())) || !username.equals(game.blackUsername())) {
            throw new UnauthorizedException("Error: observers cannot resign");
        }
        if (game.game().isGameOver()) {
            throw new BadRequestException("Error: game is already over");
        }
        ChessGame chessGame = game.game();
        chessGame.resign();
        gameDAO.update(new GameData(gameID, game.whiteUsername(), game.blackUsername(), game.gameName(), chessGame));
    }

    public void makeMove(int id, ChessGame chessGame) throws DataAccessException {
        GameData game = gameDAO.getGame(id);
        if (game == null) {
            return;
        }
        gameDAO.update(new GameData(id, game.whiteUsername(), game.blackUsername(), game.gameName(), chessGame));
    }
}
