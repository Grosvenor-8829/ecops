package com.ecops.common.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 全局异常处理器测试：验证 404/403 状态码与 JSON 响应体。
 */
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler(new ObjectMapper());
        response = new MockHttpServletResponse();
    }

    @Test
    void shouldWrite404JsonForMissingResource() throws Exception {
        handler.handleResourceNotFound(
                new ResourceNotFoundException("实验批次不存在: missing"), response);

        assertEquals(404, response.getStatus());
        assertEquals("application/json;charset=UTF-8", response.getContentType());
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertTrue(body.contains("\"code\":404"));
        assertTrue(body.contains("实验批次不存在"));
    }

    @Test
    void shouldWrite403JsonForForbiddenAccess() throws Exception {
        handler.handleForbidden(new ForbiddenException("无权限导出实验数据"), response);

        assertEquals(403, response.getStatus());
        assertEquals("application/json;charset=UTF-8", response.getContentType());
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertTrue(body.contains("\"code\":403"));
        assertTrue(body.contains("无权限导出实验数据"));
    }
}
