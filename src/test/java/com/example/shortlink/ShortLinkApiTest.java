package com.example.shortlink;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 端到端测试：创建短链 -> 跳转 -> 统计 -> 删除。
 */
@SpringBootTest
@AutoConfigureMockMvc
class ShortLinkApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String create(String url) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/shorten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"" + url + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        String code = node.path("data").path("code").asText();
        assertNotNull(code);
        assertEquals(6, code.length(), "系统生成的短码长度应为 6");
        return code;
    }

    @Test
    void createThenRedirect() throws Exception {
        String code = create("https://github.com/tuneful-echo/seckill");

        mockMvc.perform(get("/" + code))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://github.com/tuneful-echo/seckill"));

        mockMvc.perform(get("/api/info/" + code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.url").value("https://github.com/tuneful-echo/seckill"));
    }

    @Test
    void redirectCountsStats() throws Exception {
        String code = create("https://www.example.com/some/article?id=42");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(get("/" + code)).andExpect(status().isFound());
        }
        mockMvc.perform(get("/api/stats/" + code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pv").value(5));
        // 同一个 IP 访问 5 次，UV 应接近 1
        MvcResult result = mockMvc.perform(get("/api/stats/" + code)).andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        long uv = node.path("data").path("uv").asLong();
        assertTrue(uv <= 2, "same visitor should be de-duplicated, uv=" + uv);
    }

    @Test
    void customCodeWorks() throws Exception {
        mockMvc.perform(post("/api/shorten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://spring.io\",\"code\":\"spring1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("spring1"));

        mockMvc.perform(get("/spring1"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://spring.io"));
    }

    @Test
    void duplicateCustomCodeReturns409() throws Exception {
        mockMvc.perform(post("/api/shorten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://a.com\",\"code\":\"dup123\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/shorten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://b.com\",\"code\":\"dup123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900));
    }

    @Test
    void illegalUrlRejected() throws Exception {
        mockMvc.perform(post("/api/shorten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"ftp://example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        mockMvc.perform(post("/api/shorten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"not a url\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownCodeReturns404() throws Exception {
        // zzzzz9 是合法 Base62 但未被创建，应被布隆过滤器/空值缓存挡住
        mockMvc.perform(get("/zzzzz9")).andExpect(status().isNotFound());
    }

    @Test
    void deleteMakesCodeInvalid() throws Exception {
        String code = create("https://www.example.org/to-be-deleted");
        mockMvc.perform(delete("/api/link/" + code)).andExpect(status().isOk());
        mockMvc.perform(get("/" + code)).andExpect(status().isNotFound());
    }

    @Test
    void healthEndpointReportsMetrics() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UP"));
    }
}
