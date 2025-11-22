// backend/src/main/java/com/example/multiplayer/GameServerApplication.java
package com.example.multiplayer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.standard.ServerEndpointExporter;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.context.annotation.Configuration;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@SpringBootApplication
public class GameServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(GameServerApplication.class, args);
    }

    // WebSocket handler bean
    @Bean
    public GameWebSocketHandler gameWebSocketHandler() {
        return new GameWebSocketHandler();
    }

    // Enable Spring WebSocket config
    @Configuration
    @EnableWebSocket
    public static class WebSocketConfig implements WebSocketConfigurer {
        private final GameWebSocketHandler handler;

        public WebSocketConfig(GameWebSocketHandler handler) {
            this.handler = handler;
        }

        @Override
        public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
            registry.addHandler(handler, "/game").setAllowedOrigins("*");
        }
    }

    // Main handler — contains in-memory state and all logic
    public static class GameWebSocketHandler extends TextWebSocketHandler {
        private final ObjectMapper mapper = new ObjectMapper();

        // Sessions
        private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

        // Players by sessionId -> Player
        private final Map<String, Player> players = new ConcurrentHashMap<>();

        // Waiting queue for matchmaking
        private final Deque<Player> waiting = new ArrayDeque<>();

        // Active games: gameId -> Game
        private final Map<String, Game> games = new ConcurrentHashMap<>();

        // Simple leaderboard
        private final Map<String, Integer> scoreboard = new ConcurrentHashMap<>();

        private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

        public GameWebSocketHandler() {
            // schedule cleanup of finished games occasionally
            scheduler.scheduleAtFixedRate(() -> {
                games.entrySet().removeIf(e -> e.getValue().isFinished && e.getValue().ageSeconds() > 60);
            }, 30, 30, TimeUnit.SECONDS);
        }

        @Override
        public void afterConnectionEstablished(WebSocketSession session) {
            sessions.put(session.getId(), session);
            // nothing else until client sends "join"
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
            ObjectNode node = (ObjectNode) mapper.readTree(message.getPayload());
            String type = node.get("type").asText();

            switch (type) {
                case "join":
                    handleJoin(session, node);
                    break;
                case "leave":
                    handleLeave(session);
                    break;
                case "chat":
                    handleChat(session, node);
                    break;
                case "move":
                    handleMove(session, node);
                    break;
                case "list":
                    sendScoreboard(session);
                    break;
                default:
                    sendError(session, "Unknown message type: " + type);
            }
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
            handleLeave(session);
            sessions.remove(session.getId());
        }

        private void handleJoin(WebSocketSession session, ObjectNode node) throws Exception {
            String username = node.has("username") ? node.get("username").asText() : ("P" + session.getId().substring(0,4));
            Player p = new Player(session.getId(), username, session);
            players.put(session.getId(), p);
            send(session, "joined", mapper.createObjectNode().put("id", p.id).put("username", p.name));

            // notify everyone
            broadcast("player_list", buildPlayerList());

            // try matchmaking: if someone waiting, pair them
            synchronized (waiting) {
                if (!waiting.isEmpty()) {
                    Player opponent = waiting.removeFirst();
                    Game g = new Game(UUID.randomUUID().toString(), opponent, p);
                    games.put(g.id, g);
                    opponent.currentGame = g;
                    p.currentGame = g;
                    // start game: send game start to both
                    ObjectNode payload = mapper.createObjectNode();
                    payload.put("gameId", g.id);
                    payload.put("yourMark", "X");
                    sendToPlayer(opponent, "game_start", payload);

                    ObjectNode payload2 = mapper.createObjectNode();
                    payload2.put("gameId", g.id);
                    payload2.put("yourMark", "O");
                    sendToPlayer(p, "game_start", payload2);

                    broadcast("match_made", mapper.createObjectNode().put("gameId", g.id));
                } else {
                    waiting.addLast(p);
                    send(session, "waiting", mapper.createObjectNode().put("message", "Waiting for opponent..."));
                }
            }
        }

        private void handleLeave(WebSocketSession session) {
            Player p = players.remove(session.getId());
            if (p == null) return;

            // remove from waiting queue
            synchronized (waiting) {
                waiting.remove(p);
            }

            // if in a game, mark opponent as winner
            if (p.currentGame != null && !p.currentGame.isFinished) {
                Game g = p.currentGame;
                Player opp = g.getOpponent(p);
                g.isFinished = true;
                if (opp != null) {
                    scoreboard.put(opp.name, scoreboard.getOrDefault(opp.name, 0) + 1);
                    try {
                        sendToPlayer(opp, "opponent_left", mapper.createObjectNode().put("message", p.name + " left. You win!"));
                    } catch (Exception ignored) {}
                }
            }

            broadcast("player_list", buildPlayerList());
        }

        private void handleChat(WebSocketSession session, ObjectNode node) throws Exception {
            Player p = players.get(session.getId());
            if (p == null) {
                sendError(session, "You must join first");
                return;
            }
            String text = node.get("text").asText();
            ObjectNode payload = mapper.createObjectNode()
                    .put("from", p.name)
                    .put("text", text);
            broadcast("chat", payload);
        }

        private void handleMove(WebSocketSession session, ObjectNode node) throws Exception {
            Player p = players.get(session.getId());
            if (p == null || p.currentGame == null) {
                sendError(session, "Not in a game");
                return;
            }
            Game g = p.currentGame;
            int cell = node.get("cell").asInt();
            boolean ok = g.makeMove(p, cell);
            if (!ok) {
                send(session, "invalid_move", mapper.createObjectNode().put("message", "Invalid move"));
                return;
            }
            // broadcast updated board
            ObjectNode boardPayload = mapper.createObjectNode();
            boardPayload.put("gameId", g.id);
            boardPayload.putPOJO("board", g.board);
            boardPayload.put("next", g.currentTurn != null ? g.currentTurn.name : "");
            broadcastToGame(g, "board_update", boardPayload);

            // check outcome
            String result = g.checkWinner();
            if (!result.equals("none")) {
                g.isFinished = true;
                String outcome = result; // "X" or "O" or "draw"
                Player winner = g.getWinnerPlayer(outcome);
                if (winner != null) {
                    scoreboard.put(winner.name, scoreboard.getOrDefault(winner.name, 0) + 1);
                }
                ObjectNode r = mapper.createObjectNode();
                r.put("gameId", g.id);
                r.put("result", outcome);
                r.putPOJO("board", g.board);
                broadcastToGame(g, "game_end", r);
            }
        }

        // helpers

        private void send(WebSocketSession session, String type, ObjectNode payload) throws Exception {
            ObjectNode root = mapper.createObjectNode();
            root.put("type", type);
            root.set("payload", payload);
            session.sendMessage(new TextMessage(mapper.writeValueAsString(root)));
        }

        private void sendToPlayer(Player p, String type, ObjectNode payload) throws Exception {
            if (p == null) return;
            send(p.session, type, payload);
        }

        private void broadcast(String type, ObjectNode payload) {
            ObjectNode root = mapper.createObjectNode();
            root.put("type", type);
            root.set("payload", payload);
            String s;
            try {
                s = mapper.writeValueAsString(root);
            } catch (Exception ex) {
                s = "{\"type\":\"" + type + "\"}";
            }
            sessions.values().forEach(sess -> {
                try {
                    sess.sendMessage(new TextMessage(s));
                } catch (Exception ignored) {}
            });
        }

        private void broadcastToGame(Game g, String type, ObjectNode payload) {
            if (g == null) return;
            try {
                if (g.p1 != null) sendToPlayer(g.p1, type, payload);
                if (g.p2 != null) sendToPlayer(g.p2, type, payload);
            } catch (Exception ignored) {}
        }

        private void sendError(WebSocketSession session, String msg) throws Exception {
            send(session, "error", mapper.createObjectNode().put("message", msg));
        }

        private ObjectNode buildPlayerList() {
            ObjectNode node = mapper.createObjectNode();
            var arr = mapper.createArrayNode();
            players.values().forEach(p -> arr.add(mapper.createObjectNode().put("id", p.id).put("username", p.name)));
            node.set("players", arr);
            return node;
        }

        private void sendScoreboard(WebSocketSession session) throws Exception {
            ObjectNode node = mapper.createObjectNode();
            var arr = mapper.createArrayNode();
            scoreboard.forEach((k, v) -> arr.add(mapper.createObjectNode().put("username", k).put("score", v)));
            node.set("scores", arr);
            send(session, "scoreboard", node);
        }
    }

    // Simple Player class
    static class Player {
        final String id;
        final String name;
        final WebSocketSession session;
        Game currentGame;

        Player(String id, String name, WebSocketSession session) {
            this.id = id;
            this.name = name;
            this.session = session;
            this.currentGame = null;
        }
    }

    // Simple Tic Tac Toe game (board 0..8)
    static class Game {
        final String id;
        final Player p1;
        final Player p2;
        final String[] board = new String[9]; // "X", "O" or null
        Player currentTurn;
        boolean isFinished = false;
        final long createdAt = System.currentTimeMillis();

        Game(String id, Player p1, Player p2) {
            this.id = id;
            this.p1 = p1;
            this.p2 = p2;
            Arrays.fill(board, null);
            this.currentTurn = p1; // p1 = X
        }

        boolean makeMove(Player p, int idx) {
            if (isFinished) return false;
            if (idx < 0 || idx >= 9) return false;
            if (board[idx] != null) return false;
            if (currentTurn == null || !currentTurn.id.equals(p.id)) return false;
            board[idx] = (p == p1) ? "X" : "O";
            // toggle
            currentTurn = (currentTurn == p1) ? p2 : p1;
            return true;
        }

        Player getOpponent(Player p) {
            if (p == null) return null;
            if (p.id.equals(p1.id)) return p2;
            return p1;
        }

        String checkWinner() {
            String[][] lines = {
                    {board[0], board[1], board[2]},
                    {board[3], board[4], board[5]},
                    {board[6], board[7], board[8]},
                    {board[0], board[3], board[6]},
                    {board[1], board[4], board[7]},
                    {board[2], board[5], board[8]},
                    {board[0], board[4], board[8]},
                    {board[2], board[4], board[6]}
            };
            for (String[] line : lines) {
                if (line[0] != null && line[0].equals(line[1]) && line[1].equals(line[2])) {
                    return line[0]; // "X" or "O"
                }
            }
            boolean draw = true;
            for (String s : board) if (s == null) draw = false;
            return draw ? "draw" : "none";
        }

        Player getWinnerPlayer(String marker) {
            if ("X".equals(marker)) return p1;
            if ("O".equals(marker)) return p2;
            return null;
        }

        long ageSeconds() {
            return (System.currentTimeMillis() - createdAt) / 1000;
        }
    }
}
