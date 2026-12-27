package com.mychess.mychess.multiplayer;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MultiplayerController.class)
@Import(MultiplayerService.class)
class MultiplayerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void createsAndJoinsPublicGame() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/multiplayer/games")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blitz\",\"visibility\":\"PUBLIC\",\"playerName\":\"Alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.status").value("WAITING"))
                .andExpect(jsonPath("$.game.whitePlayer").value("Alice"))
                .andReturn();
        JsonNode createdJson = jsonMapper.readTree(created.getResponse().getContentAsString());
        String gameId = createdJson.path("game").path("id").asString();
        String whiteToken = createdJson.path("token").asString();

        mockMvc.perform(get("/api/multiplayer/games"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(gameId));

        MvcResult joined = mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Bob\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.status").value("ACTIVE"))
                .andExpect(jsonPath("$.game.blackPlayer").value("Bob"))
                .andReturn();
        String blackToken = jsonMapper.readTree(joined.getResponse().getContentAsString())
                .path("token").asString();

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/move")
                        .header("X-Player-Token", whiteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromRow\":6,\"fromCol\":4,\"toRow\":4,\"toCol\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.sideToMove").value("BLACK"))
                .andExpect(jsonPath("$.game.history[0].san").value("e4"));

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/move")
                        .header("X-Player-Token", whiteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromRow\":1,\"fromCol\":4,\"toRow\":3,\"toCol\":4}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/move")
                        .header("X-Player-Token", blackToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromRow\":1,\"fromCol\":4,\"toRow\":3,\"toCol\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.sideToMove").value("WHITE"));
    }

    @Test
    void privateGameRequiresCode() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/multiplayer/games")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Secret\",\"visibility\":\"PRIVATE\",\"playerName\":\"Alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.joinCode").isNotEmpty())
                .andReturn();
        JsonNode createdJson = jsonMapper.readTree(created.getResponse().getContentAsString());
        String gameId = createdJson.path("game").path("id").asString();
        String code = createdJson.path("game").path("joinCode").asString();

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Bob\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/multiplayer/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Bob\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.status").value("ACTIVE"));
    }

    @Test
    void createsTimedGameAndExposesClock() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/multiplayer/games")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blitz\",\"visibility\":\"PUBLIC\",\"playerName\":\"Alice\","
                                + "\"initialSeconds\":300,\"incrementSeconds\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.timeControl.initialSeconds").value(300))
                .andExpect(jsonPath("$.game.timeControl.incrementSeconds").value(2))
                .andExpect(jsonPath("$.game.clock.running").value(false))
                .andReturn();
        JsonNode createdJson = jsonMapper.readTree(created.getResponse().getContentAsString());
        String gameId = createdJson.path("game").path("id").asString();
        String whiteToken = createdJson.path("token").asString();

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Bob\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.clock.running").value(true))
                .andExpect(jsonPath("$.game.clock.activeColor").value("WHITE"));

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/move")
                        .header("X-Player-Token", whiteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromRow\":6,\"fromCol\":4,\"toRow\":4,\"toCol\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clock.activeColor").value("BLACK"))
                .andExpect(jsonPath("$.clock.whiteMs").value(org.hamcrest.Matchers.greaterThan(301000)))
                .andExpect(jsonPath("$.clock.blackMs").value(org.hamcrest.Matchers.lessThanOrEqualTo(300000)));
    }

    @Test
    void rejectsInvalidTimeControlWithBadRequest() throws Exception {
        mockMvc.perform(post("/api/multiplayer/games")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bad\",\"visibility\":\"PUBLIC\",\"playerName\":\"Alice\","
                                + "\"initialSeconds\":5,\"incrementSeconds\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void unknownGameReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/multiplayer/games/NOPE"))
                .andExpect(status().isNotFound());
    }

    @Test
    void takebackEndpoints() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/multiplayer/games")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blitz\",\"visibility\":\"PUBLIC\",\"playerName\":\"Alice\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode createdJson = jsonMapper.readTree(created.getResponse().getContentAsString());
        String gameId = createdJson.path("game").path("id").asString();
        String whiteToken = createdJson.path("token").asString();

        MvcResult joined = mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Bob\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String blackToken = jsonMapper.readTree(joined.getResponse().getContentAsString())
                .path("token").asString();

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/move")
                        .header("X-Player-Token", whiteToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromRow\":6,\"fromCol\":4,\"toRow\":4,\"toCol\":4}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/takeback/request")
                        .header("X-Player-Token", whiteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.takebackRequestedByYou").value(true));

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/takeback/accept")
                        .header("X-Player-Token", blackToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.game.history.length()").value(0))
                .andExpect(jsonPath("$.game.sideToMove").value("WHITE"))
                .andExpect(jsonPath("$.takebackRequestedByYou").value(false));

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/takeback/request")
                        .header("X-Player-Token", whiteToken))
                .andExpect(status().isConflict());
    }

    @Test
    void resignAndRematchEndpoints() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/multiplayer/games")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blitz\",\"visibility\":\"PUBLIC\",\"playerName\":\"Alice\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode createdJson = jsonMapper.readTree(created.getResponse().getContentAsString());
        String gameId = createdJson.path("game").path("id").asString();
        String whiteToken = createdJson.path("token").asString();

        MvcResult joined = mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"playerName\":\"Bob\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String blackToken = jsonMapper.readTree(joined.getResponse().getContentAsString())
                .path("token").asString();

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/resign")
                        .header("X-Player-Token", whiteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINISHED"))
                .andExpect(jsonPath("$.result").value("BLACK_WINS"));

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/rematch")
                        .header("X-Player-Token", whiteToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rematchRequestedByYou").value(true));

        mockMvc.perform(post("/api/multiplayer/games/" + gameId + "/rematch")
                        .header("X-Player-Token", blackToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.whitePlayer").value("Bob"));
    }
}
