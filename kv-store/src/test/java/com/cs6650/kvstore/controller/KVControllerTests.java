package com.cs6650.kvstore.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cs6650.kvcommon.dto.SetRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class KVControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void testPutAndGetKey() throws Exception {
        SetRequest req = new SetRequest();
        req.setValue("world");

        // PUT /v1/kv/test
        mockMvc.perform(put("/kv/test")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(1));

        // GET /v1/kv/test
        mockMvc.perform(get("/kv/test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("world"))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void testGetMissingKeyReturns404() throws Exception {
        mockMvc.perform(get("/kv/doesnotexist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NotFound"));
    }

    @Test
    void testInvalidJsonReturns400() throws Exception {
        mockMvc.perform(put("/kv/test")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"wrongField\":123}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BadRequest"));
    }

    @Test
    void testHealthEndpoint() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
