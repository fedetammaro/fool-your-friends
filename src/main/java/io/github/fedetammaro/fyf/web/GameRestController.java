package io.github.fedetammaro.fyf.web;

import io.github.fedetammaro.fyf.dto.rest.ActionRequest;
import io.github.fedetammaro.fyf.dto.rest.AnswerRequest;
import io.github.fedetammaro.fyf.dto.rest.AnswerResponse;
import io.github.fedetammaro.fyf.dto.rest.ChoiceRequest;
import io.github.fedetammaro.fyf.dto.rest.ChoiceResponse;
import io.github.fedetammaro.fyf.dto.rest.CreateGameRequest;
import io.github.fedetammaro.fyf.dto.rest.CreateGameResponse;
import io.github.fedetammaro.fyf.dto.rest.JoinGameRequest;
import io.github.fedetammaro.fyf.dto.rest.JoinGameResponse;
import io.github.fedetammaro.fyf.dto.rest.SpectatorSnapshotDto;
import io.github.fedetammaro.fyf.dto.rest.StateSnapshot;
import io.github.fedetammaro.fyf.service.GameService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Every action goes through here with a synchronous response; the state that has
 * to reach all participants is broadcast by {@link GameService} on the game's
 * WebSocket topic instead.
 */
@RestController
@RequestMapping("/api/games")
public class GameRestController {

    private final GameService gameService;

    public GameRestController(GameService gameService) {
        this.gameService = gameService;
    }

    @PostMapping
    public CreateGameResponse createGame(@RequestBody CreateGameRequest request) {
        return gameService.createGame(request.token(), request.language());
    }

    @PostMapping("/{code}/join")
    public JoinGameResponse join(@PathVariable String code, @RequestBody JoinGameRequest request) {
        return gameService.joinGame(code, request.token());
    }

    @PostMapping("/{code}/start")
    public ResponseEntity<Void> start(@PathVariable String code, @RequestBody ActionRequest request) {
        gameService.startGame(code, request.playerId());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{code}/next")
    public ResponseEntity<Void> next(@PathVariable String code, @RequestBody ActionRequest request) {
        gameService.nextRound(code, request.playerId());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{code}/cancel")
    public ResponseEntity<Void> cancel(@PathVariable String code, @RequestBody ActionRequest request) {
        gameService.cancelGame(code, request.playerId());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{code}/skip")
    public ResponseEntity<Void> skip(@PathVariable String code, @RequestBody ActionRequest request) {
        gameService.skipWaiting(code, request.playerId());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{code}/answer")
    public AnswerResponse answer(@PathVariable String code, @RequestBody AnswerRequest request) {
        return gameService.submitAnswer(code, request.playerId(), request.text());
    }

    @PostMapping("/{code}/choice")
    public ChoiceResponse choice(@PathVariable String code, @RequestBody ChoiceRequest request) {
        return gameService.submitChoice(code, request.playerId(), request.index());
    }

    @GetMapping("/{code}/state")
    public StateSnapshot state(@PathVariable String code, @RequestParam String playerId) {
        return gameService.getState(code, playerId);
    }

    /** No authentication: knowing the code is enough to watch a game. */
    @GetMapping("/{code}/spectate")
    public SpectatorSnapshotDto spectate(@PathVariable String code) {
        return gameService.getSpectatorSnapshot(code);
    }
}
