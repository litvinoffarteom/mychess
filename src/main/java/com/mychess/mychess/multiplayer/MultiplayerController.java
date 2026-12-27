package com.mychess.mychess.multiplayer;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/multiplayer")
public class MultiplayerController {

    private static final String TOKEN_HEADER = "X-Player-Token";

    private final MultiplayerService multiplayerService;

    public MultiplayerController(MultiplayerService multiplayerService) {
        this.multiplayerService = multiplayerService;
    }

    @GetMapping("/games")
    public List<GameSummary> listGames() {
        return multiplayerService.listPublicGames();
    }

    @PostMapping("/games")
    public MultiplayerJoinResponse createGame(@RequestBody(required = false) CreateGameRequest request) {
        return multiplayerService.createGame(request);
    }

    @PostMapping("/games/{gameId}/join")
    public MultiplayerJoinResponse joinGame(
            @PathVariable String gameId,
            @RequestBody(required = false) JoinGameRequest request,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token) {
        return multiplayerService.joinGame(gameId,
                request == null ? null : request.playerName(),
                token,
                request == null ? null : request.code());
    }

    @PostMapping("/join")
    public MultiplayerJoinResponse joinByCode(
            @RequestBody(required = false) JoinGameRequest request,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token) {
        return multiplayerService.joinByCode(
                request == null ? null : request.code(),
                request == null ? null : request.playerName(),
                token);
    }

    @GetMapping("/games/{gameId}")
    public MultiplayerGameView getGame(
            @PathVariable String gameId,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.getView(gameId, resolveToken(token, tokenParam));
    }

    @PostMapping("/games/{gameId}/move")
    public MultiplayerGameView move(
            @PathVariable String gameId,
            @RequestBody MultiplayerMoveRequest request,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.move(gameId, resolveToken(token, tokenParam), request);
    }

    @PostMapping("/games/{gameId}/resign")
    public MultiplayerGameView resign(
            @PathVariable String gameId,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.resign(gameId, resolveToken(token, tokenParam));
    }

    @PostMapping("/games/{gameId}/draw/offer")
    public MultiplayerGameView offerDraw(
            @PathVariable String gameId,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.offerDraw(gameId, resolveToken(token, tokenParam));
    }

    @PostMapping("/games/{gameId}/draw/accept")
    public MultiplayerGameView acceptDraw(
            @PathVariable String gameId,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.acceptDraw(gameId, resolveToken(token, tokenParam));
    }

    @PostMapping("/games/{gameId}/draw/decline")
    public MultiplayerGameView declineDraw(
            @PathVariable String gameId,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.declineDraw(gameId, resolveToken(token, tokenParam));
    }

    @PostMapping("/games/{gameId}/takeback/request")
    public MultiplayerGameView requestTakeback(
            @PathVariable String gameId,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.requestTakeback(gameId, resolveToken(token, tokenParam));
    }

    @PostMapping("/games/{gameId}/takeback/accept")
    public MultiplayerGameView acceptTakeback(
            @PathVariable String gameId,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.acceptTakeback(gameId, resolveToken(token, tokenParam));
    }

    @PostMapping("/games/{gameId}/takeback/decline")
    public MultiplayerGameView declineTakeback(
            @PathVariable String gameId,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.declineTakeback(gameId, resolveToken(token, tokenParam));
    }

    @PostMapping("/games/{gameId}/rematch")
    public MultiplayerGameView rematch(
            @PathVariable String gameId,
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestParam(value = "token", required = false) String tokenParam) {
        return multiplayerService.rematch(gameId, resolveToken(token, tokenParam));
    }

    private static String resolveToken(String headerToken, String queryToken) {
        if (headerToken != null && !headerToken.isBlank()) {
            return headerToken;
        }
        return queryToken;
    }
}
