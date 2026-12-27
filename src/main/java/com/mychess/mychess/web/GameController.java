package com.mychess.mychess.web;

import com.mychess.mychess.game.GameService;
import com.mychess.mychess.game.GameState;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/game")
public class GameController {

    private final GameService gameService;

    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    @GetMapping
    public GameState getState() {
        return gameService.getState();
    }

    @PostMapping("/move")
    public GameState move(@RequestBody MoveRequest request) {
        if (request.fromRow() == null || request.fromCol() == null
                || request.toRow() == null || request.toCol() == null) {
            throw new IllegalArgumentException("Move coordinates are required");
        }
        return gameService.move(request.fromRow(), request.fromCol(), request.toRow(), request.toCol(),
                request.promotion());
    }

    @PostMapping("/new")
    public GameState newGame() {
        return gameService.newGame();
    }

    @PostMapping("/undo")
    public GameState undo() {
        return gameService.undo();
    }
}
