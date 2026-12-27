package com.mychess.mychess.web;

import com.mychess.mychess.game.GameService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GameController.class)
@Import(GameService.class)
class GameControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsInitialState() throws Exception {
        mockMvc.perform(get("/api/game"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sideToMove").value("WHITE"))
                .andExpect(jsonPath("$.legalMoves.length()").value(20))
                .andExpect(jsonPath("$.board[7][4].type").value("KING"))
                .andExpect(jsonPath("$.board[7][4].color").value("WHITE"));
    }

    @Test
    void makesMoveAndReturnsUpdatedState() throws Exception {
        mockMvc.perform(post("/api/game/move")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromRow\":6,\"fromCol\":4,\"toRow\":4,\"toCol\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sideToMove").value("BLACK"))
                .andExpect(jsonPath("$.history[0].san").value("e4"))
                .andExpect(jsonPath("$.board[4][4].type").value("PAWN"));
    }

    @Test
    void rejectsIllegalMoveWithBadRequest() throws Exception {
        mockMvc.perform(post("/api/game/move")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromRow\":1,\"fromCol\":0,\"toRow\":2,\"toCol\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void rejectsMalformedBody() throws Exception {
        mockMvc.perform(post("/api/game/move")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromRow\":6}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void newGameAndUndoEndpoints() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/api/game/move")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromRow\":6,\"fromCol\":4,\"toRow\":4,\"toCol\":4}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/game/undo").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history.length()").value(0))
                .andExpect(jsonPath("$.sideToMove").value("WHITE"));

        mockMvc.perform(post("/api/game/new").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legalMoves.length()").value(20));
    }
}
