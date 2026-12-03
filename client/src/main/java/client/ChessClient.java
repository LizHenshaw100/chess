package client;

import java.util.*;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPosition;
import requestresultclasses.*;
import ui.ChessBoardString;
import ui.EscapeSequences.*;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import static ui.EscapeSequences.RESET_TEXT_COLOR;
import static ui.EscapeSequences.SET_TEXT_COLOR_RED;

public class ChessClient {
    private String visitorName = null;
    private String auth = null;
    private ChessGame currentGame;
    private int currentGameID;
    private ChessGame.TeamColor color;
    private final ServerFacade serverFacade;
    private ChessBoardString board;
    private final String serverUrl;
    private final String wsUrl;
    private State state = State.SIGNEDOUT;
    private final Repl repl;
    private final ArrayList<GameSummary> gameList;
    private WebSocketCommunicator wsCom;

    public ChessClient(String serverUrl, Repl repl) throws Exception {
        serverFacade = new ServerFacade(serverUrl);
        board = new ChessBoardString();
        gameList = new ArrayList<>();
        this.serverUrl = serverUrl;
        this.repl = repl;
        wsUrl = serverUrl.replace("http://", "ws://")
                .replace("https://", "wss://") + "/ws";
    }

    public String eval(String input) {
        try {
            var tokens = input.split("\\s");
            tokens[0] = tokens[0].toLowerCase();
            var cmd = (tokens.length > 0) ? tokens[0] : "help";
            var params = Arrays.copyOfRange(tokens, 1, tokens.length);
            return switch (cmd) {
                case "register" -> register(params);
                case "login" -> login(params);
                case "logout" -> logout();
                case "create" -> createGame(params);
                case "list" -> listGames();
                case "join" -> join(params);
                case "observe" -> observe(params);
                case "clear" -> clear();
                case "redraw" -> redraw();
                case "leave" -> leave();
                case "cheat" -> cheat(params);
                case "move" -> makeMove(params);
                default -> help();
            };
        } catch (Exception ex) {
            return ex.getMessage();
        }
    }

    public String makeMove(String... params) throws Exception {
        if (state!=State.INGAME) {
            throw new Exception(SET_TEXT_COLOR_RED + "You have to be in game to cheat" + RESET_TEXT_COLOR);
        }
        if (params.length < 2 || params.length > 3) {
            throw new Exception(SET_TEXT_COLOR_RED + "Just type the start coordinate, the end coordinate, " +
                    "and the promo piece if applicable" + RESET_TEXT_COLOR);
        }
        String start = params[0].toLowerCase();
        String end = params[0].toLowerCase();
        if (start.length()!=2 || end.length()!=2) {
            throw new Exception(SET_TEXT_COLOR_RED + "Just add the coordinate you want the moves for (a1, e6, h8)" + RESET_TEXT_COLOR);
        }
        if (!start.matches("[a-h][1-8]") || !end.matches("[a-h][1-8]")) {
            throw new Exception(SET_TEXT_COLOR_RED + "Just add the coordinate you want the moves for (a1, e6, h8)" + RESET_TEXT_COLOR);
        }
        int sCol = start.charAt(0) - 'a' + 1;
        int sRow = Character.getNumericValue(start.charAt(1));
        ChessPosition startPosition = new ChessPosition(sRow, sCol);

        int eCol = end.charAt(0) - 'a' + 1;
        int eRow = Character.getNumericValue(end.charAt(1));
        ChessPosition endPosition = new ChessPosition(eRow, eCol);

        ChessMove move = new ChessMove(startPosition, endPosition, null);

        try {
            wsCom.makeMove(auth, currentGameID, move);
        }
        catch (Exception e) {
            throw new Exception(SET_TEXT_COLOR_RED + "Not a valid move" + RESET_TEXT_COLOR);
        }
        return "Submitting move...";
    }

    public String cheat(String... params) throws Exception {
        if (state!=State.INGAME) {
            throw new Exception(SET_TEXT_COLOR_RED + "You have to be in game to cheat" + RESET_TEXT_COLOR);
        }
        if (params.length != 1) {
            throw new Exception(SET_TEXT_COLOR_RED + "Just add the coordinate you want the moves for (a1, e6, h8)" + RESET_TEXT_COLOR);
        }
        String coord = params[0].toLowerCase();
        if (coord.length()>2) {
            throw new Exception(SET_TEXT_COLOR_RED + "Just add the coordinate you want the moves for (a1, e6, h8)" + RESET_TEXT_COLOR);
        }
        if (!coord.matches("[a-h][1-8]")) {
            throw new Exception(SET_TEXT_COLOR_RED + "Just add the coordinate you want the moves for (a1, e6, h8)" + RESET_TEXT_COLOR);
        }
        int col = coord.charAt(0) - 'a' + 1;
        int row = Character.getNumericValue(coord.charAt(1));

        ChessPosition position = new ChessPosition(row, col);
        Collection<ChessMove> moves = currentGame.validMoves(position);

        Set<ChessPosition> highlightedSquares = new HashSet<>();

        for (ChessMove move : moves) {
            highlightedSquares.add(move.getEndPosition());
        }

        return board.chessBoard(currentGame, color, highlightedSquares);
    }

    public String leave() throws Exception {
        if (state != State.INGAME) {
            throw new Exception(SET_TEXT_COLOR_RED + "You have to be in a game to leave" + RESET_TEXT_COLOR);
        }
        wsCom.leave(auth, currentGameID);

        currentGame = null;
        currentGameID = 0;
        color = null;
        wsCom = null;

        state = State.SIGNEDIN;

        return "Leaving game...";
    }

    public String redraw() throws Exception {
        if (state != State.INGAME) {
            throw new Exception(SET_TEXT_COLOR_RED + "You have to be in a game to redraw" + RESET_TEXT_COLOR);
        }

        wsCom.redraw(auth, currentGameID);

        return "Redrawing board...";
    }

    public String clear() throws Exception {
        serverFacade.clear();
        return "Clear was successful";
    }

    public String register(String... params) throws Exception {
        if (state==State.SIGNEDIN) {
            throw new Exception(SET_TEXT_COLOR_RED + "You don't need to create an account, you're already signed in!" + RESET_TEXT_COLOR);
        }
        if (params.length != 3) {
            throw new Exception(SET_TEXT_COLOR_RED + "Incorrect number of parameters, expected 3" + RESET_TEXT_COLOR);
        }
        //Add try catch here
        RegisterRequest request = new RegisterRequest(params[0], params[1], params[2]);
        try {
            RegisterResult result = serverFacade.register(request);
            state = State.SIGNEDIN;
            visitorName = params[0];
            auth = result.authToken();
            return "You have successfully registered and have been logged in!";
        }
        catch (Exception e) {
            return SET_TEXT_COLOR_RED + "Sorry, that username is already taken." + RESET_TEXT_COLOR;
        }
    }

    public String login(String... params) throws Exception {
        if (state==State.SIGNEDIN) {
            throw new Exception(SET_TEXT_COLOR_RED + "You don't need to login, you're already signed in!" + RESET_TEXT_COLOR);
        }
        if (params.length != 2) {
            throw new Exception(SET_TEXT_COLOR_RED + "Incorrect number of parameters, expected 2" + RESET_TEXT_COLOR);
        }
        try {
            LoginRequest request = new LoginRequest(params[0], params[1]);
            LoginResult result = serverFacade.login(request);
            visitorName = result.username();
            auth = result.authToken();
            state = State.SIGNEDIN;
            return "Welcome back " + visitorName;
        }
        catch(Exception e) {
            throw new Exception(SET_TEXT_COLOR_RED + "Incorrect username or password" + RESET_TEXT_COLOR);
        }
    }

    public String logout() throws Exception{
        if (state==State.SIGNEDOUT) {
            throw new Exception(SET_TEXT_COLOR_RED + "You can't log out when you're not signed in silly" + RESET_TEXT_COLOR);
        }
        LogoutRequest request = new LogoutRequest(auth);
        serverFacade.logout(request);
        auth = null;
        visitorName = null;
        gameList.clear();
        state = State.SIGNEDOUT;
        return "Thanks for playing!";
    }

    public String createGame(String... params) throws Exception{
        if (state==State.SIGNEDOUT) {
            throw new Exception(SET_TEXT_COLOR_RED + "You can't create a game if you're not signed in silly" + RESET_TEXT_COLOR);
        }
        if(params.length != 1) {
            throw new Exception(SET_TEXT_COLOR_RED + "Expected 1 parameter. " +
                    "Try again with just the command create and the the name of the game (no white space)" + RESET_TEXT_COLOR);
        }
        CreateGameRequest request = new CreateGameRequest(auth, params[0]);
        CreateGameResult result = serverFacade.createGame(request, auth);
        listGames();
        for (int i=0; i<gameList.toArray().length; i++) {
            if (gameList.get(i).gameID() == result.gameID()) {
                return "You have successfully created a game with id " + (i+1);
            }
        }
        throw new Exception("Error: Contact management");
    }

    public String listGames() throws Exception{
        if (state!=State.SIGNEDIN) {
            throw new Exception("Sign in first!");
        }
        ListGamesResult result = serverFacade.listGames(auth);
        Collection<GameSummary> games = result.games();
        if (games==null || games.isEmpty()) {
            return "Sorry, there are no games currently. Use create to make one";
        }
        gameList.clear();
        gameList.addAll(games);
        String returnString = "";
        for (int i=0; i<gameList.toArray().length; i++) {
            GameSummary game = gameList.get(i);
            returnString = returnString + "\n" + game.gameName() + ": " + (i+1) + "\n";
            if (game.whiteUsername() != null) {
                returnString = returnString + "white: " + game.whiteUsername();
            }
            else {
                returnString = returnString + "white: AVAILABLE";
            }
            if (game.blackUsername()!=null) {
                returnString = returnString + "\nblack: " + game.blackUsername();
            }
            else {
                returnString = returnString + "\nblack: AVAILABLE";
            }
            returnString = returnString + "\n";
        }
        return returnString ;
    }

    public String join(String... params) throws Exception{
        if (params.length != 2) {
            throw new Exception(SET_TEXT_COLOR_RED + "Incorrect number of parameters. Expected: ID BLACK|WHITE" + RESET_TEXT_COLOR);
        }
        if (!params[1].equals("WHITE") && !params[1].equals("BLACK")) {
            throw new Exception(SET_TEXT_COLOR_RED + params[1] + " is not a color. Please try again with WHITE or BLACK" + RESET_TEXT_COLOR);
        }
        try {
            int gameID = (Integer.parseInt(params[0])) - 1;
            int realGameID = gameList.get(gameID).gameID();
            JoinGameRequest request = new JoinGameRequest(auth, params[1], realGameID);
            serverFacade.joinGame(request, auth);
            color = params[1].equals("WHITE") ? ChessGame.TeamColor.WHITE : ChessGame.TeamColor.BLACK;
            state = State.INGAME;
            wsCom = new WebSocketCommunicator(serverUrl, this::handleMessage);
            wsCom.connect(auth, realGameID);
            currentGameID = realGameID;
            return visitorName + " has joined as " + (color == ChessGame.TeamColor.WHITE ? "White" : "Black");
        }
        catch (NumberFormatException | IndexOutOfBoundsException e) {
            throw new Exception(SET_TEXT_COLOR_RED + params[0] + " is not a valid game id. Please enter a valid game id" + RESET_TEXT_COLOR);
        }
        catch (Exception e) {
            throw new Exception(SET_TEXT_COLOR_RED + "Sorry, that color is already taken" + RESET_TEXT_COLOR);
        }
    }

    public String observe(String... params) throws Exception {
        if (params.length != 1) {
            throw new Exception(SET_TEXT_COLOR_RED + "You just need to type the game number to observe a game. Try again" + RESET_TEXT_COLOR);
        }
        try {
            int gameID = (Integer.parseInt(params[0])) - 1;
            int realGameID = gameList.get(gameID).gameID();
            for (GameSummary game : gameList) {
                if (game.gameID()==realGameID) {
                    return board.getBoard("WHITE");
                }
            }
            throw new Exception(SET_TEXT_COLOR_RED + gameID + " is not a valid game. Use the list command to see valid games" + RESET_TEXT_COLOR);
        }
        catch (NumberFormatException | IndexOutOfBoundsException e) {
            throw new Exception(SET_TEXT_COLOR_RED + params[0] + " is not a valid game id. " +
                    "Enter the game number to observe a game" + RESET_TEXT_COLOR);
        }
    }

    public String help() {
        if (state == State.SIGNEDOUT) {
            return """
                    - help - with possible commands
                    - quit - playing chess
                    - login <USERNAME> <PASSWORD> - to play chess
                    - register <USERNAME> <PASSWORD> <EMAIL> - to create an account
                    """;
        }
        else if (state == State.SIGNEDIN) {
            return """
                    - create <NAME> - a game
                    - list - games
                    - join <ID> [BLACK|WHITE] - a game
                    - observe <ID> - a game
                    - logout - when you are done
                    - quit - playing chess
                    - help - with possible commands
                    """;
        }
        else {
            return """
                    - redraw - draw the chess board again
                    - leave - leave the game
                    - move <START> <END> <PROMOTION_PIECE> - Makes a move.
                        Use format <Letter><Number> for coordinates and 
                        Q (queen), B (bishop), k (knight), or R (rook) 
                        for the promotion piece
                    - resign - resigns from the game
                    - cheat <COORDINATE> - shows all legal moves for a particular square
                    - quit - playing chess
                    - help - with possible commands
                    """;
        }
    }

    public void handleMessage(ServerMessage message) {
        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                currentGame = ((LoadGameMessage) message).getGame();
                System.out.println("\n" + board.chessBoard(currentGame, color, null));
            }
            case NOTIFICATION -> System.out.println("\n" + ((NotificationMessage) message).getMessage());
            case ERROR -> System.out.println("\n" + ((ErrorMessage) message).getError());
        }
    }
}